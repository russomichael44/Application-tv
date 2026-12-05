package com.applicationtv.iptv.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import com.applicationtv.iptv.data.ContentType
import com.applicationtv.iptv.data.LoginMode
import com.applicationtv.iptv.data.Playlist
import com.applicationtv.iptv.desktop.ui.App
import com.applicationtv.iptv.desktop.ui.CategoriesScreen
import com.applicationtv.iptv.desktop.ui.LocalPalette
import com.applicationtv.iptv.desktop.ui.SettingsScreen
import com.applicationtv.iptv.desktop.ui.TvProTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

/**
 * Vérification de l'interface (compilation GitHub, option « --captures=dossier ») :
 * les principaux écrans sont dessinés hors écran et enregistrés en PNG.
 * Une erreur dans un écran fait échouer la vérification.
 */
object Captures {

    fun run(directory: String): Int {
        val dir = File(directory.ifEmpty { "captures" }).apply { mkdirs() }
        var ok = true
        fun shot(name: String, content: @Composable () -> Unit) {
            ok = capture(File(dir, "$name.png"), content) && ok
        }

        // 1. Premier lancement : aucune playlist.
        shot("1-premier-lancement") { App() }

        // 2. Avec une playlist (serveur fictif : les listes affichent une erreur de connexion).
        val demo = Playlist("demo", "Démo", LoginMode.XTREAM, "http://exemple.invalid:8080/", "demo", "demo")
        Desktop.settings.savePlaylist(demo)
        Desktop.settings.setActive(demo.id)
        shot("2-accueil") { App() }
        shot("3-parametres") { Themed { SettingsScreen(onBack = {}, onPlaylists = {}) } }
        shot("4-chaines") { Themed { CategoriesScreen(ContentType.LIVE, onBack = {}, onOpenFolder = {}) } }

        Desktop.deletePlaylist(demo.id)
        println(if (ok) "CAPTURES: OK" else "CAPTURES: ECHEC")
        return if (ok) 0 else 1
    }

    @Composable
    private fun Themed(content: @Composable () -> Unit) {
        val prefs = Desktop.settings.preferences
        TvProTheme(prefs.theme, prefs.textSize.scale) {
            Box(Modifier.fillMaxSize().background(LocalPalette.current.background)) { content() }
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun capture(file: File, content: @Composable () -> Unit): Boolean = try {
        val scene = ImageComposeScene(width = 1280, height = 800, density = Density(1f), content = content)
        try {
            var image = scene.render(0L)
            // Laisse le temps aux chargements (réseau, images) de se terminer.
            for (step in 1..6) {
                Thread.sleep(500)
                image = scene.render(step * 500_000_000L)
            }
            val data = image.encodeToData(EncodedImageFormat.PNG) ?: error("encodage PNG impossible")
            file.writeBytes(data.bytes)
            println("Capture ${file.name} : OK")
            true
        } finally {
            scene.close()
        }
    } catch (e: Throwable) {
        println("Capture ${file.name} : ÉCHEC ${e.javaClass.name} ${e.message}")
        e.printStackTrace()
        false
    }
}
