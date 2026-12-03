package com.applicationtv.iptv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Point d'accès unique aux données du serveur, avec un cache en mémoire
 * pour que la navigation entre les dossiers soit instantanée.
 */
class Repository(private val settings: AppSettings) {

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

    private val api = XtreamApi(client)

    // Typés en MutableMap : évite ConcurrentHashMap.keySet() absent avant Android 7.
    private val categoriesCache: MutableMap<ContentType, List<Category>> = ConcurrentHashMap()
    private val streamsCache: MutableMap<String, List<StreamItem>> = ConcurrentHashMap()
    private val vodCache: MutableMap<String, VodInfo> = ConcurrentHashMap()
    private val seriesCache: MutableMap<String, SeriesDetails> = ConcurrentHashMap()

    @Volatile
    var account: AccountInfo? = null
        private set

    private val credentials get() = settings.credentials

    suspend fun login(server: String, username: String, password: String): AccountInfo = io {
        api.login(Credentials(server, username, password))
    }.also {
        clearCache()
        account = it
    }

    suspend fun refreshAccount(): AccountInfo = io { api.login(credentials) }.also { account = it }

    suspend fun categories(type: ContentType): List<Category> =
        categoriesCache[type] ?: io { api.categories(credentials, type) }.also { categoriesCache[type] = it }

    /** Contenus d'un dossier ([categoryId]) ou de toute la rubrique (null). */
    suspend fun streams(type: ContentType, categoryId: String?): List<StreamItem> {
        val key = cacheKey(type, categoryId)
        streamsCache[key]?.let { return it }
        if (categoryId != null) {
            streamsCache[cacheKey(type, null)]?.let { all ->
                return all.filter { it.categoryId == categoryId }.also { streamsCache[key] = it }
            }
        }
        return io { api.streams(credentials, type, categoryId) }.also { streamsCache[key] = it }
    }

    /** Cherche un élément déjà chargé (pour afficher immédiatement nom et image). */
    fun findCached(type: ContentType, id: String): StreamItem? =
        streamsCache.entries.asSequence()
            .filter { it.key.startsWith("${type.name}|") }
            .flatMap { it.value.asSequence() }
            .firstOrNull { it.id == id }

    suspend fun vodInfo(id: String): VodInfo =
        vodCache[id] ?: io { api.vodInfo(credentials, id) }.also { vodCache[id] = it }

    suspend fun seriesInfo(id: String): SeriesDetails =
        seriesCache[id] ?: io { api.seriesInfo(credentials, id) }.also { seriesCache[id] = it }

    suspend fun shortEpg(streamId: String): List<EpgEntry> = io { api.shortEpg(credentials, streamId) }

    fun clearCache(type: ContentType? = null) {
        if (type == null) {
            categoriesCache.clear()
            streamsCache.clear()
            vodCache.clear()
            seriesCache.clear()
        } else {
            categoriesCache.remove(type)
            streamsCache.keys.removeAll { it.startsWith("${type.name}|") }
        }
    }

    fun liveUrl(id: String, hls: Boolean) = StreamUrls.live(credentials, id, hls)
    fun movieUrl(id: String, extension: String?) = StreamUrls.movie(credentials, id, extension)
    fun episodeUrl(id: String, extension: String?) = StreamUrls.episode(credentials, id, extension)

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
