package com.applicationtv.iptv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

class AccessDeniedException : IOException("Accès refusé")
class EmptyPlaylistException : IOException("Liste vide")

/**
 * Téléchargement et lecture d'une liste M3U.
 * La liste est gardée sur l'appareil 12 h pour un démarrage rapide (et utilisée
 * telle quelle si le serveur ne répond plus).
 */
class M3uSource(private val client: OkHttpClient, private val dir: File) {

    private val mutex = Mutex()

    @Volatile
    private var memory: Pair<String, M3uPlaylist>? = null

    private val file get() = File(dir, "playlist.m3u")
    private val meta get() = File(dir, "playlist.meta")

    /** Liste déjà chargée en mémoire pour [url], sans téléchargement. */
    fun loaded(url: String): M3uPlaylist? = memory?.takeIf { it.first == url }?.second

    suspend fun playlist(url: String, forceDownload: Boolean = false): M3uPlaylist = mutex.withLock {
        if (!forceDownload) loaded(url)?.let { return it }
        val playlist = withContext(Dispatchers.IO) { load(url, forceDownload) }
        memory = url to playlist
        playlist
    }

    /** Oublie la liste : elle sera téléchargée à nouveau. */
    fun clear() {
        memory = null
        file.delete()
        meta.delete()
    }

    private fun load(url: String, forceDownload: Boolean): M3uPlaylist {
        val cacheUsable = !forceDownload && file.exists() && cachedUrl() == url
        val cacheFresh = cacheUsable && System.currentTimeMillis() - cachedTime() < MAX_AGE_MS
        if (!cacheFresh) {
            try {
                download(url)
            } catch (e: IOException) {
                if (!cacheUsable) throw e // sinon : on garde l'ancienne liste
            }
        }
        val playlist = file.bufferedReader(Charsets.UTF_8).useLines { M3uParser.parse(it) }
        if (playlist.isEmpty) throw EmptyPlaylistException()
        return playlist
    }

    private fun download(url: String) {
        val httpUrl = url.trim().toHttpUrlOrNull() ?: throw InvalidServerException()
        val request = Request.Builder().url(httpUrl).build()
        client.newCall(request).execute().use { response ->
            if (response.code == 401 || response.code == 403) throw AccessDeniedException()
            if (!response.isSuccessful) throw HttpStatusException(response.code)
            val body = response.body ?: throw IOException("Réponse vide")
            dir.mkdirs()
            val partial = File(dir, "playlist.m3u.part")
            partial.outputStream().use { out -> body.byteStream().copyTo(out) }
            file.delete()
            if (!partial.renameTo(file)) throw IOException("Impossible d'enregistrer la liste")
            meta.writeText("${System.currentTimeMillis()}\n$url")
        }
    }

    private fun metaLines(): List<String> = try {
        if (meta.exists()) meta.readLines() else emptyList()
    } catch (e: IOException) {
        emptyList()
    }

    private fun cachedTime(): Long = metaLines().getOrNull(0)?.toLongOrNull() ?: 0L
    private fun cachedUrl(): String? = metaLines().getOrNull(1)

    private companion object {
        const val MAX_AGE_MS = 12 * 60 * 60 * 1000L
    }
}
