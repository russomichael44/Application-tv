package com.applicationtv.iptv.desktop

import android.content.Context
import com.applicationtv.iptv.data.AppSettings
import com.applicationtv.iptv.data.Credentials
import com.applicationtv.iptv.data.Episode
import com.applicationtv.iptv.data.Favorites
import com.applicationtv.iptv.data.LiveFormat
import com.applicationtv.iptv.data.PlaybackProgress
import com.applicationtv.iptv.data.Repository
import com.applicationtv.iptv.data.SeriesDetails
import com.applicationtv.iptv.data.StreamItem
import com.applicationtv.iptv.data.StreamUrls
import java.io.File

/** Données de l'application Windows (mêmes classes que la version Android). */
object Desktop {
    /** Réglages, playlists, favoris : %APPDATA%\TVPro */
    val dataDir: File = appDir("APPDATA", "TVPro")

    /** Listes M3U en cache : %LOCALAPPDATA%\TVPro\cache */
    private val cacheDir: File = File(appDir("LOCALAPPDATA", "TVPro"), "cache")

    private val context = Context(File(dataDir, "reglages"))
    val settings = AppSettings(context)
    val repository = Repository(settings, cacheDir)
    private val prefix = { AppSettings.storagePrefix(settings.activePlaylist?.id) }
    val favorites = Favorites(context, prefix)
    val progress = PlaybackProgress(context, prefix)

    /** Version de l'installateur (ex. « 1.0.42 »). */
    val version: String = System.getProperty("jpackage.app-version") ?: "dev"

    /** Supprime une playlist avec ses favoris, son historique et sa liste en cache. */
    fun deletePlaylist(id: String) {
        val playlist = settings.playlists.firstOrNull { it.id == id } ?: return
        val storage = AppSettings.storagePrefix(id)
        favorites.clearPlaylist(storage)
        progress.clearPlaylist(storage)
        repository.forget(playlist)
        settings.removePlaylist(id)
    }

    private fun appDir(variable: String, name: String): File {
        val base = System.getenv(variable)?.takeIf { it.isNotBlank() }
            ?: File(System.getProperty("user.home"), ".tvpro").path
        return File(base, name).apply { mkdirs() }
    }
}

/** Un élément de la file de lecture. */
data class PlayItem(
    /** Clé de mémorisation de la position (null pour le direct). */
    val progressKey: String?,
    val title: String,
    val subtitle: String?,
    val url: String,
    val isLive: Boolean,
    val streamId: String,
)

/** Construction des files de lecture (comme sur Android). */
object Playback {

    fun liveItems(channels: List<StreamItem>): List<PlayItem> {
        val hls = Desktop.settings.preferences.liveFormat == LiveFormat.HLS
        val credentials = Desktop.settings.credentials
        return channels.map {
            PlayItem(
                progressKey = null,
                title = it.name,
                subtitle = it.num.takeIf { n -> n > 0 }?.toString(),
                url = it.url ?: StreamUrls.live(credentials, it.id, hls),
                isLive = true,
                streamId = it.id,
            )
        }
    }

    fun movieItem(id: String, name: String, extension: String?, directUrl: String?) = PlayItem(
        progressKey = PlaybackProgress.movieKey(id),
        title = name,
        subtitle = null,
        url = directUrl ?: Desktop.repository.movieUrl(id, extension),
        isLive = false,
        streamId = id,
    )

    fun episodeItems(series: SeriesDetails): List<PlayItem> {
        val credentials = Desktop.settings.credentials
        return series.episodes.map { episodeItem(series, it, credentials) }
    }

    private fun episodeItem(series: SeriesDetails, episode: Episode, credentials: Credentials) = PlayItem(
        progressKey = PlaybackProgress.episodeKey(episode.id),
        title = "${series.name} · ${episodeCode(episode)}",
        subtitle = episode.title,
        url = episode.url ?: StreamUrls.episode(credentials, episode.id, episode.extension),
        isLive = false,
        streamId = episode.id,
    )

    fun episodeCode(episode: Episode) = "S${episode.season} É${episode.number}"
}
