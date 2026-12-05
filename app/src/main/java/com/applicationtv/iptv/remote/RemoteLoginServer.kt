package com.applicationtv.iptv.remote

import com.applicationtv.iptv.data.LoginMode
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import kotlin.concurrent.thread

/** Identifiants envoyés depuis le téléphone. */
data class RemoteCredentials(
    val mode: LoginMode,
    val name: String,
    val server: String,
    val username: String,
    val password: String,
    val m3uUrl: String,
)

/** Réponse affichée sur le téléphone après la tentative de connexion sur la TV. */
data class RemoteReply(val ok: Boolean, val message: String)

/**
 * Petit serveur web local : le téléphone (sur le même réseau) ouvre la page de saisie
 * via le QR code affiché sur la TV, puis envoie les identifiants à l'application.
 *
 * Chaque ouverture utilise un code secret différent dans l'adresse ([token]) :
 * un ancien lien ne fonctionne plus.
 */
class RemoteLoginServer(
    /** Page de saisie (HTML) renvoyée au téléphone. */
    private val page: () -> String,
    /** Identifiants reçus : la TV se connecte et renvoie le résultat. */
    private val onReceived: (RemoteCredentials) -> Deferred<RemoteReply>,
    val token: String = newToken(),
    /** Appareil qui affiche le QR code, dans les messages du téléphone (« la TV », « le PC »). */
    private val screen: String = "la TV",
) {

    private val screenCapitalized = screen.replaceFirstChar { it.uppercase() }

    @Volatile
    private var socket: ServerSocket? = null

    /** Port d'écoute (0 tant que le serveur n'est pas démarré). */
    @Volatile
    var port: Int = 0
        private set

    /** Démarre l'écoute ; false si aucun port n'est disponible. */
    fun start(): Boolean {
        if (socket != null) return true
        val server = PORTS.firstNotNullOfOrNull { candidate ->
            try {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(candidate))
                }
            } catch (e: IOException) {
                null
            }
        } ?: return false
        socket = server
        port = server.localPort
        thread(name = "saisie-telephone", isDaemon = true) { acceptLoop(server) }
        return true
    }

    fun stop() {
        val server = socket ?: return
        socket = null
        port = 0
        try {
            server.close()
        } catch (e: IOException) {
            // déjà fermé
        }
    }

    private fun acceptLoop(server: ServerSocket) {
        while (!server.isClosed) {
            val client = try {
                server.accept()
            } catch (e: IOException) {
                break // serveur arrêté
            }
            thread(name = "saisie-telephone-client", isDaemon = true) {
                client.use { handle(it) }
            }
        }
    }

    private fun handle(client: Socket) {
        try {
            client.soTimeout = 20_000
            val input = client.getInputStream().buffered()
            val request = readRequest(input) ?: return
            val response = route(request)
            val out = client.getOutputStream()
            out.write(response)
            out.flush()
        } catch (e: Exception) {
            // connexion interrompue par le téléphone : rien à faire
        }
    }

    private fun route(request: Request): ByteArray {
        val path = request.path.substringBefore('?').trimEnd('/')
        val base = "/$token"
        return when {
            request.method == "GET" && path == base ->
                response(200, "text/html; charset=utf-8", page())
            request.method == "POST" && path == "$base/envoyer" -> {
                val credentials = credentialsFrom(parseForm(request.body))
                val reply = wait(credentials)
                response(200, "application/json; charset=utf-8", reply.toJson())
            }
            else -> response(404, "text/html; charset=utf-8", expiredPage(screen))
        }
    }

    private fun wait(credentials: RemoteCredentials): RemoteReply = try {
        runBlocking { withTimeoutOrNull(REPLY_TIMEOUT_MS) { onReceived(credentials).await() } }
            ?: RemoteReply(false, "$screenCapitalized met trop de temps à répondre. Vérifiez ce qui s'affiche sur $screen.")
    } catch (e: Exception) {
        RemoteReply(false, "L'écran de saisie a été fermé sur $screen. Rouvrez-le et scannez à nouveau le QR code.")
    }

    private class Request(val method: String, val path: String, val body: String)

    companion object {
        /** Ports essayés dans l'ordre (0 : n'importe quel port libre). */
        private val PORTS = listOf(8765, 8766, 8767, 8768, 0)
        private const val MAX_HEADER_BYTES = 16 * 1024
        private const val MAX_BODY_BYTES = 64 * 1024
        private const val REPLY_TIMEOUT_MS = 150_000L
        private const val TOKEN_CHARS = "abcdefghjkmnpqrstuvwxyz23456789"

        private fun expiredPage(screen: String) = "<!DOCTYPE html><html lang=\"fr\"><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><title>TVPro</title></head>" +
            "<body style=\"font-family:sans-serif;background:#0b1220;color:#fff;padding:24px\">" +
            "<h1>Lien expiré</h1><p>Scannez à nouveau le QR code affiché sur ${htmlEscape(screen)}.</p></body></html>"

        fun newToken(): String {
            val random = SecureRandom()
            return (1..6).map { TOKEN_CHARS[random.nextInt(TOKEN_CHARS.length)] }.joinToString("")
        }

        /** Lit la requête HTTP (ligne de requête, en-têtes et corps). */
        private fun readRequest(input: InputStream): Request? {
            val head = ByteArrayOutputStream()
            var last4 = 0
            while (true) {
                val b = input.read()
                if (b < 0) return null
                head.write(b)
                last4 = (last4 shl 8) or b
                if (last4 == 0x0D0A0D0A) break // fin des en-têtes
                if (head.size() > MAX_HEADER_BYTES) return null
            }
            val lines = head.toString("ISO-8859-1").split("\r\n")
            val parts = lines.first().split(' ')
            if (parts.size < 2) return null
            val length = lines.drop(1)
                .firstOrNull { it.startsWith("content-length:", ignoreCase = true) }
                ?.substringAfter(':')?.trim()?.toIntOrNull()
                ?.coerceIn(0, MAX_BODY_BYTES) ?: 0
            val body = ByteArray(length)
            var read = 0
            while (read < length) {
                val n = input.read(body, read, length - read)
                if (n < 0) break
                read += n
            }
            return Request(parts[0].uppercase(), parts[1], String(body, 0, read, Charsets.UTF_8))
        }

        private fun response(code: Int, type: String, body: String): ByteArray {
            val bytes = body.toByteArray(Charsets.UTF_8)
            val status = if (code == 200) "200 OK" else "404 Not Found"
            val head = "HTTP/1.1 $status\r\n" +
                "Content-Type: $type\r\n" +
                "Content-Length: ${bytes.size}\r\n" +
                "Cache-Control: no-store\r\n" +
                "Connection: close\r\n\r\n"
            return head.toByteArray(Charsets.ISO_8859_1) + bytes
        }

        /** Décode un formulaire « a=1&b=2 » (application/x-www-form-urlencoded). */
        fun parseForm(body: String): Map<String, String> = body.split('&')
            .filter { it.isNotEmpty() }
            .associate { pair ->
                val key = pair.substringBefore('=')
                val value = if ('=' in pair) pair.substringAfter('=') else ""
                decode(key) to decode(value)
            }

        private fun decode(text: String): String = try {
            URLDecoder.decode(text, "UTF-8")
        } catch (e: IllegalArgumentException) {
            text
        }

        fun credentialsFrom(form: Map<String, String>): RemoteCredentials = RemoteCredentials(
            mode = if (form["mode"].equals("m3u", ignoreCase = true)) LoginMode.M3U else LoginMode.XTREAM,
            name = form["name"].orEmpty().trim(),
            server = form["server"].orEmpty().trim(),
            username = form["username"].orEmpty().trim(),
            // Le mot de passe est gardé tel quel (espaces compris).
            password = form["password"].orEmpty(),
            m3uUrl = form["m3uUrl"].orEmpty().trim(),
        )

        fun RemoteReply.toJson(): String = "{\"ok\":$ok,\"message\":\"${jsonEscape(message)}\"}"

        private fun jsonEscape(text: String): String = buildString {
            text.forEach { c ->
                when {
                    c == '"' -> append("\\\"")
                    c == '\\' -> append("\\\\")
                    c == '\n' -> append("\\n")
                    c < ' ' -> append(String.format("\\u%04x", c.code))
                    else -> append(c)
                }
            }
        }

        /** Échappe un texte inséré dans la page HTML. */
        fun htmlEscape(text: String): String = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    }
}
