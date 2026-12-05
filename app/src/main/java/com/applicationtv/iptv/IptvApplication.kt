package com.applicationtv.iptv

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.applicationtv.iptv.data.AppSettings
import com.applicationtv.iptv.data.Favorites
import com.applicationtv.iptv.data.PlaybackProgress
import com.applicationtv.iptv.data.Repository

class IptvApplication : Application(), ImageLoaderFactory {

    lateinit var settings: AppSettings
        private set
    lateinit var repository: Repository
        private set
    lateinit var favorites: Favorites
        private set
    lateinit var progress: PlaybackProgress
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings = AppSettings(this)
        repository = Repository(settings, cacheDir)
        val prefix = { AppSettings.storagePrefix(settings.activePlaylist?.id) }
        favorites = Favorites(this, prefix)
        progress = PlaybackProgress(this, prefix)
    }

    /** Supprime une playlist avec ses favoris, son historique et sa liste en cache. */
    fun deletePlaylist(id: String) {
        val playlist = settings.playlists.firstOrNull { it.id == id } ?: return
        val prefix = AppSettings.storagePrefix(id)
        favorites.clearPlaylist(prefix)
        progress.clearPlaylist(prefix)
        repository.forget(playlist)
        settings.removePlaylist(id)
    }

    /** Les logos et affiches sont gardés en cache, même sans en-têtes de cache côté serveur. */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient { repository.client }
        .respectCacheHeaders(false)
        .crossfade(true)
        .build()

    companion object {
        lateinit var instance: IptvApplication
            private set
    }
}
