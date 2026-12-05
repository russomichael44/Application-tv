package com.applicationtv.iptv.data

import android.net.Uri
import android.util.Base64
import android.util.JsonReader
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.EOFException
import java.io.IOException
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Identifiants de connexion au serveur Xtream Codes. */
data class Credentials(
    val server: String,
    val username: String,
    val password: String,
)

class AuthException : IOException("Identifiants refusés")
class AccountStatusException(val status: String) : IOException("Compte $status")
class HttpStatusException(val code: Int) : IOException("HTTP $code")
class InvalidServerException : IOException("Adresse du serveur invalide")

/**
 * Client de l'API « player_api.php » (format Xtream Codes), utilisé par la
 * grande majorité des fournisseurs IPTV.
 */
class XtreamApi(private val client: OkHttpClient) {

    fun login(c: Credentials): AccountInfo = get(url(c, action = null)) { reader ->
        val root = reader.readRoot() ?: throw AuthException()
        val user = root.obj("user_info") ?: throw AuthException()
        if (user.int("auth") != 1) throw AuthException()
        val status = user.str("status")
        if (status != null && status.lowercase(Locale.ROOT) in BLOCKED_STATUSES) {
            throw AccountStatusException(status)
        }
        AccountInfo(
            username = user.str("username") ?: c.username,
            status = status,
            expiresAt = user.long("exp_date")?.takeIf { it > 0 },
            maxConnections = user.str("max_connections"),
            activeConnections = user.str("active_cons"),
            isTrial = user.str("is_trial") == "1",
        )
    }

    fun categories(c: Credentials, type: ContentType): List<Category> {
        val action = when (type) {
            ContentType.LIVE -> "get_live_categories"
            ContentType.MOVIE -> "get_vod_categories"
            ContentType.SERIES -> "get_series_categories"
        }
        return get(url(c, action)) { reader ->
            val result = ArrayList<Category>()
            reader.safely {
                forEachObject { m ->
                    val id = m.str("category_id") ?: return@forEachObject
                    result += Category(id = id, name = m.str("category_name") ?: "Sans nom")
                }
            }
            result
        }
    }

    /** Liste des contenus d'un dossier, ou de tous les dossiers si [categoryId] est null. */
    fun streams(c: Credentials, type: ContentType, categoryId: String?): List<StreamItem> {
        val action = when (type) {
            ContentType.LIVE -> "get_live_streams"
            ContentType.MOVIE -> "get_vod_streams"
            ContentType.SERIES -> "get_series"
        }
        val extra = if (categoryId != null) mapOf("category_id" to categoryId) else emptyMap()
        return get(url(c, action, extra)) { reader ->
            val result = ArrayList<StreamItem>()
            reader.safely {
                forEachObject { m ->
                    val item = when (type) {
                        ContentType.LIVE -> m.str("stream_id")?.let { id ->
                            StreamItem(
                                type = type, id = id,
                                name = m.str("name") ?: "Chaîne $id",
                                image = m.str("stream_icon"),
                                categoryId = m.str("category_id"),
                                num = m.int("num") ?: (result.size + 1),
                                added = m.long("added") ?: 0L,
                                rating = null,
                                extension = null,
                            )
                        }
                        ContentType.MOVIE -> m.str("stream_id")?.let { id ->
                            StreamItem(
                                type = type, id = id,
                                name = m.str("name", "title") ?: "Film $id",
                                image = m.str("stream_icon", "cover"),
                                categoryId = m.str("category_id"),
                                num = m.int("num") ?: (result.size + 1),
                                added = m.long("added") ?: 0L,
                                rating = m.str("rating", "rating_5based"),
                                extension = m.str("container_extension"),
                            )
                        }
                        ContentType.SERIES -> m.str("series_id")?.let { id ->
                            StreamItem(
                                type = type, id = id,
                                name = m.str("name", "title") ?: "Série $id",
                                image = m.str("cover", "stream_icon"),
                                categoryId = m.str("category_id"),
                                num = m.int("num") ?: (result.size + 1),
                                added = m.long("last_modified", "added") ?: 0L,
                                rating = m.str("rating", "rating_5based"),
                                extension = null,
                            )
                        }
                    }
                    if (item != null) result += item
                }
            }
            result
        }
    }

