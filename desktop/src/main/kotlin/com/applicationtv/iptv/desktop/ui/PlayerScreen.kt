package com.applicationtv.iptv.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import com.applicationtv.iptv.data.AspectMode
import com.applicationtv.iptv.desktop.Keys
import com.applicationtv.iptv.desktop.LocalWindowState
import com.applicationtv.iptv.desktop.PlayItem
import com.applicationtv.iptv.desktop.player.ExternalPlayer
import com.applicationtv.iptv.desktop.player.PlayerController
import com.applicationtv.iptv.desktop.player.Track
import com.applicationtv.iptv.desktop.player.Vlc
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private enum class SidePanel { AUDIO, SUBTITLES, FORMAT, LIST }

private val BarColor = Color(0xFF0C0F15)
private val PanelColor = Color(0xFF131722)

/** Lecteur vidéo (VLC) : direct, films et épisodes. */
@Composable
fun PlayerScreen(items: List<PlayItem>, startIndex: Int, fromBeginning: Boolean, onExit: () -> Unit) {
    val factory = remember { Vlc.factory() }
    if (factory == null || items.isEmpty()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(title = "Lecture impossible", onBack = onExit)
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Filled.ErrorOutline, contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.size(12.dp))
                Text(
                    if (items.isEmpty()) "Rien à lire." else "Le lecteur vidéo (VLC) n'a pas pu démarrer : ${Vlc.error}.\nRéinstallez TVPro.",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.size(16.dp))
                ActionButton("Retour", Icons.AutoMirrored.Filled.ArrowBack, onExit)
            }
        }
        return
    }

    val controller = remember { PlayerController(factory, items, startIndex) }
    val windowState = LocalWindowState.current
    val exit by rememberUpdatedState(onExit)
    var panel by remember { mutableStateOf<SidePanel?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var activity by remember { mutableIntStateOf(0) }
    val previousPlacement = remember {
        mutableStateOf(windowState.placement.takeIf { it != WindowPlacement.Fullscreen } ?: WindowPlacement.Floating)
    }
    val fullscreen = windowState.placement == WindowPlacement.Fullscreen
    val toast = LocalToast.current
    val external = remember { ExternalPlayer.selected() }

    /** Continue la vidéo en cours dans le lecteur externe (VLC…), à la même position. */
    fun openExternal() {
        if (external == null) return
        controller.saveProgress()
        try {
            val name = ExternalPlayer.launch(controller.items, controller.index, fromBeginning = false)
            toast("Lecture dans $name…")
            exit()
        } catch (e: Exception) {
            toast(e.message ?: "Le lecteur externe n'a pas pu s'ouvrir.")
        }
    }

    fun toggleFullscreen() {
        if (windowState.placement == WindowPlacement.Fullscreen) {
            windowState.placement = previousPlacement.value
        } else {
            previousPlacement.value = windowState.placement
            windowState.placement = WindowPlacement.Fullscreen
        }
    }

    fun showControls() {
        activity++
        controlsVisible = true
    }

    DisposableEffect(controller) {
        controller.onEnded = { exit() }
        controller.listenMouse(onActivity = { showControls() }, onDoubleClick = { toggleFullscreen() })
        onDispose {
            Keys.playerHandler = null
            controller.release()
            if (windowState.placement == WindowPlacement.Fullscreen) windowState.placement = previousPlacement.value
        }
    }

    // Démarrage dès que l'image est à l'écran, puis suivi de la position.
    LaunchedEffect(controller) {
        while (!controller.ready) delay(50)
        controller.start(fromBeginning)
        while (true) {
            delay(500)
            controller.poll()
        }
    }

    // En plein écran, les commandes disparaissent après 3 secondes sans mouvement.
    LaunchedEffect(fullscreen, activity, panel, controller.playing) {
        if (!fullscreen) {
            controlsVisible = true
        } else if (panel == null && controller.playing) {
            delay(3_000)
            controlsVisible = false
        }
    }
    LaunchedEffect(fullscreen, controlsVisible) { controller.hideCursor(fullscreen && !controlsVisible) }

    fun handleKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val live = controller.item.isLive
        when (event.key) {
            Key.Spacebar, Key.K -> controller.togglePause()
            Key.DirectionLeft -> if (event.isAltPressed) exit() else controller.seekBy(-10_000)
            Key.DirectionRight -> controller.seekBy(10_000)
            Key.DirectionUp -> if (live) controller.previous() else controller.changeVolume(controller.volume + 5)
            Key.DirectionDown -> if (live) controller.next() else controller.changeVolume(controller.volume - 5)
            Key.PageUp, Key.P -> controller.previous()
            Key.PageDown, Key.N -> controller.next()
            Key.F, Key.F11 -> toggleFullscreen()
            Key.M -> controller.toggleMute()
            Key.A -> controller.cycleAspect()
            Key.E -> openExternal()
            Key.Backspace -> exit()
            Key.Escape -> when {
                panel != null -> panel = null
                windowState.placement == WindowPlacement.Fullscreen -> toggleFullscreen()
                else -> exit()
            }
            else -> return false
        }
        showControls()
        return true
    }
    SideEffect { Keys.playerHandler = { handleKey(it) } }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.weight(1f).fillMaxWidth()) {
            SwingPanel(
                background = Color.Black,
                factory = { controller.component },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            panel?.let { kind ->
                SidePanelView(kind, controller, onClose = { panel = null })
            }
        }
        if (controlsVisible) {
            ControlBar(
                controller = controller,
                fullscreen = fullscreen,
                panel = panel,
                onPanel = { kind -> panel = if (panel == kind) null else kind },
                onFullscreen = { toggleFullscreen() },
                external = external?.name,
                onExternal = { openExternal() },
                onBack = { exit() },
                onActivity = { showControls() },
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ControlBar(
    controller: PlayerController,
    fullscreen: Boolean,
    panel: SidePanel?,
    onPanel: (SidePanel) -> Unit,
    onFullscreen: () -> Unit,
    external: String?,
    onExternal: () -> Unit,
    onBack: () -> Unit,
    onActivity: () -> Unit,
) {
    val item = controller.item
    val live = item.isLive
    Column(
        Modifier
            .fillMaxWidth()
            .background(BarColor)
            .onPointerEvent(PointerEventType.Move) { onActivity() }
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
    ) {
        if (!live && controller.length > 0) SeekRow(controller)
        Row(verticalAlignment = Alignment.CenterVertically) {
            BarButton(Icons.AutoMirrored.Filled.ArrowBack, "Retour (Échap)", onBack)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                val title = if (live && item.subtitle != null) "${item.subtitle}  ${item.title}" else item.title
                Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val error = controller.error
                val line = error ?: controller.status ?: if (live) "● En direct" else item.subtitle
                if (line != null) {
                    Text(
                        line,
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            error != null -> MaterialTheme.colorScheme.error
                            line == "● En direct" -> Color(0xFFFF5A5F)
                            else -> AppColors.TextSecondary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (controller.error != null) {
                ActionButton("Réessayer", Icons.Filled.Refresh, { controller.retry() })
                Spacer(Modifier.width(8.dp))
            }
            val many = controller.items.size > 1
            if (many) {
                BarButton(
                    Icons.Filled.SkipPrevious,
                    if (live) "Chaîne précédente (↑)" else "Précédent (P)",
                    { controller.previous() },
                    enabled = controller.hasPrevious,
                )
            }
            if (!live) BarButton(Icons.Filled.Replay10, "Reculer de 10 s (←)", { controller.seekBy(-10_000) }, enabled = controller.seekable)
            IconButton(
                onClick = { controller.togglePause() },
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(52.dp)
                    .background(LocalPalette.current.accent, CircleShape)
                    .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Icon(
                    if (controller.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (controller.playing) "Pause (Espace)" else "Lecture (Espace)",
                    modifier = Modifier.size(32.dp),
                    tint = Color.White,
                )
            }
            if (!live) BarButton(Icons.Filled.Forward10, "Avancer de 10 s (→)", { controller.seekBy(10_000) }, enabled = controller.seekable)
            if (many) {
                BarButton(
                    Icons.Filled.SkipNext,
                    if (live) "Chaîne suivante (↓)" else "Suivant (N)",
                    { controller.next() },
                    enabled = controller.hasNext,
                )
            }
            Spacer(Modifier.width(16.dp))
            BarButton(
                if (controller.muted || controller.volume == 0) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                "Couper le son (M)",
                { controller.toggleMute() },
            )
            Slider(
                value = if (controller.muted) 0f else controller.volume / 100f,
                onValueChange = { controller.changeVolume((it * 100).roundToInt()) },
                valueRange = 0f..1.5f,
                modifier = Modifier.width(120.dp),
                colors = sliderColors(),
            )
            Spacer(Modifier.width(8.dp))
            BarButton(Icons.Filled.Audiotrack, "Langue audio", { onPanel(SidePanel.AUDIO) }, selected = panel == SidePanel.AUDIO)
            BarButton(Icons.Filled.ClosedCaption, "Sous-titres", { onPanel(SidePanel.SUBTITLES) }, selected = panel == SidePanel.SUBTITLES)
            BarButton(Icons.Filled.AspectRatio, "Format de l'image (A)", { onPanel(SidePanel.FORMAT) }, selected = panel == SidePanel.FORMAT)
            if (many) {
                BarButton(
                    Icons.AutoMirrored.Filled.List,
                    if (live) "Liste des chaînes" else "Liste de lecture",
                    { onPanel(SidePanel.LIST) },
                    selected = panel == SidePanel.LIST,
                )
            }
            if (external != null) {
                BarButton(Icons.AutoMirrored.Filled.OpenInNew, "Ouvrir dans $external (E)", onExternal)
            }
            BarButton(
                if (fullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                if (fullscreen) "Quitter le plein écran (F)" else "Plein écran (F)",
                onFullscreen,
            )
        }
    }
}

@Composable
private fun SeekRow(controller: PlayerController) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val length = controller.length
    val position = dragging?.let { (it * length).toLong() } ?: controller.time
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(formatTime(position), style = MaterialTheme.typography.bodySmall, modifier = Modifier.widthIn(min = 56.dp))
        Slider(
            value = dragging ?: (controller.time.toFloat() / length).coerceIn(0f, 1f),
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { controller.seekTo(it) }
                dragging = null
            },
            enabled = controller.seekable,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            colors = sliderColors(),
        )
        Text(formatTime(length), style = MaterialTheme.typography.bodySmall, modifier = Modifier.widthIn(min = 56.dp))
    }
}

@Composable
private fun sliderColors() = SliderDefaults.colors(
    thumbColor = Color.White,
    activeTrackColor = LocalPalette.current.accentLight,
    inactiveTrackColor = Color(0x55FFFFFF),
)

@Composable
private fun BarButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    selected: Boolean = false,
    size: Dp = 26.dp,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .pointerHoverIcon(PointerIcon.Hand)
            .then(if (selected) Modifier.background(LocalPalette.current.accent, CircleShape) else Modifier),
    ) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(size))
    }
}

