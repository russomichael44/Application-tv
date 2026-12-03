package com.applicationtv.iptv.data

import java.util.EnumMap
import java.util.Locale

/** Contenu d'une liste M3U, rangé comme celui d'un serveur Xtream (dossiers, chaînes, films, séries). */
class M3uPlaylist(
    val categories: Map<ContentType, List<Category>>,
    val items: Map<ContentType, List<StreamItem>>,
    val series: Map<String, SeriesDetails>,
) {
    val isEmpty: Boolean get() = items.values.all { it.isEmpty() }

    fun count(type: ContentType): Int = items[type]?.size ?: 0
}

/**
 * Lecture d'une liste M3U / M3U8 (#EXTM3U, #EXTINF…).
 *
 * - Le dossier vient de l'attribut `group-title` (ou de `#EXTGRP`).
 * - Le type (direct, film, série) est déduit de l'adresse : `/live/`, `/movie/`, `/series/`
 *   (listes générées par les serveurs Xtream), sinon de l'extension (.mp4, .mkv… = film).
 * - Les épisodes (« Nom S01 E02 ») sont regroupés en séries et en saisons.
 */
object M3uParser {

    const val NO_GROUP = "Sans dossier"

    private val ATTRIBUTE = Regex("""([A-Za-z0-9_-]+)\s*=\s*"([^"]*)"""")
    private val EPISODE = Regex("""(?i)(?<![a-z0-9])s(\d{1,2})\s*[._-]?\s*e(\d{1,4})(?!\d)""")
    private val EPISODE_FR = Regex("""(?i)saison\s*(\d{1,2})\W{0,3}[éÉe]p(?:isode)?\.?\s*(\d{1,4})""")
    private val VOD_EXTENSIONS = setOf(
        "mp4", "mkv", "avi", "mov", "wmv", "flv", "m4v", "webm", "mpg", "mpeg", "divx", "3gp",
    )
    private val NAME_TRIM = charArrayOf(' ', '-', '|', ':', '.', '_', '–')

    private class Entry(val name: String, val attributes: Map<String, String>)

    private class EpisodeMatch(val season: Int, val episode: Int, val start: Int, val end: Int)

    fun parse(lines: Sequence<String>): M3uPlaylist {
        val builder = Builder()
        var entry: Entry? = null
        var extGroup: String? = null
        for (raw in lines) {
            val line = raw.trim().removePrefix("﻿").trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    entry = parseExtInf(line)
                    extGroup = null
                }
                line.startsWith("#EXTGRP", ignoreCase = true) ->
                    extGroup = line.substringAfter(':', "").trim().ifEmpty { null }
                line.startsWith("#") -> Unit // autres directives (#EXTM3U, #EXTVLCOPT…)
                else -> {
                    // Seules les adresses (http://, rtmp://…) sont des entrées ; le reste est ignoré.
                    if ("://" in line) builder.add(line, entry, extGroup)
                    entry = null
                    extGroup = null
                }
            }
        }
        return builder.build()
    }

    fun parse(text: String): M3uPlaylist = parse(text.lineSequence())

    /** Type de contenu d'une entrée de la liste. */
    fun classify(url: String, name: String): ContentType {
        val path = url.lowercase(Locale.ROOT).substringBefore('?').substringBefore('#')
        when {
            "/series/" in path -> return ContentType.SERIES
            "/movie/" in path || "/movies/" in path -> return ContentType.MOVIE
            "/live/" in path -> return ContentType.LIVE
        }
        val extension = path.substringAfterLast('/').substringAfterLast('.', "")
        if (extension in VOD_EXTENSIONS) {
            return if (findEpisode(name) != null) ContentType.SERIES else ContentType.MOVIE
        }
        return ContentType.LIVE
    }

    private fun parseExtInf(line: String): Entry {
        val body = line.substringAfter(':', "")
        // Le nom affiché se trouve après la première virgule hors des guillemets.
        var inQuotes = false
        var comma = -1
        for (i in body.indices) {
            val c = body[i]
            if (c == '"') {
                inQuotes = !inQuotes
            } else if (c == ',' && !inQuotes) {
                comma = i
                break
            }
        }
        val attributesPart = if (comma >= 0) body.substring(0, comma) else body
        val name = if (comma >= 0) body.substring(comma + 1).trim() else ""
        val attributes = HashMap<String, String>()
        ATTRIBUTE.findAll(attributesPart).forEach {
            attributes[it.groupValues[1].lowercase(Locale.ROOT)] = it.groupValues[2].trim()
        }
        return Entry(name, attributes)
    }

    private fun findEpisode(name: String): EpisodeMatch? {
        val match = EPISODE.find(name) ?: EPISODE_FR.find(name) ?: return null
        val season = match.groupValues[1].toIntOrNull() ?: return null
        val episode = match.groupValues[2].toIntOrNull() ?: return null
        return EpisodeMatch(season, episode, match.range.first, match.range.last + 1)
    }

    /** Identifiant stable (le même à chaque chargement de la liste), utilisé pour les favoris et la reprise. */
    private fun stableId(prefix: Char, a: String, b: String): String {
        val hash = (a.hashCode().toLong() shl 32) xor (b.hashCode().toLong() and 0xffffffffL)
        return "$prefix${java.lang.Long.toHexString(hash)}"
    }

    private fun extensionOf(url: String): String? =
        url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "")
            .lowercase(Locale.ROOT)
            .takeIf { it.length in 2..4 && it.all(Char::isLetterOrDigit) }

    private class SeriesBuilder(val id: String, val name: String, val categoryId: String, var cover: String?) {
        val episodes = ArrayList<Episode>()
    }

    private class Builder {
        private val groups = EnumMap<ContentType, LinkedHashMap<String, String>>(ContentType::class.java)
        private val items = EnumMap<ContentType, ArrayList<StreamItem>>(ContentType::class.java)
        private val series = LinkedHashMap<String, SeriesBuilder>()
        private var position = 0L

        fun add(url: String, entry: Entry?, extGroup: String?) {
            val attributes = entry?.attributes.orEmpty()
            val name = entry?.name?.ifBlank { null }
                ?: attributes["tvg-name"]?.ifBlank { null }
                ?: url.substringBefore('?').substringAfterLast('/').ifBlank { url }
            val group = attributes["group-title"]?.ifBlank { null } ?: extGroup ?: NO_GROUP
            val logo = attributes["tvg-logo"]?.ifBlank { null } ?: attributes["logo"]?.ifBlank { null }
            val type = classify(url, name)
            val categoryId = categoryId(type, group)
            val extension = extensionOf(url)
            position++

            if (type == ContentType.SERIES) {
                addEpisode(url, name, categoryId, logo, extension)
                return
            }
            val list = items.getOrPut(type) { ArrayList() }
            list += StreamItem(
                type = type,
                id = stableId(if (type == ContentType.LIVE) 'l' else 'm', url, name),
                name = name,
                image = logo,
                categoryId = categoryId,
                num = attributes["tvg-chno"]?.toIntOrNull() ?: (list.size + 1),
                added = position,
                rating = null,
                extension = extension,
                url = url,
            )
        }

        private fun addEpisode(url: String, name: String, categoryId: String, logo: String?, extension: String?) {
            val match = findEpisode(name)
            val seriesName = match
                ?.let { name.substring(0, it.start).trim().trimEnd(*NAME_TRIM).trim() }
                ?.ifBlank { null }
                ?: name
            val key = "$categoryId|${seriesName.lowercase(Locale.ROOT)}"
            val builder = series.getOrPut(key) { SeriesBuilder(stableId('s', key, ""), seriesName, categoryId, logo) }
            if (builder.cover == null) builder.cover = logo
            val season = match?.season ?: 1
            val number = match?.episode ?: (builder.episodes.count { it.season == season } + 1)
            val title = match
                ?.let { name.substring(it.end).trim().trimStart(*NAME_TRIM).trim() }
                ?.ifBlank { null }
                ?: "Épisode $number"
            builder.episodes += Episode(
                id = stableId('e', url, name),
                season = season,
                number = number,
                title = title,
                extension = extension,
                plot = null,
                duration = null,
                image = logo,
                url = url,
            )
        }

        private fun categoryId(type: ContentType, group: String): String {
            val map = groups.getOrPut(type) { LinkedHashMap() }
            map[group]?.let { return it }
            val id = "${type.name.lowercase(Locale.ROOT)}-${map.size}"
            map[group] = id
            return id
        }

        fun build(): M3uPlaylist {
            val seriesItems = ArrayList<StreamItem>(series.size)
            val details = HashMap<String, SeriesDetails>(series.size * 2)
            series.values.forEachIndexed { index, s ->
                val episodes = s.episodes.sortedWith(compareBy({ it.season }, { it.number }))
                seriesItems += StreamItem(
                    type = ContentType.SERIES,
                    id = s.id,
                    name = s.name,
                    image = s.cover,
                    categoryId = s.categoryId,
                    num = index + 1,
                    added = index.toLong(),
                    rating = null,
                    extension = null,
                )
                details[s.id] = SeriesDetails(
                    id = s.id, name = s.name, cover = s.cover, backdrop = null, plot = null,
                    genre = null, cast = null, director = null, releaseDate = null, rating = null,
                    seasons = episodes.map { it.season }.distinct(),
                    episodes = episodes,
                )
            }
            val categories = EnumMap<ContentType, List<Category>>(ContentType::class.java)
            val allItems = EnumMap<ContentType, List<StreamItem>>(ContentType::class.java)
            for (type in ContentType.entries) {
                categories[type] = groups[type]?.map { (name, id) -> Category(id, name) }.orEmpty()
                allItems[type] = if (type == ContentType.SERIES) seriesItems else items[type].orEmpty()
            }
            return M3uPlaylist(categories, allItems, details)
        }
    }
}
