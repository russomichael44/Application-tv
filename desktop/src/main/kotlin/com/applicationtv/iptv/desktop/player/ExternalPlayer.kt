package com.applicationtv.iptv.desktop.player

import com.applicationtv.iptv.data.PlayerChoice
import com.applicationtv.iptv.desktop.Desktop
import com.applicationtv.iptv.desktop.PlayItem
import java.io.File
import java.net.URI

/** Lecteur vidéo installé sur le PC. */
data class ExternalApp(val name: String, val path: String)

/**
 * Lecture dans un autre programme (VLC, MPC-HC, PotPlayer, mpv…). La file de lecture
 * (chaînes ou épisodes suivants) est passée sous forme de liste M3U : on peut zapper
 * ou enchaîner les épisodes dans le lecteur.
 */
object ExternalPlayer {

    /** Lecteurs connus : nom affiché, emplacements habituels (dossier d'installation + programme). */
    private val KNOWN: List<Pair<String, List<String>>> = listOf(
        "VLC" to listOf("%ProgramFiles%\\VideoLAN\\VLC\\vlc.exe", "%ProgramFiles(x86)%\\VideoLAN\\VLC\\vlc.exe"),
        "MPC-HC" to listOf(
            "%ProgramFiles%\\MPC-HC\\mpc-hc64.exe",
            "%ProgramFiles(x86)%\\MPC-HC\\mpc-hc.exe",
            "%ProgramFiles(x86)%\\K-Lite Codec Pack\\MPC-HC64\\mpc-hc64.exe",
            "%ProgramFiles%\\K-Lite Codec Pack\\MPC-HC64\\mpc-hc64.exe",
        ),
        "MPC-BE" to listOf("%ProgramFiles%\\MPC-BE x64\\mpc-be64.exe", "%ProgramFiles(x86)%\\MPC-BE\\mpc-be.exe"),
        "PotPlayer" to listOf(
            "%ProgramFiles%\\DAUM\\PotPlayer\\PotPlayerMini64.exe",
            "%ProgramFiles(x86)%\\DAUM\\PotPlayer\\PotPlayerMini.exe",
            "%ProgramFiles%\\PotPlayer\\PotPlayerMini64.exe",
        ),
        "SMPlayer" to listOf("%ProgramFiles%\\SMPlayer\\smplayer.exe", "%ProgramFiles(x86)%\\SMPlayer\\smplayer.exe"),
        "mpv" to listOf("%LOCALAPPDATA%\\Programs\\mpv\\mpv.exe", "%USERPROFILE%\\scoop\\apps\\mpv\\current\\mpv.exe"),
    )

    const val VLC_DOWNLOAD = "https://www.videolan.org/vlc/"

    /** Lecteurs trouvés sur ce PC. */
    fun installed(): List<ExternalApp> {
        val found = KNOWN.mapNotNull { (name, paths) ->
            paths.asSequence().mapNotNull { expand(it) }.map(::File).firstOrNull { it.isFile }
                ?.let { ExternalApp(name, it.absolutePath) }
        }
        val mpvInPath = if (found.none { it.name == "mpv" }) findInPath("mpv.exe") else null
        return found + listOfNotNull(mpvInPath?.let { ExternalApp("mpv", it.absolutePath) })
    }

    /** Nom affiché d'un programme (« VLC », « PotPlayer »… ou le nom du fichier). */
    fun nameOf(path: String): String {
        val fileName = path.substringAfterLast('\\').substringAfterLast('/')
        val file = fileName.lowercase()
        return when {
            file == "vlc.exe" -> "VLC"
            file.startsWith("mpc-hc") -> "MPC-HC"
            file.startsWith("mpc-be") -> "MPC-BE"
            file.startsWith("potplayer") -> "PotPlayer"
            file == "smplayer.exe" -> "SMPlayer"
            file == "mpv.exe" -> "mpv"
            else -> fileName.substringBeforeLast('.')
        }
    }

