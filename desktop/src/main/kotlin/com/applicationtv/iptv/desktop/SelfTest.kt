package com.applicationtv.iptv.desktop

import android.content.Context
import com.applicationtv.iptv.data.AppSettings
import com.applicationtv.iptv.data.LoginMode
import com.applicationtv.iptv.data.Playlist
import com.applicationtv.iptv.desktop.player.Vlc
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Vérification de l'installation (lancée par la compilation GitHub avec « --self-test=fichier ») :
 * chargement de VLC, lecture d'un petit son et enregistrement des réglages.
 */
object SelfTest {

    fun run(outputPath: String): Int {
        val lines = mutableListOf<String>()
        var ok = true

        lines += "Version : ${Desktop.version}"
        lines += "Dossier VLC : ${Vlc.bundledDirectory()?.absolutePath ?: "absent"}"
        if (Vlc.bundledDirectory() == null) ok = false

        try {
            val factory = Vlc.newFactory("--aout=dummy", "--vout=dummy")
            lines += "VLC : ${factory.application().version()}"
            val player = factory.mediaPlayers().newMediaPlayer()
            val started = CountDownLatch(1)
            var failed = false
            player.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
                override fun playing(mediaPlayer: MediaPlayer) = started.countDown()
                override fun finished(mediaPlayer: MediaPlayer) = started.countDown()
                override fun error(mediaPlayer: MediaPlayer) {
                    failed = true
                    started.countDown()
                }
            })
            val sound = silentWav()
            player.media().play(sound.absolutePath)
            val reached = started.await(20, TimeUnit.SECONDS)
            if (reached && !failed) {
                lines += "Lecture : OK"
            } else {
                ok = false
                lines += "Lecture : ÉCHEC (${if (failed) "erreur VLC" else "délai dépassé"})"
            }
            player.controls().stop()
            player.release()
            factory.release()
            sound.delete()
        } catch (e: Throwable) {
            ok = false
            lines += "VLC : ÉCHEC ${e.javaClass.simpleName} ${e.message}"
        }

        try {
            val dir = Files.createTempDirectory("tvpro-test").toFile()
            val settings = AppSettings(Context(dir))
            settings.savePlaylist(Playlist("test", "Salon", LoginMode.XTREAM, "http://exemple.tv:8080/", "jean", "été"))
            settings.setActive("test")
            val reloaded = AppSettings(Context(dir))
            val playlist = reloaded.activePlaylist
            if (playlist?.name == "Salon" && playlist.password == "été") {
                lines += "Réglages : OK"
            } else {
                ok = false
                lines += "Réglages : ÉCHEC"
            }
            dir.deleteRecursively()
        } catch (e: Throwable) {
            ok = false
            lines += "Réglages : ÉCHEC ${e.javaClass.simpleName} ${e.message}"
        }

        lines += if (ok) "RESULTAT: OK" else "RESULTAT: ECHEC"
        val text = lines.joinToString("\n")
        println(text)
        if (outputPath.isNotEmpty()) File(outputPath).writeText(text, Charsets.UTF_8)
        return if (ok) 0 else 1
    }

    /** Fichier WAV d'une demi-seconde de silence. */
    private fun silentWav(): File {
        val rate = 8000
        val samples = rate / 2
        val data = ByteArray(samples * 2)
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            fun intLe(v: Int) = out.writeInt(Integer.reverseBytes(v))
            fun shortLe(v: Int) = out.writeShort(java.lang.Short.reverseBytes(v.toShort()).toInt())
            out.writeBytes("RIFF")
            intLe(36 + data.size)
            out.writeBytes("WAVEfmt ")
            intLe(16)
            shortLe(1) // PCM
            shortLe(1) // mono
            intLe(rate)
            intLe(rate * 2)
            shortLe(2)
            shortLe(16)
            out.writeBytes("data")
            intLe(data.size)
            out.write(data)
        }
        return File.createTempFile("tvpro-test", ".wav").apply { writeBytes(bytes.toByteArray()) }
    }
}
