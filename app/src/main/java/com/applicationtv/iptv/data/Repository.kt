package com.applicationtv.iptv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Point d'accès unique aux contenus, quelle que soit la connexion choisie
 * (serveur Xtream Codes ou lien M3U), avec un cache en mémoire pour que la
 * navigation entre les dossiers soit instantanée.
 */
class Repository(private val settings: AppSettings, cacheDir: File) {

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build())
        }
        .build()

    private val xtream = XtreamApi(client)
    private val m3u = M3uSource(client, File(cacheDir, "m3u"))

    // Typés en MutableMap : évite ConcurrentHashMap.keySet() absent avant Android 7.
    private val categoriesCache: MutableMap<ContentType, List<Category>> = ConcurrentHashMap()
    private val streamsCache: MutableMap<String, List<StreamItem>> = ConcurrentHashMap()
    private val vodCache: MutableMap<String, VodInfo> = ConcurrentHashMap()
    private val seriesCache: MutableMap<String, SeriesDetails> = ConcurrentHashMap()

    @Volatile
    var account: AccountInfo? = null
        private set

    private val credentials get() = settings.credentials
    private val isM3u get() = settings.loginMode == LoginMode.M3U

    private suspend fun playlist(): M3uPlaylist = m3u.playlist(settings.m3uUrl)

    // ------------------------------------------------------------------ Connexion

    suspend fun loginXtream(server: String, username: String, password: String): AccountInfo {
        val info = io { xtream.login(Credentials(server, username, password)) }
        clearCache()
        account = info
        return info
    }

    /** Télécharge et lit la liste M3U ; renvoie son contenu si elle est valide. */
    suspend fun loginM3u(url: String): M3uPlaylist {
        clearCache()
        account = null
        return m3u.playlist(url.trim(), forceDownload = true)
    }

    /** Infos de l'abonnement (Xtream uniquement ; null pour une liste M3U). */
    suspend fun refreshAccount(): AccountInfo? {
        if (isM3u) return null
        return io { xtream.login(credentials) }.also { account = it }
    }

    /** Résumé du contenu de la liste M3U chargée (ex. « 850 chaînes · 3 200 films · 410 séries »). */
    fun m3uSummary(): String? = m3u.loaded(settings.m3uUrl)?.let {
        "${it.count(ContentType.LIVE)} chaînes · ${it.count(ContentType.MOVIE)} films · ${it.count(ContentType.SERIES)} séries"
    }

    // ------------------------------------------------------------------ Contenus

    suspend fun categories(type: ContentType): List<Category> {
        categoriesCache[type]?.let { return it }
        val result = if (isM3u) {
            playlist().categories[type].orEmpty()
        } else {
            io { xtream.categories(credentials, type) }
        }
        categoriesCache[type] = result
        return result
    }

    /** Contenus d'un dossier ([categoryId]) ou de toute la rubrique (null). */
    suspend fun streams(type: ContentType, categoryId: String?): List<StreamItem> {
        val key = cacheKey(type, categoryId)
        streamsCache[key]?.let { return it }
        val all = if (isM3u) playlist().items[type].orEmpty() else streamsCache[cacheKey(type, null)]
        if (categoryId == null && all != null) return all.also { streamsCache[key] = it }
        if (all != null && categoryId != null) {
            return io { all.filter { it.categoryId == categoryId } }.also { streamsCache[key] = it }
        }
        return io { xtream.streams(credentials, type, categoryId) }.also { streamsCache[key] = it }
    }

    /** Cherche un élément déjà chargé (pour afficher immédiatement nom et image). */
    fun findCached(type: ContentType, id: String): StreamItem? {
        if (isM3u) {
            m3u.loaded(settings.m3uUrl)?.items?.get(type)?.firstOrNull { it.id == id }?.let { return it }
        }
        return streamsCache.entries.asSequence()
            .filter { it.key.startsWith("${type.name}|") }
            .flatMap { it.value.asSequence() }
            .firstOrNull { it.id == id }
    }

    suspend fun vodInfo(id: String): VodInfo {
        vodCache[id]?.let { return it }
        val info = if (isM3u) {
            val item = playlist().items[ContentType.MOVIE]?.firstOrNull { it.id == id }
                ?: throw IOException("Ce film n'est plus dans la liste.")
            VodInfo(
                id = id, name = item.name, poster = item.image, backdrop = null, plot = null,
                genre = null, cast = null, director = null, releaseDate = null, duration = null,
                rating = null, extension = item.extension, url = item.url,
            )
        } else {
            io { xtream.vodInfo(credentials, id) }
        }
        vodCache[id] = info
        return info
    }

    suspend fun seriesInfo(id: String): SeriesDetails {
        seriesCache[id]?.let { return it }
        val details = if (isM3u) {
            playlist().series[id] ?: throw IOException("Cette série n'est plus dans la liste.")
        } else {
            io { xtream.seriesInfo(credentials, id) }
        }
        seriesCache[id] = details
        return details
    }

    /** Programme TV en cours (Xtream uniquement). */
    suspend fun shortEpg(streamId: String): List<EpgEntry> =
        if (isM3u) emptyList() else io { xtream.shortEpg(credentials, streamId) }

    /** Vide le cache ; pour une liste M3U, elle sera téléchargée à nouveau. */
    fun clearCache(type: ContentType? = null) {
        if (type == null || isM3u) {
            categoriesCache.clear()
            streamsCache.clear()
            vodCache.clear()
            seriesCache.clear()
            m3u.clear()
        } else {
            categoriesCache.remove(type)
            streamsCache.keys.removeAll { it.startsWith("${type.name}|") }
        }
    }

    fun movieUrl(id: String, extension: String?) = StreamUrls.movie(credentials, id, extension)

    private fun cacheKey(type: ContentType, categoryId: String?) = "${type.name}|${categoryId ?: "*"}"

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    companion object {
        const val USER_AGENT = "ApplicationTV/1.0 (Linux; Android)"
    }
}

/** Tri, filtrage et recherche communs à toutes les listes. */
object Catalog {
    private val collator: Collator = Collator.getInstance(Locale.FRENCH).apply {
        strength = Collator.PRIMARY
    }
    private val adultPattern = Regex("(?i)(adult|xxx|porn|\\+\\s?18|18\\s?\\+|for adults)")
    private val diacritics = Regex("\\p{Mn}+")

    fun isAdult(name: String) = adultPattern.containsMatchIn(name)

    fun sortFolders(list: List<Category>, sort: FolderSort): List<Category> = when (sort) {
        FolderSort.PROVIDER -> list
        FolderSort.ALPHABETICAL -> list.sortedWith { a, b -> collator.compare(a.name, b.name) }
    }

    fun sortItems(list: List<StreamItem>, sort: ItemSort): List<StreamItem> = when (sort) {
        ItemSort.PROVIDER -> list
        ItemSort.ALPHABETICAL -> list.sortedWith { a, b -> collator.compare(a.name, b.name) }
        ItemSort.RECENT -> list.sortedByDescending { it.added }
    }

    /** Texte en minuscules et sans accents, pour une recherche tolérante. */
    fun normalize(text: String): String =
        diacritics.replace(Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD), "")
}