/** Panneau à droite de l'image : pistes, format, liste des chaînes / épisodes. */
@Composable
private fun SidePanelView(kind: SidePanel, controller: PlayerController, onClose: () -> Unit) {
    Column(Modifier.width(340.dp).fillMaxHeight().background(PanelColor)) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val title = when (kind) {
                SidePanel.AUDIO -> "Langue audio"
                SidePanel.SUBTITLES -> "Sous-titres"
                SidePanel.FORMAT -> "Format de l'image"
                SidePanel.LIST -> if (controller.item.isLive) "Chaînes" else "Liste de lecture"
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            BarButton(Icons.Filled.Close, "Fermer", onClose)
        }
        val version = controller.tracksVersion
        when (kind) {
            SidePanel.AUDIO -> {
                val tracks = remember(version) { controller.audioTracks() }
                val current = remember(version) { controller.audioTrack() }
                TrackList(tracks, current, empty = "Une seule langue disponible.") { controller.selectAudio(it) }
            }
            SidePanel.SUBTITLES -> {
                val tracks = remember(version) { controller.subtitleTracks() }
                val current = remember(version) { controller.subtitleTrack() }
                if (tracks.isEmpty()) {
                    PanelMessage("Pas de sous-titres pour cette vidéo.")
                } else {
                    TrackList(listOf(Track(-1, "Désactivés")) + tracks, current, empty = "") { controller.selectSubtitle(it) }
                }
            }
            SidePanel.FORMAT -> LazyColumn(contentPadding = PaddingValues(8.dp)) {
                itemsIndexed(AspectMode.entries) { _, mode ->
                    OptionRow(mode.label, mode == controller.aspect) { controller.changeAspect(mode) }
                }
            }
            SidePanel.LIST -> {
                val state = rememberLazyListState(initialFirstVisibleItemIndex = (controller.index - 3).coerceAtLeast(0))
                LazyColumn(state = state, contentPadding = PaddingValues(8.dp)) {
                    itemsIndexed(controller.items) { i, entry ->
                        val label = if (entry.isLive) listOfNotNull(entry.subtitle, entry.title).joinToString("  ") else entry.title
                        OptionRow(label, i == controller.index) { controller.play(i) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackList(tracks: List<Track>, current: Int, empty: String, onSelect: (Int) -> Unit) {
    if (tracks.isEmpty()) {
        PanelMessage(empty)
        return
    }
    LazyColumn(contentPadding = PaddingValues(8.dp)) {
        itemsIndexed(tracks) { _, track -> OptionRow(track.name, track.id == current) { onSelect(track.id) } }
    }
}

@Composable
private fun PanelMessage(text: String) {
    Box(Modifier.fillMaxWidth().padding(18.dp)) { Text(text, color = AppColors.TextSecondary) }
}

@Composable
private fun OptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .background(if (selected) palette.accent else Color.Transparent, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
    }
}
