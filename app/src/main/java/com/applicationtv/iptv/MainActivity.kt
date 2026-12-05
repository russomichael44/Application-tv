package com.applicationtv.iptv

import android.app.UiModeManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.applicationtv.iptv.data.ContentType
import com.applicationtv.iptv.data.StreamItem
import com.applicationtv.iptv.ui.CategoriesScreen
import com.applicationtv.iptv.ui.HomeScreen
import com.applicationtv.iptv.ui.IptvTheme
import com.applicationtv.iptv.ui.LocalPalette
import com.applicationtv.iptv.ui.MovieDetailScreen
import com.applicationtv.iptv.ui.PlaylistEditScreen
import com.applicationtv.iptv.ui.PlaylistsScreen
import com.applicationtv.iptv.ui.SeriesDetailScreen
import com.applicationtv.iptv.ui.SettingsScreen
import com.applicationtv.iptv.ui.StreamsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        useWholeScreen(window)
        // Sur un téléviseur, on regarde l'écran de loin : textes un peu plus grands.
        val isTv = (getSystemService(UI_MODE_SERVICE) as UiModeManager).currentModeType ==
            Configuration.UI_MODE_TYPE_TELEVISION
        val settings = IptvApplication.instance.settings
        setContent {
            // Téléphone ou tablette en paysage : plein écran (barres système masquées,
            // un glissement depuis le bord les fait réapparaître un instant).
            val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            LaunchedEffect(landscape) { setFullScreen(landscape && !isTv) }

            // Le thème et la taille du texte s'appliquent dès qu'on les change dans les Paramètres.
            val prefs = settings.preferences
            IptvTheme(
                theme = prefs.theme,
                textScale = prefs.textSize.scale * if (isTv) TV_TEXT_SCALE else 1f,
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(LocalPalette.current.background)
                        .safeDrawingPadding(),
                ) {
                    AppNavigation()
                }
            }
        }
    }

    private fun setFullScreen(fullScreen: Boolean) {
        WindowInsetsControllerCompat(window, window.decorView).run {
            if (fullScreen) {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            } else {
                show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}

/**
 * Utilise tout l'écran, y compris la zone de l'encoche (caméra) en paysage.
 * Les textes et boutons restent hors de l'encoche grâce aux marges de sécurité.
 */
internal fun useWholeScreen(window: Window) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }
}

private const val TV_TEXT_SCALE = 1.1f

private object Routes {
    const val PLAYLISTS = "playlists"
    const val PLAYLIST_EDIT = "playlist/edit?id={id}"
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val CATEGORIES = "categories/{type}"
    const val STREAMS = "streams/{type}/{folder}?name={name}"
    const val MOVIE = "movie/{id}"
    const val SERIES = "series/{id}"

    fun playlistEdit(id: String?) = if (id == null) "playlist/edit" else "playlist/edit?id=${Uri.encode(id)}"
    fun categories(type: ContentType) = "categories/${type.name}"
    fun streams(type: ContentType, folder: String, name: String) =
        "streams/${type.name}/${Uri.encode(folder)}?name=${Uri.encode(name)}"
    fun movie(id: String) = "movie/${Uri.encode(id)}"
    fun series(id: String) = "series/${Uri.encode(id)}"
}

@Composable
private fun AppNavigation() {
    val app = IptvApplication.instance
    val nav = rememberNavController()
    val start = remember {
        when {
            app.settings.activePlaylist != null -> Routes.HOME
            app.settings.playlists.isNotEmpty() -> Routes.PLAYLISTS
            else -> Routes.PLAYLIST_EDIT
        }
    }

    /** Retour à l'écran précédent, s'il y en a un. */
    fun backOrNull(): (() -> Unit)? = if (nav.previousBackStackEntry != null) {
        { nav.popBackStack() }
    } else {
        null
    }

    /** Après la suppression de la playlist active : choisir une autre playlist (ou en ajouter une). */
    fun afterActiveDeleted() {
        nav.resetTo(if (app.settings.playlists.isEmpty()) Routes.playlistEdit(null) else Routes.PLAYLISTS)
    }

    fun openItem(item: StreamItem) {
        when (item.type) {
            ContentType.MOVIE -> nav.navigate(Routes.movie(item.id))
            ContentType.SERIES -> nav.navigate(Routes.series(item.id))
            ContentType.LIVE -> Unit // les chaînes se lancent directement
        }
    }

    NavHost(navController = nav, startDestination = start) {
        composable(Routes.PLAYLISTS) {
            PlaylistsScreen(
                onOpened = { nav.resetTo(Routes.HOME) },
                onAdd = { nav.navigate(Routes.playlistEdit(null)) },
                onEdit = { id -> nav.navigate(Routes.playlistEdit(id)) },
                onActiveDeleted = ::afterActiveDeleted,
                onBack = backOrNull(),
            )
        }
        composable(
            Routes.PLAYLIST_EDIT,
            arguments = listOf(
                navArgument("id") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            PlaylistEditScreen(
                playlistId = entry.arguments?.getString("id"),
                onSaved = { nav.resetTo(Routes.HOME) },
                onBack = backOrNull(),
            )
        }
        composable(Routes.HOME) {
            HomeScreen(
                onOpen = { type -> nav.navigate(Routes.categories(type)) },
                onPlaylists = { nav.navigate(Routes.PLAYLISTS) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { nav.popBackStack() },
                onPlaylists = { nav.navigate(Routes.PLAYLISTS) },
                onEditPlaylist = { id -> nav.navigate(Routes.playlistEdit(id)) },
            )
        }
        composable(Routes.CATEGORIES) { entry ->
            val type = entry.contentType()
            CategoriesScreen(
                type = type,
                onOpenFolder = { id, name -> nav.navigate(Routes.streams(type, id, name)) },
                onOpenItem = ::openItem,
                onBack = { nav.popBackStack() },
            )
        }
        composable(
            Routes.STREAMS,
            arguments = listOf(
                navArgument("name") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { entry ->
            StreamsScreen(
                type = entry.contentType(),
                folderId = entry.arguments?.getString("folder").orEmpty(),
                folderName = entry.arguments?.getString("name").orEmpty(),
                onOpenItem = ::openItem,
                onBack = { nav.popBackStack() },
            )
        }
        composable(Routes.MOVIE) { entry ->
            MovieDetailScreen(
                movieId = entry.arguments?.getString("id").orEmpty(),
                onBack = { nav.popBackStack() },
            )
        }
        composable(Routes.SERIES) { entry ->
            SeriesDetailScreen(
                seriesId = entry.arguments?.getString("id").orEmpty(),
                onBack = { nav.popBackStack() },
            )
        }
    }
}

private fun androidx.navigation.NavBackStackEntry.contentType(): ContentType {
    val name = arguments?.getString("type")
    return ContentType.entries.firstOrNull { it.name == name } ?: ContentType.LIVE
}

/** Vide l'historique de navigation et ouvre [route]. */
private fun NavHostController.resetTo(route: String) {
    navigate(route) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}
