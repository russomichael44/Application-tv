package com.applicationtv.iptv.desktop.player

import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.factory.discovery.strategy.NativeDiscoveryStrategy
import java.io.File

/**
 * Accès à VLC (libvlc). La version installée par TVPro est fournie dans le dossier
 * « vlc » de l'application ; à défaut (développement), un VLC installé sur le PC est utilisé.
 */
object Vlc {

    private val baseOptions = arrayOf(
        "--no-video-title-show",
        "--no-snapshot-preview",
        "--no-stats",
        "--quiet",
    )

    private var factory: MediaPlayerFactory? = null

    /** Message d'erreur si VLC n'a pas pu être chargé. */
    var error: String? = null
        private set

    var version: String? = null
        private set

    /** Fabrique partagée (null si VLC est introuvable). */
    @Synchronized
    fun factory(): MediaPlayerFactory? {
        factory?.let { return it }
        if (error != null) return null
        return try {
            newFactory().also {
                factory = it
                version = it.application().version()
            }
        } catch (e: Throwable) {
            error = e.message ?: e.javaClass.simpleName
            null
        }
    }

    /** Nouvelle fabrique VLC avec des options supplémentaires (ex. pour l'auto-test). */
    fun newFactory(vararg extraOptions: String): MediaPlayerFactory {
        val bundled = bundledDirectory()
        val discovery = if (bundled != null) NativeDiscovery(BundledVlc(bundled)) else NativeDiscovery()
        return MediaPlayerFactory(discovery, *(baseOptions + extraOptions))
    }

    @Synchronized
    fun release() {
        factory?.release()
        factory = null
    }

    /** Dossier « vlc » livré avec l'application (libvlc.dll, libvlccore.dll, plugins). */
    fun bundledDirectory(): File? {
        val resources = System.getProperty("compose.application.resources.dir") ?: return null
        return File(resources, "vlc").takeIf { File(it, "libvlc.dll").isFile }
    }
}

/** Indique à vlcj d'utiliser le VLC fourni avec l'application. */
private class BundledVlc(private val directory: File) : NativeDiscoveryStrategy {
    override fun supported(): Boolean = true
    override fun discover(): String = directory.absolutePath
    override fun onFound(path: String): Boolean = true

    // Sous Windows, libvlc trouve ses modules dans le dossier « plugins » situé à côté d'elle.
    override fun onSetPluginPath(path: String): Boolean = true
}
