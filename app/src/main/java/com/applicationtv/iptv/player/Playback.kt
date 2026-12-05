package com.applicationtv.iptv.player

import android.content.Context
import android.content.Intent
import com.applicationtv.iptv.IptvApplication
import com.applicationtv.iptv.data.Credentials
import com.applicationtv.iptv.data.Episode
import com.applicationtv.iptv.data.LiveFormat
import com.applicationtv.iptv.data.PlaybackProgress
import com.applicationtv.iptv.data.PlayerChoice
import com.applicationtv.iptv.data.SeriesDetails
import com.applicationtv.iptv.data.StreamItem
import com.applicationtv.iptv.data.StreamUrls

/** Un élément de la file de lecture. */
data class PlayItem(
    /** Clé de mémorisation de la position (null pour le direct). */
    val progressKey: String?,
    val title: String,
    val subtitle: String?,
    val url: String,
    val isLive: Boolean,
    val streamId: String,
    /** Logo ou affiche (affiché sur la TV pendant la diffusion Chromecast). */
    val image: String? = null,
)

/** File de lecture partagée entre les écrans et le lecteur. */
object PlayerQueue {
    var items: List<PlayItem> = emptyList()
    var index: Int = 0
    /** Ignorer la reprise pour le premier élément lancé (« Depuis le début »). */
    var startFromBeginning: Boolean = false
}

object Playback {

    private val app get() = IptvApplication.instance

    fun liveItems(channels: List<StreamItem>): List<PlayItem> {
        val hls = app.settings.preferences.liveFormat == LiveFormat.HLS
        val credentials = app.settings.credentials
        return channels.map {
            PlayItem(
                progressKey = null,
                title = it.name,
                subtitle = it.num.takeIf { n -> n > 0 }?.toString(),
                url = it.url ?: StreamUrls.live(credentials, it.id, hls),
                isLive = true,
                streamId = it.id,
                image = it.image,
            )
        }
    }

    fun movieItem(id: String, name: String, extension: String?, directUrl: String?) = PlayItem(
        progressKey = PlaybackProgress.movieKey(id),
        title = name,
        subtitle = null,
        url = directUrl ?: app.repository.movieUrl(id, extension),
        isLive = false,
        streamId = id,
    )

    fun episodeItems(series: SeriesDetails): List<PlayItem> {
        val credentials = app.settings.credentials
        return series.episodes.map { episode -> episodeItem(series, episode, credentials) }
    }

    private fun episodeItem(series: SeriesDetails, episode: Episode, credentials: Credentials) =
        PlayItem(
            progressKey = PlaybackProgress.episodeKey(episode.id),
            title = "${series.name} · ${episodeCode(episode)}",
            subtitle = episode.title,
            url = episode.url ?: StreamUrls.episode(credentials, episode.id, episode.extension),
            isLive = false,
            streamId = episode.id,
        )

    fun episodeCode(episode: Episode) = "S${episode.season} É${episode.number}"

    /** Lance la lecture avec le lecteur choisi dans les paramètres (intégré, VLC…). */
    fun start(context: Context, items: List<PlayItem>, index: Int, fromBeginning: Boolean = false) {
        if (items.isEmpty()) return
        val safeIndex = index.coerceIn(0, items.lastIndex)
        PlayerQueue.items = items
        PlayerQueue.index = safeIndex
        PlayerQueue.startFromBeginning = fromBeginning

        val prefs = app.settings.preferences
        val external = prefs.player == PlayerChoice.EXTERNAL && prefs.externalScope.includes(items[safeIndex].isLive)
        val screen = if (external) ExternalPlayerActivity::class.java else PlayerActivity::class.java
        context.startActivity(Intent(context, screen))
    }
}
