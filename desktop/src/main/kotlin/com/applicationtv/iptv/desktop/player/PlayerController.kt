package com.applicationtv.iptv.desktop.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.applicationtv.iptv.data.AspectMode
import com.applicationtv.iptv.data.BufferSize
import com.applicationtv.iptv.desktop.Desktop
import com.applicationtv.iptv.desktop.PlayItem
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer
import java.awt.BorderLayout
import java.awt.Canvas
import java.awt.Cursor
import java.awt.Point
import java.awt.Toolkit
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage
import javax.swing.JPanel
import javax.swing.SwingUtilities
import javax.swing.Timer

/** Piste audio ou de sous-titres. */
class Track(val id: Int, val name: String)

/** Volume gardé d'une lecture à l'autre. */
private object PlayerMemory {
    var volume = 100
    var muted = false
}

/**
 * Lecture avec VLC dans la fenêtre TVPro. Toutes les méthodes s'appellent depuis
 * le fil de l'interface (EDT) ; les événements de VLC y sont renvoyés.
 */
class PlayerController(factory: MediaPlayerFactory, val items: List<PlayItem>, startIndex: Int) {

    /** Surface où VLC dessine l'image. */
    val canvas = Canvas().apply {
        background = java.awt.Color.BLACK
        isFocusable = false
    }
    val component = JPanel(BorderLayout()).apply {
        background = java.awt.Color.BLACK
        isFocusable = false
        add(canvas, BorderLayout.CENTER)
    }

    private val player: EmbeddedMediaPlayer = factory.mediaPlayers().newEmbeddedMediaPlayer()
    private val prefs = Desktop.settings.preferences

