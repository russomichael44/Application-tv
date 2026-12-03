package com.applicationtv.iptv.player

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.widget.ArrayAdapter
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.SessionProvider
import com.google.android.gms.cast.framework.media.CastMediaOptions
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.images.WebImage

/** Configuration Chromecast (déclarée dans le manifeste). */
class CastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions = CastOptions.Builder()
        .setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
        // Pas de notification : la diffusion se contrôle depuis le lecteur de l'application.
        .setCastMediaOptions(CastMediaOptions.Builder().setNotificationOptions(null).build())
        .setStopReceiverApplicationWhenEndingSession(true)
        .build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}

/**
 * Diffusion vers un Chromecast (ou une TV compatible Chromecast) avec le
 * récepteur multimédia par défaut de Google.
 * Indisponible sur les téléviseurs et sans les services Google Play (ex. Fire TV).
 */
class CastSupport private constructor(
    private val activity: Activity,
    private val castContext: CastContext,
    private val listener: Listener,
) {

    interface Listener {
        /** Un Chromecast vient d'être connecté. */
        fun onCastConnected()

        /** La diffusion va s'arrêter (dernière occasion de lire la position). */
        fun onCastEnding()

        /** La diffusion est terminée. */
        fun onCastDisconnected()

        /** État de lecture sur la TV modifié (lecture, pause, chargement…). */
        fun onCastStatusChanged()

        /** La vidéo diffusée est arrivée à la fin. */
        fun onCastItemEnded()

        fun onCastMessage(message: String)
    }

    private val session: CastSession? get() = castContext.sessionManager.currentCastSession
    private val client: RemoteMediaClient? get() = session?.takeIf { it.isConnected }?.remoteMediaClient
    private var watchedClient: RemoteMediaClient? = null
    private var endNotified = false

    val isConnected: Boolean get() = session?.isConnected == true
    val deviceName: String get() = session?.castDevice?.friendlyName ?: "Chromecast"
    val isPlaying: Boolean get() = client?.isPlaying == true
    val isBuffering: Boolean get() = client?.isBuffering == true || client?.isLoadingNextItem == true
    val positionMs: Long? get() = client?.approximateStreamPosition?.takeIf { it > 0 }
    val durationMs: Long? get() = client?.streamDuration?.takeIf { it > 0 }

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) = Unit
        override fun onSessionStarted(session: CastSession, sessionId: String) = connected()
        override fun onSessionStartFailed(session: CastSession, error: Int) =
            listener.onCastMessage("Connexion au Chromecast impossible.")
        override fun onSessionEnding(session: CastSession) = listener.onCastEnding()
        override fun onSessionEnded(session: CastSession, error: Int) = disconnected()
        override fun onSessionResuming(session: CastSession, sessionId: String) = Unit
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = connected()
        override fun onSessionResumeFailed(session: CastSession, error: Int) = Unit
        override fun onSessionSuspended(session: CastSession, reason: Int) = Unit
    }

    private val clientCallback = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() {
            val status = client?.mediaStatus
            if (status != null && status.playerState == MediaStatus.PLAYER_STATE_IDLE && !endNotified) {
                when (status.idleReason) {
                    MediaStatus.IDLE_REASON_FINISHED -> {
                        endNotified = true
                        listener.onCastItemEnded()
                    }
                    MediaStatus.IDLE_REASON_ERROR -> {
                        endNotified = true
                        listener.onCastMessage(UNSUPPORTED)
                    }
                }
            }
            listener.onCastStatusChanged()
        }
    }

    init {
        castContext.sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
        if (isConnected) watchClient()
    }

    private fun connected() {
        watchClient()
        listener.onCastConnected()
    }

    private fun disconnected() {
        watchedClient?.unregisterCallback(clientCallback)
        watchedClient = null
        listener.onCastDisconnected()
    }

    private fun watchClient() {
        val current = client ?: return
        if (current === watchedClient) return
        watchedClient?.unregisterCallback(clientCallback)
        current.registerCallback(clientCallback)
        watchedClient = current
    }

    /** Envoie [item] au Chromecast. */
    fun load(item: PlayItem, positionMs: Long) {
        watchClient()
        val remote = client ?: return
        val url = CastUrls.castUrl(item.url, item.isLive)
        val metadata = MediaMetadata(
            if (item.isLive) MediaMetadata.MEDIA_TYPE_GENERIC else MediaMetadata.MEDIA_TYPE_MOVIE,
        ).apply {
            putString(MediaMetadata.KEY_TITLE, item.title)
            item.subtitle?.let { putString(MediaMetadata.KEY_SUBTITLE, it) }
            item.image?.takeIf { it.startsWith("http") }?.let { addImage(WebImage(Uri.parse(it))) }
        }
        val info = MediaInfo.Builder(url)
            .setStreamType(if (item.isLive) MediaInfo.STREAM_TYPE_LIVE else MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(CastUrls.contentType(url, item.isLive))
            .setMetadata(metadata)
            .build()
        val request = MediaLoadRequestData.Builder()
            .setMediaInfo(info)
            .setAutoplay(true)
            .setCurrentTime(if (item.isLive) 0L else positionMs.coerceAtLeast(0L))
            .build()
        endNotified = false
        remote.load(request).setResultCallback { result ->
            if (!result.status.isSuccess) listener.onCastMessage(UNSUPPORTED)
        }
    }

    fun togglePause() {
        client?.togglePlayback()
    }

    fun seekTo(positionMs: Long) {
        client?.seek(MediaSeekOptions.Builder().setPosition(positionMs.coerceAtLeast(0L)).build())
    }

    /** Volume de la TV (pas de 5 %). */
    fun changeVolume(up: Boolean) {
        val current = session ?: return
        try {
            current.volume = (current.volume + if (up) 0.05 else -0.05).coerceIn(0.0, 1.0)
        } catch (e: Exception) {
            // volume non modifiable sur cet appareil
        }
    }

    fun stop() {
        castContext.sessionManager.endCurrentSession(true)
    }

    /** Choix du Chromecast (ou arrêt de la diffusion en cours). */
    fun showDevicePicker() {
        if (isConnected) {
            AlertDialog.Builder(activity, DIALOG_THEME)
                .setTitle("Diffusion sur « $deviceName »")
                .setMessage("La vidéo est diffusée sur la TV.")
                .setPositiveButton("Arrêter la diffusion") { _, _ -> stop() }
                .setNegativeButton("Fermer", null)
                .show()
            return
        }
        val selector = castContext.mergedSelector ?: return
        val router = MediaRouter.getInstance(activity)
        val routes = mutableListOf<MediaRouter.RouteInfo>()
        val adapter = ArrayAdapter<String>(activity, android.R.layout.simple_list_item_1)

        fun refresh() {
            routes.clear()
            routes += router.routes.filter { !it.isDefault && it.isEnabled && it.matchesSelector(selector) }
            adapter.clear()
            if (routes.isEmpty()) {
                adapter.add("Recherche des appareils…\n(le téléphone et le Chromecast doivent être sur le même Wi-Fi)")
            } else {
                adapter.addAll(routes.map { it.name })
            }
            adapter.notifyDataSetChanged()
        }

        val callback = object : MediaRouter.Callback() {
            override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
            override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
            override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
        }
        refresh()
        router.addCallback(selector, callback, MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN)
        AlertDialog.Builder(activity, DIALOG_THEME)
            .setTitle("Diffuser sur un Chromecast")
            .setAdapter(adapter) { _, which ->
                routes.getOrNull(which)?.let {
                    listener.onCastMessage("Connexion à « ${it.name} »…")
                    it.select()
                }
            }
            .setNegativeButton("Annuler", null)
            .setOnDismissListener { router.removeCallback(callback) }
            .show()
    }

    fun release() {
        watchedClient?.unregisterCallback(clientCallback)
        watchedClient = null
        castContext.sessionManager.removeSessionManagerListener(sessionListener, CastSession::class.java)
    }

    companion object {
        private val DIALOG_THEME = android.R.style.Theme_Material_Dialog_Alert
        private const val UNSUPPORTED =
            "Le Chromecast ne peut pas lire ce flux (format non pris en charge par le Chromecast)."

        /** null si le Chromecast n'est pas utilisable sur cet appareil. */
        fun create(activity: Activity, listener: Listener): CastSupport? {
            val isTv = (activity.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) ==
                Configuration.UI_MODE_TYPE_TELEVISION
            if (isTv) return null
            return try {
                val available = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(activity)
                if (available != ConnectionResult.SUCCESS) return null
                @Suppress("DEPRECATION")
                CastSupport(activity, CastContext.getSharedInstance(activity), listener)
            } catch (e: Exception) {
                null
            }
        }
    }
}
