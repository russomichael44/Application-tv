package com.applicationtv.iptv.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.applicationtv.iptv.desktop.player.Vlc
import com.applicationtv.iptv.desktop.ui.App
import org.jetbrains.skia.Image
import java.awt.Dimension
import kotlin.system.exitProcess

/** État de la fenêtre (plein écran du lecteur). */
val LocalWindowState = staticCompositionLocalOf<WindowState> { error("Pas de fenêtre") }

/** Raccourcis clavier : le lecteur les reçoit en premier, Échap revient à l'écran précédent. */
object Keys {
    var playerHandler: ((KeyEvent) -> Boolean)? = null
    var backHandler: (() -> Boolean)? = null

    fun preview(event: KeyEvent): Boolean = playerHandler?.invoke(event) ?: false

    fun fallback(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val back = event.key == Key.Escape || (event.isAltPressed && event.key == Key.DirectionLeft)
        return back && (backHandler?.invoke() ?: false)
    }
}

fun main(args: Array<String>) {
    args.firstOrNull { it.startsWith("--self-test") }?.let {
        exitProcess(SelfTest.run(it.substringAfter("=", "")))
    }
    args.firstOrNull { it.startsWith("--captures") }?.let {
        exitProcess(Captures.run(it.substringAfter("=", "")))
    }

    application {
        val windowState = rememberWindowState(
            width = 1280.dp,
            height = 800.dp,
            position = WindowPosition(Alignment.Center),
        )
        val icon = remember { appIcon() }
        Window(
            onCloseRequest = {
                Vlc.release()
                exitApplication()
            },
            state = windowState,
            title = "TVPro",
            icon = icon,
            onPreviewKeyEvent = { Keys.preview(it) },
            onKeyEvent = { Keys.fallback(it) },
        ) {
            LaunchedEffect(Unit) { window.minimumSize = Dimension(960, 600) }
            CompositionLocalProvider(LocalWindowState provides windowState) {
                App()
            }
        }
    }
}

private fun appIcon(): Painter? = try {
    val bytes = Thread.currentThread().contextClassLoader.getResourceAsStream("tvpro.png")?.use { it.readBytes() }
    bytes?.let { BitmapPainter(Image.makeFromEncoded(it).toComposeImageBitmap()) }
} catch (e: Exception) {
    null
}
