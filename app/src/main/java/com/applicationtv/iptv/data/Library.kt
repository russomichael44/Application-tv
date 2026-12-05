package com.applicationtv.iptv.data

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import org.json.JSONArray
import org.json.JSONObject

/**
 * Favoris (chaînes, films, séries), enregistrés sur l'appareil.
 * Chaque playlist a les siens ([keyPrefix]).
 */
class Favorites(context: Context, private val keyPrefix: () -> String) {

    private val prefs = context.getSharedPreferences("favorites", Context.MODE_PRIVATE)
    private val cache = HashMap<String, MutableList<StreamItem>>()

    /** Incrémenté à chaque modification pour rafraîchir l'interface. */
    val version = mutableIntStateOf(0)

    fun list(type: ContentType): List<StreamItem> {
        version.intValue // lecture pour l'observation par Compose
        return load(type).toList()
    }

    fun isFavorite(type: ContentType, id: String): Boolean {
        version.intValue
        return load(type).any { it.id == id }
    }

    fun toggle(item: StreamItem) {
        val list = load(item.type)
        if (!list.removeAll { it.id == item.id }) list.add(item)
        save(item.type, list)
        version.intValue++
    }

    private fun key(type: ContentType) = keyPrefix() + type.name

    /** Supprime les favoris d'une playlist effacée. */
    fun clearPlaylist(prefix: String) {
        val editor = prefs.edit()
        ContentType.entries.forEach {
            editor.remove(prefix + it.name)
            cache.remove(prefix + it.name)
        }
        editor.apply()
        version.intValue++
    }

    private fun load(type: ContentType): MutableList<StreamItem> = cache.getOrPut(key(type)) {
        val raw = prefs.getString(key(type), null) ?: return@getOrPut mutableListOf()
        try {
            val array = JSONArray(raw)
            MutableList(array.length()) { i -> array.getJSONObject(i).toItem(type) }
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    private fun save(type: ContentType, list: List<StreamItem>) {
        val array = JSONArray()
        list.forEach { array.put(it.toJson()) }
        prefs.edit().putString(key(type), array.toString()).apply()
    }

    private fun StreamItem.toJson() = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("image", image ?: "")
        .put("category", categoryId ?: "")
        .put("num", num)
        .put("added", added)
        .put("rating", rating ?: "")
        .put("ext", extension ?: "")
        .put("url", url ?: "")

    private fun JSONObject.toItem(type: ContentType) = StreamItem(
        type = type,
        id = getString("id"),
        name = optString("name"),
        image = optString("image").ifEmpty { null },
        categoryId = optString("category").ifEmpty { null },
        num = optInt("num"),
        added = optLong("added"),
        rating = optString("rating").ifEmpty { null },
        extension = optString("ext").ifEmpty { null },
        url = optString("url").ifEmpty { null },
    )
}

/** Mémorise où l'utilisateur s'est arrêté dans un film ou un épisode (pour chaque playlist). */
class PlaybackProgress(context: Context, private val keyPrefix: () -> String) {

    private val prefs = context.getSharedPreferences("progress", Context.MODE_PRIVATE)

    val version = mutableIntStateOf(0)

    fun save(key: String, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0) return
        val position = if (positionMs >= durationMs * WATCHED_RATIO) durationMs else positionMs
        if (position < MIN_POSITION_MS) return
        prefs.edit().putString(keyPrefix() + key, "$position;$durationMs").apply()
        version.intValue++
    }

    /** Position de reprise, ou null si rien à reprendre (pas commencé ou terminé). */
    fun resumePosition(key: String): Long? {
        val (position, duration) = read(key) ?: return null
        return position.takeIf { it < duration * WATCHED_RATIO }
    }

    /** Avancement entre 0 et 1, ou null si jamais regardé. */
    fun fraction(key: String): Float? {
        version.intValue
        val (position, duration) = read(key) ?: return null
        return (position.toFloat() / duration).coerceIn(0f, 1f)
    }

    /** Efface l'historique de la playlist active. */
    fun clearAll() = clearPlaylist(keyPrefix())

    fun clearPlaylist(prefix: String) {
        val editor = prefs.edit()
        prefs.all.keys
            .filter { key -> if (prefix.isEmpty()) KEY_PATTERN.matches(key) else key.startsWith(prefix) }
            .forEach { editor.remove(it) }
        editor.apply()
        version.intValue++
    }

    private fun read(key: String): Pair<Long, Long>? {
        val raw = prefs.getString(keyPrefix() + key, null) ?: return null
        val parts = raw.split(';')
        val position = parts.getOrNull(0)?.toLongOrNull() ?: return null
        val duration = parts.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        return position to duration
    }

    companion object {
        const val WATCHED_RATIO = 0.95
        private const val MIN_POSITION_MS = 15_000L

        /** Clés sans préfixe (playlist reprise des versions précédentes). */
        private val KEY_PATTERN = Regex("(movie|episode)_.*")

        fun movieKey(id: String) = "movie_$id"
        fun episodeKey(id: String) = "episode_$id"
    }
}
