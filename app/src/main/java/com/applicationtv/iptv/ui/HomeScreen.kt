package com.applicationtv.iptv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.applicationtv.iptv.IptvApplication
import com.applicationtv.iptv.data.AccountInfo
import com.applicationtv.iptv.data.ContentType
import com.applicationtv.iptv.data.LoginMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class HomeTile(
    val type: ContentType?,
    val label: String,
    val icon: ImageVector,
    val colors: List<Color>,
)

private val mainTiles = listOf(
    HomeTile(ContentType.LIVE, "TV en direct", Icons.Filled.LiveTv, AppColors.Live),
    HomeTile(ContentType.MOVIE, "Films", Icons.Filled.Movie, AppColors.Movies),
    HomeTile(ContentType.SERIES, "Séries", Icons.Filled.VideoLibrary, AppColors.Series),
)
private val playlistsTile = HomeTile(null, "Mes playlists", Icons.Filled.Subscriptions, AppColors.Playlists)
private val settingsTile = HomeTile(null, "Paramètres", Icons.Filled.Settings, AppColors.Settings)

/** Accueil : TV en direct, Films, Séries, Playlists et Paramètres. */
@Composable
fun HomeScreen(onOpen: (ContentType) -> Unit, onPlaylists: () -> Unit, onSettings: () -> Unit) {
    val app = IptvApplication.instance
    val playlist = app.settings.activePlaylist
    var account by remember { mutableStateOf(app.repository.account) }
    var lastTile by rememberSaveable { mutableStateOf(0) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (account == null) {
            account = try {
                app.repository.refreshAccount()
            } catch (e: Exception) {
                null
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocusSafely() }

    @Composable
    fun Tile(index: Int, tile: HomeTile, modifier: Modifier, horizontal: Boolean) {
        HomeTileCard(
            tile = tile,
            modifier = modifier,
            horizontal = horizontal,
            focusRequester = if (index == lastTile) focus else null,
            onClick = {
                lastTile = index
                when {
                    tile.type != null -> onOpen(tile.type)
                    tile === playlistsTile -> onPlaylists()
                    else -> onSettings()
                }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 40.dp, vertical = 28.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.LiveTv,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Application TV",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (playlist != null) {
                    Text(
                        "Playlist : ${playlist.name}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (app.settings.loginMode == LoginMode.M3U) {
                "Liste M3U" + (app.repository.m3uSummary()?.let { " · $it" } ?: "")
            } else {
                accountSummary(account, app.settings.username)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = AppColors.TextSecondary,
        )
        Spacer(Modifier.height(28.dp))

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val wide = maxWidth >= 600.dp
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                if (wide) {
                    val tileHeight = if (maxWidth >= 840.dp) 200.dp else 160.dp
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        mainTiles.forEachIndexed { index, tile ->
                            Tile(index, tile, Modifier.weight(1f).height(tileHeight), horizontal = false)
                        }
                    }
                } else {
                    mainTiles.forEachIndexed { index, tile ->
                        Tile(index, tile, Modifier.fillMaxWidth().height(96.dp), horizontal = true)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Tile(3, playlistsTile, Modifier.weight(1f).height(if (wide) 92.dp else 80.dp), horizontal = true)
                    Tile(4, settingsTile, Modifier.weight(1f).height(if (wide) 92.dp else 80.dp), horizontal = true)
                }
            }
        }

        Spacer(Modifier.height(28.dp))
        Text(
            "Astuce : utilisez les flèches de la télécommande pour vous déplacer et OK pour valider.",
            style = MaterialTheme.typography.bodyMedium,
            color = AppColors.TextSecondary,
        )
    }
}

@Composable
private fun HomeTileCard(
    tile: HomeTile,
    modifier: Modifier,
    horizontal: Boolean,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
) {
    FocusCard(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        focusRequester = focusRequester,
        focusScale = 1.06f,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(tile.colors)),
            contentAlignment = if (horizontal) Alignment.CenterStart else Alignment.Center,
        ) {
            if (horizontal) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(tile.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.width(16.dp))
                    Text(
                        tile.label,
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(tile.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(56.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        tile.label,
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

internal fun accountSummary(account: AccountInfo?, fallbackUser: String): String {
    val user = account?.username ?: fallbackUser
    if (account == null) return "Connecté : $user"
    val expiry = account.expiresAt?.let {
        "expire le " + SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(Date(it * 1000))
    } ?: "sans date d'expiration"
    return "Connecté : $user · Abonnement $expiry"
}
