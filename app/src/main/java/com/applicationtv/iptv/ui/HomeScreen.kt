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

private val homeTiles = listOf(
    HomeTile(ContentType.LIVE, "TV en direct", Icons.Filled.LiveTv, AppColors.Live),
    HomeTile(ContentType.MOVIE, "Films", Icons.Filled.Movie, AppColors.Movies),
    HomeTile(ContentType.SERIES, "Séries", Icons.Filled.VideoLibrary, AppColors.Series),
    HomeTile(null, "Paramètres", Icons.Filled.Settings, AppColors.Settings),
)

/** Accueil : TV en direct, Films, Séries et Paramètres. */
@Composable
fun HomeScreen(onOpen: (ContentType) -> Unit, onSettings: () -> Unit) {
    val app = IptvApplication.instance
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
            Text(
                "Application TV",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (app.settings.loginMode == LoginMode.M3U) {
                "Connecté avec un lien M3U" + (app.repository.m3uSummary()?.let { " · $it" } ?: "")
            } else {
                accountSummary(account, app.settings.username)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(32.dp))

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = when {
                maxWidth >= 720.dp -> 4
                else -> 2
            }
            val tileHeight = if (columns == 4) 210.dp else 150.dp
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                homeTiles.withIndex().chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        row.forEach { (index, tile) ->
                            HomeTileCard(
                                tile = tile,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(tileHeight),
                                focusRequester = if (index == lastTile) focus else null,
                                onClick = {
                                    lastTile = index
                                    if (tile.type != null) onOpen(tile.type) else onSettings()
                                },
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(28.dp))
        Text(
            "Astuce : utilisez les flèches de la télécommande pour vous déplacer et OK pour valider.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HomeTileCard(
    tile: HomeTile,
    modifier: Modifier,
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
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    tile.icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(56.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    tile.label,
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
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
