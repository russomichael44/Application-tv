package com.applicationtv.iptv.desktop.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.applicationtv.iptv.data.AccountInfo
import com.applicationtv.iptv.data.ContentType
import com.applicationtv.iptv.data.LoginMode
import com.applicationtv.iptv.desktop.Desktop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Accueil : TV en direct, Films, Séries, Mes playlists, Actualiser, Paramètres. */
@Composable
fun HomeScreen(onOpen: (ContentType) -> Unit, onPlaylists: () -> Unit, onSettings: () -> Unit) {
    val playlist = Desktop.settings.activePlaylist
    var account by remember { mutableStateOf(Desktop.repository.account) }
    var refreshing by remember { mutableStateOf(false) }
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (account == null) {
            account = try {
                Desktop.repository.refreshAccount()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            try {
                val summary = Desktop.repository.refreshAll()
                account = Desktop.repository.account
                toast("Listes actualisées" + if (summary.isNotEmpty()) " : $summary" else ".")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("Actualisation impossible. " + e.toUserMessage())
            } finally {
                refreshing = false
            }
        }
    }

    val subtitle = if (Desktop.settings.loginMode == LoginMode.M3U) {
        "Liste M3U" + (Desktop.repository.m3uSummary()?.let { " · $it" } ?: "")
    } else {
        accountSummary(account, Desktop.settings.username)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.LiveTv, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("TVPro", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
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
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = AppColors.TextSecondary, maxLines = 1)
            }
        }

        Row(Modifier.fillMaxWidth().weight(2.2f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            HomeTile("TV en direct", Icons.Filled.LiveTv, AppColors.Live, Modifier.weight(1f).fillMaxHeight()) { onOpen(ContentType.LIVE) }
            HomeTile("Films", Icons.Filled.Movie, AppColors.Movies, Modifier.weight(1f).fillMaxHeight()) { onOpen(ContentType.MOVIE) }
            HomeTile("Séries", Icons.Filled.VideoLibrary, AppColors.Series, Modifier.weight(1f).fillMaxHeight()) { onOpen(ContentType.SERIES) }
        }
        Row(Modifier.fillMaxWidth().weight(0.9f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            HomeTile("Mes playlists", Icons.Filled.Subscriptions, AppColors.Playlists, Modifier.weight(1f).fillMaxHeight(), horizontal = true) {
                onPlaylists()
            }
            HomeTile(
                if (refreshing) "Actualisation…" else "Actualiser",
                Icons.Filled.Refresh,
                AppColors.Refresh,
                Modifier.weight(1f).fillMaxHeight(),
                horizontal = true,
                busy = refreshing,
            ) { refresh() }
            HomeTile("Paramètres", Icons.Filled.Settings, AppColors.Settings, Modifier.weight(1f).fillMaxHeight(), horizontal = true) {
                onSettings()
            }
        }
        Text(
            "Astuce : Échap pour revenir en arrière · pendant la lecture : Espace pause, ◀ ▶ avance/recul, ▲ ▼ chaîne suivante, F11 plein écran.",
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.TextSecondary,
        )
    }
}

@Composable
private fun HomeTile(
    label: String,
    icon: ImageVector,
    colors: List<Color>,
    modifier: Modifier,
    horizontal: Boolean = false,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (hovered || focused) 1.03f else 1f, label = "tile")
    val shape = RoundedCornerShape(20.dp)
    val rotation = if (busy) {
        val spin = rememberInfiniteTransition(label = "busy")
        spin.animateFloat(0f, 360f, infiniteRepeatable(tween(1000, easing = LinearEasing)), label = "rotation").value
    } else {
        0f
    }
    BoxWithConstraints(
        modifier = modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(shape)
            .background(Brush.linearGradient(colors))
            .then(if (hovered || focused) Modifier.border(3.dp, Color.White, shape) else Modifier)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) {
        val stacked = !horizontal && maxHeight >= 140.dp
        val iconSize = if (stacked) 64.dp else 36.dp
        if (stacked) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(iconSize).rotate(rotation))
                Spacer(Modifier.height(12.dp))
                Text(label, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 20.dp)) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(iconSize).rotate(rotation))
                Spacer(Modifier.width(14.dp))
                Text(
                    label,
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

internal fun accountSummary(account: AccountInfo?, fallbackUser: String): String {
    val user = account?.username ?: fallbackUser
    if (account == null) return "Connecté : $user"
    val expiry = account.expiresAt?.let {
        "expire le " + SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(Date(it * 1000))
    } ?: "sans date d'expiration"
    return "Connecté : $user · Abonnement $expiry"
}
