package com.applicationtv.iptv.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.applicationtv.iptv.data.ContentType
import com.applicationtv.iptv.data.StreamItem
import com.applicationtv.iptv.desktop.Desktop
import com.applicationtv.iptv.desktop.Keys
import com.applicationtv.iptv.desktop.Navigator
import com.applicationtv.iptv.desktop.Screen
import kotlinx.coroutines.launch

@Composable
fun App() {
    val prefs = Desktop.settings.preferences
    val navigator = remember { Navigator(startScreen()) }
    val holder = rememberSaveableStateHolder()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val toast = remember<(String) -> Unit> {
        { message ->
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(message)
            }
        }
    }

    DisposableEffect(navigator) {
        navigator.onRemoved = { holder.removeState(it) }
        Keys.backHandler = { navigator.back() }
        onDispose { Keys.backHandler = null }
    }

    TvProTheme(prefs.theme, prefs.textSize.scale) {
        CompositionLocalProvider(LocalToast provides toast) {
            Box(Modifier.fillMaxSize().background(LocalPalette.current.background)) {
                val entry = navigator.current
                holder.SaveableStateProvider(entry.id) {
                    ScreenContent(entry.screen, navigator)
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
            }
        }
    }
}

private fun startScreen(): Screen = when {
    Desktop.settings.activePlaylist != null -> Screen.Home
    Desktop.settings.playlists.isNotEmpty() -> Screen.Playlists
    else -> Screen.PlaylistEdit(null)
}

@Composable
private fun ScreenContent(screen: Screen, nav: Navigator) {
    val back: (() -> Unit)? = if (nav.canGoBack) ({ nav.back() }) else null

    fun openItem(item: StreamItem) {
        when (item.type) {
            ContentType.MOVIE -> nav.go(Screen.Movie(item))
            ContentType.SERIES -> nav.go(Screen.Series(item))
            ContentType.LIVE -> Unit
        }
    }

    when (screen) {
        Screen.Playlists -> PlaylistsScreen(
            onOpened = { nav.resetTo(Screen.Home) },
            onAdd = { nav.go(Screen.PlaylistEdit(null)) },
            onEdit = { id -> nav.go(Screen.PlaylistEdit(id)) },
            onActiveDeleted = {
                // Plus de playlist active : on repart de la liste (ou de l'ajout s'il n'y en a plus).
                nav.resetTo(if (Desktop.settings.playlists.isEmpty()) Screen.PlaylistEdit(null) else Screen.Playlists)
            },
            onBack = if (Desktop.settings.activePlaylist != null) back else null,
        )
        is Screen.PlaylistEdit -> PlaylistEditScreen(
            playlistId = screen.id,
            onSaved = { nav.resetTo(Screen.Home) },
            onBack = back,
        )
        Screen.Home -> HomeScreen(
            onOpen = { type -> nav.go(Screen.Categories(type)) },
            onPlaylists = { nav.go(Screen.Playlists) },
            onSettings = { nav.go(Screen.Settings) },
        )
        Screen.Settings -> SettingsScreen(
            onBack = back,
            onPlaylists = { nav.go(Screen.Playlists) },
        )
        is Screen.Categories -> CategoriesScreen(
            type = screen.type,
            onBack = back,
            onOpenFolder = { folder -> nav.go(Screen.Streams(screen.type, folder)) },
        )
        is Screen.Streams -> StreamsScreen(
            type = screen.type,
            folder = screen.folder,
            onBack = back,
            onOpenItem = ::openItem,
            onPlay = { items, index -> nav.go(Screen.Player(items, index)) },
        )
        is Screen.Movie -> MovieScreen(
            item = screen.item,
            onBack = back,
            onPlay = { item, fromBeginning -> nav.go(Screen.Player(listOf(item), 0, fromBeginning)) },
        )
        is Screen.Series -> SeriesScreen(
            item = screen.item,
            onBack = back,
            onPlay = { items, index -> nav.go(Screen.Player(items, index)) },
        )
        is Screen.Player -> PlayerScreen(
            items = screen.items,
            startIndex = screen.index,
            fromBeginning = screen.fromBeginning,
            onExit = { nav.back() },
        )
    }
}
