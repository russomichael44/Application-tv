package com.applicationtv.iptv.data

/** Les trois rubriques de l'application. */
enum class ContentType(val label: String) {
    LIVE("TV en direct"),
    MOVIE("Films"),
    SERIES("Séries"),
}

/** Un « dossier » (catégorie) renvoyé par le serveur. */
data class Category(
    val id: String,
    val name: String,
)

/** Une chaîne, un film ou une série tels qu'affichés dans les listes. */
data class StreamItem(
    val type: ContentType,
    val id: String,
    val name: String,
    val image: String?,
    val categoryId: String?,
    val num: Int,
    val added: Long,
    val rating: String?,
    val extension: String?,
    /** Adresse de lecture directe (listes M3U) ; null = construite depuis le serveur Xtream. */
    val url: String? = null,
)

data class AccountInfo(
    val username: String,
    val status: String?,
    /** Date d'expiration en secondes (epoch), null = illimité / inconnu. */
    val expiresAt: Long?,
    val maxConnections: String?,
    val activeConnections: String?,
    val isTrial: Boolean,
)

data class VodInfo(
    val id: String,
    val name: String,
    val poster: String?,
    val backdrop: String?,
    val plot: String?,
    val genre: String?,
    val cast: String?,
    val director: String?,
    val releaseDate: String?,
    val duration: String?,
    val rating: String?,
    val extension: String?,
    val url: String? = null,
)

data class Episode(
    val id: String,
    val season: Int,
    val number: Int,
    val title: String,
    val extension: String?,
    val plot: String?,
    val duration: String?,
    val image: String?,
    val url: String? = null,
)

data class SeriesDetails(
    val id: String,
    val name: String,
    val cover: String?,
    val backdrop: String?,
    val plot: String?,
    val genre: String?,
    val cast: String?,
    val director: String?,
    val releaseDate: String?,
    val rating: String?,
    val seasons: List<Int>,
    /** Tous les épisodes, triés par saison puis par numéro. */
    val episodes: List<Episode>,
)

data class EpgEntry(
    val title: String,
    val description: String?,
    /** Début / fin en secondes (epoch). */
    val start: Long,
    val end: Long,
)