    fun vodInfo(c: Credentials, vodId: String): VodInfo =
        get(url(c, "get_vod_info", mapOf("vod_id" to vodId))) { reader ->
            val root = reader.readRoot() ?: emptyMap()
            val info = root.obj("info") ?: emptyMap()
            val data = root.obj("movie_data") ?: emptyMap()
            VodInfo(
                id = data.str("stream_id") ?: vodId,
                name = data.str("name") ?: info.str("name", "o_name", "title") ?: "",
                poster = info.firstImage("movie_image", "cover_big", "cover"),
                backdrop = info.firstImage("backdrop_path", "backdrop"),
                plot = info.str("plot", "description"),
                genre = info.str("genre"),
                cast = info.str("cast", "actors"),
                director = info.str("director"),
                releaseDate = info.str("releasedate", "release_date", "releaseDate"),
                duration = info.str("duration"),
                rating = info.str("rating"),
                extension = data.str("container_extension"),
            )
        }

    fun seriesInfo(c: Credentials, seriesId: String): SeriesDetails =
        get(url(c, "get_series_info", mapOf("series_id" to seriesId))) { reader ->
            val root = reader.readRoot() ?: emptyMap()
            val info = root.obj("info") ?: emptyMap()
            val episodes = ArrayList<Episode>()

            fun collect(seasonKey: Int?, list: List<Any?>) {
                list.forEachIndexed { index, raw ->
                    @Suppress("UNCHECKED_CAST")
                    val m = raw as? Map<String, Any?> ?: return@forEachIndexed
                    val id = m.str("id") ?: return@forEachIndexed
                    val epInfo = m.obj("info") ?: emptyMap()
                    val number = m.int("episode_num") ?: (index + 1)
                    episodes += Episode(
                        id = id,
                        season = m.int("season") ?: seasonKey ?: 1,
                        number = number,
                        title = m.str("title") ?: "Épisode $number",
                        extension = m.str("container_extension"),
                        plot = epInfo.str("plot", "description"),
                        duration = epInfo.str("duration"),
                        image = epInfo.firstImage("movie_image", "cover_big"),
                    )
                }
            }

            when (val raw = root["episodes"]) {
                is Map<*, *> -> raw.forEach { (key, value) ->
                    collect(key.toString().toIntOrNull(), value as? List<Any?> ?: emptyList())
                }
                is List<*> -> raw.forEach { value ->
                    when (value) {
                        is List<*> -> collect(null, value)
                        is Map<*, *> -> collect(null, listOf(value))
                    }
                }
            }
            val sorted = episodes.sortedWith(compareBy({ it.season }, { it.number }))
            SeriesDetails(
                id = seriesId,
                name = info.str("name", "title") ?: "",
                cover = info.firstImage("cover", "cover_big", "movie_image"),
                backdrop = info.firstImage("backdrop_path"),
                plot = info.str("plot", "description"),
                genre = info.str("genre"),
                cast = info.str("cast", "actors"),
                director = info.str("director"),
                releaseDate = info.str("releaseDate", "release_date", "releasedate"),
                rating = info.str("rating"),
                seasons = sorted.map { it.season }.distinct(),
                episodes = sorted,
            )
        }

    fun shortEpg(c: Credentials, streamId: String): List<EpgEntry> =
        get(url(c, "get_short_epg", mapOf("stream_id" to streamId, "limit" to "4"))) { reader ->
            val root = reader.readRoot() ?: return@get emptyList()
            val listings = root.array("epg_listings") ?: return@get emptyList()
            listings.mapNotNull { raw ->
                @Suppress("UNCHECKED_CAST")
                val m = raw as? Map<String, Any?> ?: return@mapNotNull null
                val start = m.long("start_timestamp") ?: parseDate(m.str("start")) ?: return@mapNotNull null
                val end = m.long("stop_timestamp", "end_timestamp") ?: parseDate(m.str("end", "stop")) ?: return@mapNotNull null
                EpgEntry(
                    title = decodeBase64(m.str("title")) ?: return@mapNotNull null,
                    description = decodeBase64(m.str("description")),
                    start = start,
                    end = end,
                )
            }.sortedBy { it.start }
        }