    /** Lecteur externe choisi dans les paramètres (null s'il n'existe plus). */
    fun selected(): ExternalApp? = Desktop.settings.preferences.externalPlayer
        ?.takeIf { File(it).isFile }
        ?.let { ExternalApp(nameOf(it), it) }

    /** Cette vidéo doit-elle s'ouvrir dans le lecteur externe ? */
    fun shouldUse(item: PlayItem): Boolean {
        val prefs = Desktop.settings.preferences
        return prefs.player == PlayerChoice.EXTERNAL && prefs.externalScope.includes(item.isLive)
    }

    /**
     * Ouvre [items] dans le lecteur externe, à partir de [index].
     * Renvoie le nom du lecteur, ou lève une exception avec un message en français.
     */
    fun launch(items: List<PlayItem>, index: Int, fromBeginning: Boolean): String {
        val app = selected() ?: throw IllegalStateException(
            "Aucun lecteur externe trouvé : choisissez-le dans Paramètres → Lecteur vidéo.",
        )
        val first = items[index]
        val prefs = Desktop.settings.preferences
        val resumeMs = first.progressKey
            ?.takeIf { !fromBeginning && prefs.resume }
            ?.let { Desktop.progress.resumePosition(it) }
        val playlist = writePlaylist(playlistText(items, index, resumeMs))
        try {
            ProcessBuilder(app.path, playlist.absolutePath)
                .directory(File(app.path).parentFile)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
        } catch (e: Exception) {
            throw IllegalStateException("Impossible d'ouvrir ${app.name} : ${e.message}", e)
        }
        return app.name
    }

    /**
     * Liste M3U de la file de lecture : direct = toutes les chaînes à partir de celle choisie
     * (puis le début de la liste) ; films et séries = la vidéo choisie et les suivantes.
     */
    fun playlistText(items: List<PlayItem>, index: Int, resumeMs: Long?): String {
        val queue = if (items[index].isLive) items.drop(index) + items.take(index) else items.drop(index)
        return buildString {
            append("#EXTM3U\n")
            queue.forEachIndexed { i, item ->
                val title = listOfNotNull(item.title, item.subtitle?.takeIf { !item.isLive })
                    .joinToString(" – ")
                    .replace(Regex("[\\r\\n]+"), " ")
                append("#EXTINF:-1,").append(title).append('\n')
                // Options lues par VLC (ignorées par les autres lecteurs).
                if (i == 0 && resumeMs != null && resumeMs > 0) append("#EXTVLCOPT:start-time=").append(resumeMs / 1000).append('\n')
                if (item.isLive) append("#EXTVLCOPT:http-reconnect=true\n")
                append(item.url).append('\n')
            }
        }
    }

    private fun writePlaylist(text: String): File {
        val dir = File(System.getProperty("java.io.tmpdir"), "TVPro").apply { mkdirs() }
        // Anciennes listes (plus d'un jour) supprimées.
        dir.listFiles()?.filter { it.name.startsWith("lecture-") && System.currentTimeMillis() - it.lastModified() > 86_400_000L }
            ?.forEach { it.delete() }
        return File.createTempFile("lecture-", ".m3u8", dir).apply { writeText(text, Charsets.UTF_8) }
    }

    /** Ouvre la page de téléchargement de VLC dans le navigateur. */
    fun openVlcDownload() {
        try {
            java.awt.Desktop.getDesktop().browse(URI(VLC_DOWNLOAD))
        } catch (e: Exception) {
            // navigateur indisponible
        }
    }

    private fun expand(path: String): String? {
        var result = path
        Regex("%([^%]+)%").findAll(path).forEach { match ->
            val value = System.getenv(match.groupValues[1])?.takeIf { it.isNotBlank() } ?: return null
            result = result.replace(match.value, value)
        }
        return result
    }

    private fun findInPath(program: String): File? = System.getenv("PATH").orEmpty()
        .split(File.pathSeparatorChar)
        .filter { it.isNotBlank() }
        .map { File(it.trim('"'), program) }
        .firstOrNull { it.isFile }
}
