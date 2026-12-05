package com.applicationtv.iptv.ui

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.applicationtv.iptv.IptvApplication
import com.applicationtv.iptv.data.AccountInfo
import com.applicationtv.iptv.data.ContentType
import com.applicationtv.iptv.data.LoginMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class HomeTile(
    val type: ContentType?,
    val label: String,
    val icon: ImageVector,
    val colors: List<Color>,
    /** Nom plus court pour les petites tuiles (téléphone en portrait). */
    val shortLabel: String = label,
)

private val mainTiles = listOf(
    HomeTile(ContentType.LIVE, "TV en direct", Icons.Filled.LiveTv, AppColors.Live),
    HomeTile(ContentType.MOVIE, "Films", Icons.Filled.Movie, AppColors.Movies),
    HomeTile(ContentType.SERIES, "Séries", Icons.Filled.VideoLibrary, AppColors.Series),
)
private val playlistsTile = HomeTile(null, "Mes playlists", Icons.Filled.Subscriptions, AppColors.Playlists, shortLabel = "Playlists")
private val refreshTile = HomeTile(null, "Actualiser", Icons.Filled.Refresh, AppColors.Refresh)
private val settingsTile = HomeTile(null, "Paramètres", Icons.Filled.Settings, AppColors.Settings)

/** Accueil : TV en direct, Films, Séries, Playlists, Actualiser et Paramètres. */
@Composable
fun HomeScreen(onOpen: (ContentType) -> Unit, onPlaylists: () -> Unit, onSettings: () -> Unit) {
    val app = IptvApplication.instance
    val playlist = app.settings.activePlaylist
    var account by remember { mutableStateOf(app.repository.account) }
    var lastTile by rememberSaveable { mutableStateOf(0) }
    val focus = remember { FocusRequester() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }

    /** Télécharge à nouveau les chaînes, films et séries de la playlist active. */
    fun refresh() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            try {
                val summary = app.repository.refreshAll()
                account = app.repository.account
                val message = "Listes actualisées" + if (summary.isNotEmpty()) " : $summary" else "."
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(context, "Actualisation impossible. " + e.toUserMessage(), Toast.LENGTH_LONG).show()
            } finally {
                refreshing = false
            }
        }
    }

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
        val busy = tile === refreshTile && refreshing
        HomeTileCard(
            tile = if (busy) tile.copy(label = "Actualisation…", shortLabel = "En cours…") else tile,
            busy = busy,
            modifier = modifier,
            horizontal = horizontal,
            focusRequester = if (index == lastTile) focus else null,
            onClick = {
                lastTile = index
                when {
                    tile.type != null -> onOpen(tile.type)
                    tile === playlistsTile -> onPlaylists()
                    tile === refreshTile -> refresh()
                    else -> onSettings()
                }
            },
        )
    }

    val isTv = (LocalConfiguration.current.uiMode and Configuration.UI_MODE_TYPE_MASK) ==
        Configuration.UI_MODE_TYPE_TELEVISION
    val subtitle = if (app.settings.loginMode == LoginMode.M3U) {
        "Liste M3U" + (app.repository.m3uSummary()?.let { " · $it" } ?: "")
    } else {
        accountSummary(account, app.settings.username)
    }

    // Les tuiles se partagent toute la hauteur de l'écran (portrait, paysage, TV).
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        val compact = maxHeight < 480.dp // téléphone en paysage
        val tooSmall = maxHeight < 300.dp // très petite fenêtre : on fait défiler
        val gap = if (compact) 12.dp else 20.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (tooSmall) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = if (compact) 24.dp else 40.dp, vertical = if (compact) 12.dp else 28.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            HomeHeader(playlistName = playlist?.name, subtitle = subtitle, compact = compact)
            Spacer(Modifier.height(if (compact) 0.dp else 8.dp))

            if (wide) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (tooSmall) Modifier.height(140.dp) else Modifier.weight(2.2f)),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    mainTiles.forEachIndexed { index, tile ->
                        Tile(index, tile, Modifier.weight(1f).fillMaxHeight(), horizontal = false)
                    }
                }
            } else {
                mainTiles.forEachIndexed { index, tile ->
                    Tile(
                        index,
                        tile,
                        Modifier
                            .fillMaxWidth()
                            .then(if (tooSmall) Modifier.height(88.dp) else Modifier.weight(1f)),
                        horizontal = true,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (tooSmall) Modifier.height(72.dp) else Modifier.weight(if (wide) 1f else 0.8f)),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                Tile(3, playlistsTile, Modifier.weight(1f).fillMaxHeight(), horizontal = true)
                Tile(4, refreshTile, Modifier.weight(1f).fillMaxHeight(), horizontal = true)
                Tile(5, settingsTile, Modifier.weight(1f).fillMaxHeight(), horizontal = true)
            }

            if (isTv && !compact) {
                Text(
                    "Astuce : utilisez les flèches de la télécommande pour vous déplacer et OK pour valider.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun HomeHeader(playlistName: String?, subtitle: String, compact: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Filled.LiveTv,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(if (compact) 32.dp else 40.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "TVPro",
                    style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                if (compact && playlistName != null) {
                    Text(
                        "  ·  $playlistName",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!compact && playlistName != null) {
                Text(
                    "Playlist : $playlistName",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HomeTileCard(
    tile: HomeTile,
    modifier: Modifier,
    horizontal: Boolean,
    busy: Boolean = false,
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
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(tile.colors)),
            contentAlignment = Alignment.Center,
        ) {
            // Icône au-dessus du texte s'il y a la place, sinon à côté.
            // Tuile étroite (téléphone en portrait) : icône au-dessus et nom court.
            val narrow = maxWidth < 170.dp
            val stacked = narrow || (!horizontal && maxHeight >= 120.dp)
            val stackedIcon = when {
                narrow -> if (maxHeight >= 96.dp) 36.dp else 26.dp
                maxHeight >= 170.dp -> 56.dp
                else -> 44.dp
            }
            val rowIcon = if (maxHeight >= 64.dp) 40.dp else 28.dp
            val label = if (narrow) tile.shortLabel else tile.label
            val labelStyle = when {
                narrow -> MaterialTheme.typography.titleSmall
                maxWidth < 260.dp -> MaterialTheme.typography.titleMedium
                else -> MaterialTheme.typography.titleLarge
            }
            val rotation = if (busy) {
                val spin = rememberInfiniteTransition(label = "busy")
                spin.animateFloat(0f, 360f, infiniteRepeatable(tween(1000, easing = LinearEasing)), label = "rotation").value
            } else {
                0f
            }
            if (stacked) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        tile.icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(stackedIcon).rotate(rotation),
                    )
                    Spacer(Modifier.height(if (narrow) 6.dp else 10.dp))
                    Text(
                        label,
                        color = Color.White,
                        style = labelStyle,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (horizontal) Arrangement.Start else Arrangement.Center,
                ) {
                    Icon(
                        tile.icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(rowIcon).rotate(rotation),
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        label,
                        color = Color.White,
                        style = labelStyle,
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