    // ------------------------------------------------------------------

    private fun url(c: Credentials, action: String?, extra: Map<String, String> = emptyMap()): HttpUrl {
        val base = (StreamUrls.base(c.server) + "/player_api.php").toHttpUrlOrNull()
            ?: throw InvalidServerException()
        return base.newBuilder()
            .addQueryParameter("username", c.username)
            .addQueryParameter("password", c.password)
            .apply {
                if (action != null) addQueryParameter("action", action)
                extra.forEach { (key, value) -> addQueryParameter(key, value) }
            }
            .build()
    }

    private fun <T> get(url: HttpUrl, parse: (JsonReader) -> T): T {
        val request = Request.Builder().url(url).build()
        return client.newCall(request).execute().use { response ->
            if (response.code == 401 || response.code == 403) throw AuthException()
            if (!response.isSuccessful) throw HttpStatusException(response.code)
            val body = response.body ?: throw IOException("Réponse vide")
            val reader = JsonReader(InputStreamReader(body.byteStream(), Charsets.UTF_8))
            reader.isLenient = true
            reader.use { parse(it) }
        }
    }

    /** Lit l'objet racine ; renvoie null si la réponse est vide ou n'est pas un objet. */
    @Suppress("UNCHECKED_CAST")
    private fun JsonReader.readRoot(): JsonMap? = try {
        readAny() as? Map<String, Any?>
    } catch (e: EOFException) {
        null
    }

    /** Une réponse vide est traitée comme une liste vide. */
    private inline fun JsonReader.safely(block: JsonReader.() -> Unit) {
        try {
            block()
        } catch (e: EOFException) {
            // réponse vide
        }
    }

    private fun decodeBase64(value: String?): String? {
        if (value.isNullOrBlank()) return null
        if (!BASE64.matches(value)) return value
        return try {
            val decoded = String(Base64.decode(value, Base64.DEFAULT), Charsets.UTF_8).trim()
            val looksValid = decoded.isNotEmpty() &&
                decoded.none { it == '�' || (it.isISOControl() && it != '\n' && it != '\r' && it != '\t') }
            if (looksValid) decoded else value
        } catch (e: IllegalArgumentException) {
            value
        }
    }

    private fun parseDate(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        return try {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).apply {
                timeZone = TimeZone.getDefault()
            }.parse(value)?.time?.div(1000)
        } catch (e: Exception) {
            null
        }
    }

    private companion object {
        val BASE64 = Regex("^[A-Za-z0-9+/\\s]+={0,2}$")
        val BLOCKED_STATUSES = setOf("expired", "banned", "disabled")
    }
}

/** Construction des adresses de lecture. */
object StreamUrls {
    fun base(server: String): String {
        var s = server.trim()
        if (!s.startsWith("http://", ignoreCase = true) && !s.startsWith("https://", ignoreCase = true)) {
            s = "http://$s"
        }
        return s.trimEnd('/')
    }

    fun live(c: Credentials, id: String, hls: Boolean): String =
        "${base(c.server)}/live/${enc(c.username)}/${enc(c.password)}/$id.${if (hls) "m3u8" else "ts"}"

    fun movie(c: Credentials, id: String, extension: String?): String =
        "${base(c.server)}/movie/${enc(c.username)}/${enc(c.password)}/$id.${extension ?: "mp4"}"

    fun episode(c: Credentials, id: String, extension: String?): String =
        "${base(c.server)}/series/${enc(c.username)}/${enc(c.password)}/$id.${extension ?: "mp4"}"

    private fun enc(value: String) = Uri.encode(value)
}
