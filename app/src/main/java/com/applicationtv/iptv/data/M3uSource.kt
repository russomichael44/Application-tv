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
import java.security.MessageDigest

class AccessDeniedException : IOException("Accès refusé")
class EmptyPlaylistException : IOException("Liste vide")

/**
 * Téléchargement et lecture des listes M3U.
 * Chaque liste est gardée sur l'appareil 12 h pour un démarrage rapide (et utilisée
 * telle quelle si le serveur ne répond plus). Seule la dernière liste ouverte
 * reste en mémoire.
 */
class M3uSource(private val client: OkHttpClient, private val dir: File) {

    private val mutex = Mutex()

    @Volatile
    private var memory: Pair<String, M3uPlaylist>? = null

    init {
        // Fichiers des versions précédentes (une seule liste).
        File(dir, "playlist.m3u").delete()
        File(dir, "playlist.meta").delete()
    }

    /** Liste déjà chargée en mémoire pour [url], sans téléchargement. */
    fun loaded(url: String): M3uPlaylist? = memory?.takeIf { it.first == url }?.second

    suspend fun playlist(url: String, forceDownload: Boolean = false): M3uPlaylist = mutex.withLock {
        if (!forceDownload) loaded(url)?.let { return it }
        val playlist = withContext(Dispatchers.IO) { load(url, forceDownload) }
        memory = url to playlist
        playlist
    }

    /** Oublie la liste [url] : elle sera téléchargée à nouveau. */
    fun clear(url: String) {
        if (memory?.first == url) memory = null
        file(url).delete()
        meta(url).delete()
    }

    private fun name(url: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(url.toByteArray(Charsets.UTF_8))
        return "list-" + digest.take(10).joinToString("") { "%02x".format(it) }
    }

    private fun file(url: String) = File(dir, name(url) + ".m3u")
    private fun meta(url: String) = File(dir, name(url) + ".meta")

    private fun load(url: String, forceDownload: Boolean): M3uPlaylist {
        val file = file(url)
        val cacheUsable = !forceDownload && file.exists()
        val cacheFresh = cacheUsable && System.currentTimeMillis() - cachedTime(url) < MAX_AGE_MS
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
            val file = file(url)
            val partial = File(dir, file.name + ".part")
            partial.outputStream().use { out -> body.byteStream().copyTo(out) }
            file.delete()
            if (!partial.renameTo(file)) throw IOException("Impossible d'enregistrer la liste")
            meta(url).writeText("${System.currentTimeMillis()}\n$url")
        }
    }

    private fun cachedTime(url: String): Long = try {
        meta(url).takeIf { it.exists() }?.readLines()?.getOrNull(0)?.toLongOrNull() ?: 0L
    } catch (e: IOException) {
        0L
    }

    private companion object {
        const val MAX_AGE_MS = 12 * 60 * 60 * 1000L
    }
}