    var index by mutableIntStateOf(startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
        private set
    val item: PlayItem get() = items[index]

    var playing by mutableStateOf(false)
        private set

    /** Message temporaire (connexion, mise en mémoire…). */
    var status by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var time by mutableLongStateOf(0L)
        private set
    var length by mutableLongStateOf(0L)
        private set
    var seekable by mutableStateOf(false)
        private set
    var volume by mutableIntStateOf(PlayerMemory.volume)
        private set
    var muted by mutableStateOf(PlayerMemory.muted)
        private set
    var aspect by mutableStateOf(prefs.aspect)
        private set

    /** Change quand les pistes audio / sous-titres peuvent avoir changé. */
    var tracksVersion by mutableIntStateOf(0)
        private set

    /** Fin de la file de lecture. */
    var onEnded: () -> Unit = {}

    private var released = false
    private var retries = 0
    private var subtitlesApplied = false
    private var lastSave = 0L
    private var retryTimer: Timer? = null

    init {
        player.videoSurface().set(factory.videoSurfaces().newVideoSurface(canvas))
        // La souris et le clavier restent à TVPro (double-clic, raccourcis).
        player.input().enableMouseInputHandling(false)
        player.input().enableKeyInputHandling(false)
        player.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun playing(mediaPlayer: MediaPlayer) = onUi { onPlaying() }
            override fun paused(mediaPlayer: MediaPlayer) = onUi { playing = false }
            override fun buffering(mediaPlayer: MediaPlayer, newCache: Float) = onUi { onBuffering(newCache) }
            override fun finished(mediaPlayer: MediaPlayer) = onUi { onFinished() }
            override fun error(mediaPlayer: MediaPlayer) = onUi { onError() }
        })
        canvas.addComponentListener(object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent) {
                if (aspect == AspectMode.FILL || aspect == AspectMode.ZOOM) applyAspect()
            }
        })
    }

    private fun onUi(block: () -> Unit) = SwingUtilities.invokeLater { if (!released) block() }

    /** Prête à afficher l'image (la surface doit être visible à l'écran). */
    val ready: Boolean get() = canvas.isDisplayable && canvas.width > 0

    fun start(fromBeginning: Boolean) {
        if (released || items.isEmpty()) return
        open(fromBeginning)
    }

    /** Lit l'élément [target] de la file. */
    fun play(target: Int, fromBeginning: Boolean = false) {
        if (released || target !in items.indices) return
        saveProgress()
        cancelRetry()
        index = target
        retries = 0
        open(fromBeginning)
    }

    fun next() = play(index + 1)
    fun previous() = play(index - 1)
    val hasNext: Boolean get() = index < items.lastIndex
    val hasPrevious: Boolean get() = index > 0

    fun retry() {
        cancelRetry()
        retries = 0
        saveProgress()
        open(fromBeginning = false)
    }

    private fun open(fromBeginning: Boolean) {
        val current = item
        error = null
        status = if (current.isLive) "Connexion à la chaîne…" else "Chargement…"
        playing = false
        time = 0
        length = 0
        seekable = false
        subtitlesApplied = false
        tracksVersion++
        val key = current.progressKey
        val resumeAt = if (fromBeginning || key == null || !prefs.resume) null else Desktop.progress.resumePosition(key)
        val options = buildList {
            add(":network-caching=${cacheMs(prefs.buffer)}")
            prefs.audioLanguage.code?.let { add(":audio-language=$it") }
            if (current.isLive) add(":http-reconnect")
            if (resumeAt != null) add(":start-time=${resumeAt / 1000}")
        }
        if (!player.media().play(current.url, *options.toTypedArray())) {
            status = null
            error = "Adresse de lecture invalide."
        }
    }

    private fun onPlaying() {
        playing = true
        status = null
        error = null
        retries = 0
        length = player.status().length()
        seekable = player.status().isSeekable
        player.audio().setVolume(volume)
        player.audio().setMute(muted)
        applyAspect()
        tracksVersion++
    }

    private fun onBuffering(cache: Float) {
        if (error != null) return
        status = if (cache < 100f) "Mise en mémoire… ${cache.toInt()} %" else null
    }

    private fun onFinished() {
        playing = false
        if (item.isLive) {
            retryLater()
            return
        }
        if (length > 0) time = length // vu en entier
        saveProgress()
        if (prefs.autoNext && hasNext) play(index + 1) else onEnded()
    }

    private fun onError() {
        playing = false
        if (item.isLive) {
            retryLater()
            return
        }
        status = null
        error = "Lecture impossible : vérifiez votre connexion ou réessayez."
    }

    /** Le direct est relancé automatiquement en cas de coupure (3 essais). */
    private fun retryLater() {
        if (retries >= MAX_RETRIES) {
            status = null
            error = "Cette chaîne ne répond pas. Réessayez ou choisissez une autre chaîne."
            return
        }
        retries++
        status = "Reconnexion… (essai $retries sur $MAX_RETRIES)"
        cancelRetry()
        retryTimer = Timer(3_000) { if (!released) open(fromBeginning = true) }.apply {
            isRepeats = false
            start()
        }
    }

    private fun cancelRetry() {
        retryTimer?.stop()
        retryTimer = null
    }

    /** Appelé deux fois par seconde : position, sous-titres, sauvegarde de la reprise. */
    fun poll() {
        if (released || !playing) return
        val state = player.status()
        time = state.time()
        length = state.length()
        seekable = state.isSeekable
        if (!subtitlesApplied && time > 1_500) {
            subtitlesApplied = true
            applySubtitlePreference()
        }
        val now = System.currentTimeMillis()
        if (now - lastSave > 10_000) {
            lastSave = now
            saveProgress()
        }
    }

    fun saveProgress() {
        val key = item.progressKey ?: return
        if (length > 0 && time > 0) Desktop.progress.save(key, time, length)
    }

    // ------------------------------------------------------------------ Commandes

    fun togglePause() {
        when {
            error != null -> retry()
            player.status().isPlaying -> player.controls().setPause(true)
            else -> player.controls().play()
        }
    }

    fun seekBy(deltaMs: Long) {
        if (!seekable || length <= 0) return
        seekTo(((time + deltaMs).coerceIn(0, length - 1_000)).toFloat() / length)
    }

    fun seekTo(fraction: Float) {
        if (!seekable || length <= 0) return
        val target = (fraction.coerceIn(0f, 1f) * length).toLong().coerceIn(0, (length - 1_000).coerceAtLeast(0))
        player.controls().setTime(target)
        time = target
    }

    fun changeVolume(value: Int) {
        val v = value.coerceIn(0, 150)
        volume = v
        PlayerMemory.volume = v
        player.audio().setVolume(v)
        if (muted && v > 0) toggleMute()
    }

    fun toggleMute() {
        muted = !muted
        PlayerMemory.muted = muted
        player.audio().setMute(muted)
    }

    fun changeAspect(mode: AspectMode) {
        aspect = mode
        applyAspect()
    }

    fun cycleAspect() = changeAspect(AspectMode.entries[(aspect.ordinal + 1) % AspectMode.entries.size])

    private fun applyAspect() {
        val video = player.video()
        val w = canvas.width
        val h = canvas.height
        val screen = if (w > 0 && h > 0) "$w:$h" else null
        when (aspect) {
            AspectMode.FIT -> {
                video.setCropGeometry(null)
                video.setAspectRatio(null)
            }
            AspectMode.FILL -> { // l'image prend la forme de la fenêtre
                video.setCropGeometry(null)
                video.setAspectRatio(screen)
            }
            AspectMode.ZOOM -> { // bords recadrés à la forme de la fenêtre
                video.setAspectRatio(null)
                video.setCropGeometry(screen)
            }
            AspectMode.RATIO_16_9 -> {
                video.setCropGeometry(null)
                video.setAspectRatio("16:9")
            }
            AspectMode.RATIO_4_3 -> {
                video.setCropGeometry(null)
                video.setAspectRatio("4:3")
            }
        }
    }

    fun audioTracks(): List<Track> = player.audio().trackDescriptions()
        .filter { it.id() >= 0 }
        .map { Track(it.id(), it.description()?.takeIf { d -> d.isNotBlank() } ?: "Piste ${it.id()}") }

    fun audioTrack(): Int = player.audio().track()

    fun selectAudio(id: Int) {
        player.audio().setTrack(id)
        tracksVersion++
    }

    fun subtitleTracks(): List<Track> = player.subpictures().trackDescriptions()
        .filter { it.id() >= 0 }
        .map { Track(it.id(), it.description()?.takeIf { d -> d.isNotBlank() } ?: "Sous-titres ${it.id()}") }

    fun subtitleTrack(): Int = player.subpictures().track()

    fun selectSubtitle(id: Int) {
        player.subpictures().setTrack(id)
        tracksVersion++
    }

    private fun applySubtitlePreference() {
        if (prefs.subtitles) {
            subtitleTracks().firstOrNull()?.let { player.subpictures().setTrack(it.id) }
        } else {
            player.subpictures().setTrack(-1)
        }
        tracksVersion++
    }

    // ------------------------------------------------------------------ Souris

    /** Mouvement de souris sur l'image ([onActivity]) et double-clic ([onDoubleClick]). */
    fun listenMouse(onActivity: () -> Unit, onDoubleClick: () -> Unit) {
        val listener = object : MouseAdapter() {
            override fun mouseMoved(e: MouseEvent) = onActivity()
            override fun mouseDragged(e: MouseEvent) = onActivity()
            override fun mouseClicked(e: MouseEvent) {
                onActivity()
                if (e.clickCount == 2) onDoubleClick()
            }
        }
        canvas.addMouseListener(listener)
        canvas.addMouseMotionListener(listener)
    }

    fun hideCursor(hidden: Boolean) {
        val cursor = if (hidden) blankCursor else Cursor.getDefaultCursor()
        canvas.cursor = cursor
        component.cursor = cursor
    }

    fun release() {
        if (released) return
        saveProgress()
        released = true
        cancelRetry()
        try {
            player.controls().stop()
            player.release()
        } catch (e: Throwable) {
            // VLC déjà arrêté
        }
    }

    companion object {
        private const val MAX_RETRIES = 3

        fun cacheMs(buffer: BufferSize): Int = when (buffer) {
            BufferSize.LOW -> 1_000
            BufferSize.NORMAL -> 2_500
            BufferSize.HIGH -> 6_000
        }

        private val blankCursor: Cursor by lazy {
            Toolkit.getDefaultToolkit().createCustomCursor(BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), Point(0, 0), "vide")
        }
    }
}
