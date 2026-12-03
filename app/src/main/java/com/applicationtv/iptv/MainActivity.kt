package com.applicationtv.iptv

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.applicationtv.iptv.data.ContentType
import com.applicationtv.iptv.data.StreamItem
import com.applicationtv.iptv.ui.AppColors
import com.applicationtv.iptv.ui.CategoriesScreen
import com.applicationtv.iptv.ui.HomeScreen
import com.applicationtv.iptv.ui.IptvTheme
import com.applicationtv.iptv.ui.LoginScreen
import com.applicationtv.iptv.ui.MovieDetailScreen
import com.applicationtv.iptv.ui.SeriesDetailScreen
import com.applicationtv.iptv.ui.SettingsScreen
import com.applicationtv.iptv.ui.StreamsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IptvTheme {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(AppColors.Background)
                        .safeDrawingPadding(),
                ) {
                    AppNavigation()
                }
            }
        }
    }
}

private object Routes {
    const val LOGIN = "login"
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val CATEGORIES = "categories/{type}"
    const val STREAMS = "streams/{type}/{folder}?name={name}"
    const val MOVIE = "movie/{id}"
    const val SERIES = "series/{id}"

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
    val start = remember { if (app.settings.isLoggedIn) Routes.HOME else Routes.LOGIN }

    fun openItem(item: StreamItem) {
        when (item.type) {
            ContentType.MOVIE -> nav.navigate(Routes.movie(item.id))
            ContentType.SERIES -> nav.navigate(Routes.series(item.id))
            ContentType.LIVE -> Unit // les chaînes se lancent directement
        }
    }

    NavHost(navController = nav, startDestination = start) {
        composable(Routes.LOGIN) {
            LoginScreen(onLoggedIn = {
                nav.navigate(Routes.HOME) { popUpTo(Routes.LOGIN) { inclusive = true } }
            })
        }
        composable(Routes.HOME) {
            HomeScreen(
                onOpen = { type -> nav.navigate(Routes.categories(type)) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { nav.popBackStack() },
                onLoggedOut = { nav.resetTo(Routes.LOGIN) },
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
