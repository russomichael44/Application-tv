package com.applicationtv.iptv.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.applicationtv.iptv.BuildConfig
import com.applicationtv.iptv.IptvApplication
import com.applicationtv.iptv.data.AspectMode
import com.applicationtv.iptv.data.AudioLanguage
import com.applicationtv.iptv.data.BackgroundTheme
import com.applicationtv.iptv.data.BufferSize
import com.applicationtv.iptv.data.FolderSort
import com.applicationtv.iptv.data.ItemSort
import com.applicationtv.iptv.data.LiveFormat
import com.applicationtv.iptv.data.LoginMode
import com.applicationtv.iptv.data.PlayerChoice
import com.applicationtv.iptv.data.Preferences
import com.applicationtv.iptv.data.TextSize
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private class ChoiceDialog(
    val title: String,
    val options: List<String>,
    val selected: Int,
    val onSelect: (Int) -> Unit,
)

/** Paramètres : apparence, playlist, réglages de lecture et affichage des listes. */
@Composable
fun SettingsScreen(onBack: () -> Unit, onPlaylists: () -> Unit, onEditPlaylist: (String) -> Unit) {
    val app = IptvApplication.instance
    val context = LocalContext.current
    val prefs = app.settings.preferences
    val playlist = app.settings.activePlaylist
    val isM3u = playlist?.mode == LoginMode.M3U
    var account by remember { mutableStateOf(app.repository.account) }
    var choice by remember { mutableStateOf<ChoiceDialog?>(null) }
    var chooseTheme by remember { mutableStateOf(false) }
    val firstFocus = remember { FocusRequester() }

    fun update(new: Preferences) {
        app.settings.preferences = new
    }

    fun <E : Enum<E>> choose(title: String, values: Array<E>, current: E, label: (E) -> String, apply: (E) -> Preferences) {
        choice = ChoiceDialog(title, values.map(label), current.ordinal) { index -> update(apply(values[index])) }
    }

    LaunchedEffect(Unit) {
        firstFocus.requestFocusSafely()
        account = try {
            app.repository.refreshAccount()
        } catch (e: Exception) {
            account
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title = "Paramètres", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 32.dp, end = 32.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // ------------------------------------------------------- Apparence
            item { SectionTitle("Apparence") }
            item {
                SettingRow(
                    icon = Icons.Filled.Palette,
                    title = "Thème du fond d'écran",
                    value = prefs.theme.label,
                    focusRequester = firstFocus,
                ) { chooseTheme = true }
            }
            item {
                SettingRow(Icons.Filled.FormatSize, "Taille du texte", prefs.textSize.label) {
                    choose("Taille du texte", TextSize.entries.toTypedArray(), prefs.textSize, { it.label }) { prefs.copy(textSize = it) }
                }
            }

            // ------------------------------------------------------- Playlist
            item { SectionTitle("Playlist") }
            item {
                SettingRow(
                    Icons.Filled.Subscriptions,
                    "Playlist active",
                    (playlist?.name ?: "Aucune") + " · ${app.settings.playlists.size} enregistrée(s) – changer ou ajouter",
                ) { onPlaylists() }
            }
            if (playlist != null) {
                item {
                    SettingRow(Icons.Filled.Edit, "Modifier cette playlist", playlist.description) {
                        onEditPlaylist(playlist.id)
                    }
                }
                item { InfoRow(Icons.Filled.Link, "Type de connexion", playlist.mode.label) }
            }
            if (isM3u) {
                item { InfoRow(Icons.Filled.Link, "Lien", maskSecrets(playlist?.m3uUrl.orEmpty())) }
                item {
                    InfoRow(
                        Icons.Filled.Info,
                        "Contenu de la liste",
                        app.repository.m3uSummary() ?: "chargé à l'ouverture d'une rubrique",
                    )
                }
            } else if (playlist != null) {
                item { InfoRow(Icons.Filled.Dns, "Serveur", playlist.server) }
                item { InfoRow(Icons.Filled.Person, "Identifiant", account?.username ?: playlist.username) }
                item {
                    InfoRow(
                        Icons.Filled.CheckCircle,
                        "Statut",
                        when (account?.status?.lowercase()) {
                            null -> "—"
                            "active" -> "Actif" + if (account?.isTrial == true) " (essai)" else ""
                            else -> account?.status ?: "—"
                        },
                    )
                }
                item {
                    InfoRow(
                        Icons.Filled.DateRange,
                        "Expiration",
                        account?.expiresAt?.let { SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(Date(it * 1000)) }
                            ?: if (account != null) "Illimité" else "—",
                    )
                }
                item {
                    InfoRow(
                        Icons.Filled.People,
                        "Connexions simultanées",
                        account?.let { "${it.activeConnections ?: "0"} utilisée(s) sur ${it.maxConnections ?: "?"}" } ?: "—",
                    )
                }
            }
            item {
                SettingRow(Icons.Filled.Sync, "Recharger les listes", "Récupère à nouveau les chaînes, films et séries") {
                    app.repository.clearCache()
                    Toast.makeText(context, "Les listes seront rechargées.", Toast.LENGTH_SHORT).show()
                }
            }
            item {
                SettingRow(Icons.Filled.DeleteSweep, "Effacer l'historique de lecture", "Oublie les positions de reprise de cette playlist") {
                    app.progress.clearAll()
                    Toast.makeText(context, "Historique effacé.", Toast.LENGTH_SHORT).show()
                }
            }

            // ------------------------------------------------------- Lecture
            item { SectionTitle("Lecture") }
            item {
                SettingRow(Icons.Filled.OndemandVideo, "Lecteur vidéo", prefs.player.label) {
                    choose("Lecteur vidéo", PlayerChoice.entries.toTypedArray(), prefs.player, { it.label }) { prefs.copy(player = it) }
                }
            }
            item {
                SettingRow(Icons.Filled.AspectRatio, "Format de l'image (taille de l'écran)", prefs.aspect.label) {
                    choose("Format de l'image", AspectMode.entries.toTypedArray(), prefs.aspect, { it.label }) { prefs.copy(aspect = it) }
                }
            }
            if (!isM3u) {
                // Avec une liste M3U, l'adresse de chaque chaîne est imposée par la liste.
                item {
                    SettingRow(Icons.Filled.LiveTv, "Format des chaînes en direct", prefs.liveFormat.label) {
                        choose("Format des chaînes en direct", LiveFormat.entries.toTypedArray(), prefs.liveFormat, { it.label }) { prefs.copy(liveFormat = it) }
                    }
                }
            }
            item {
                SettingRow(Icons.Filled.Speed, "Mémoire tampon", prefs.buffer.label) {
                    choose("Mémoire tampon", BufferSize.entries.toTypedArray(), prefs.buffer, { it.label }) { prefs.copy(buffer = it) }
                }
            }
            item {
                SettingRow(Icons.Filled.Language, "Langue audio préférée", prefs.audioLanguage.label) {
                    choose("Langue audio préférée", AudioLanguage.entries.toTypedArray(), prefs.audioLanguage, { it.label }) { prefs.copy(audioLanguage = it) }
                }
            }
            item {
                SwitchRow(Icons.Filled.Subtitles, "Sous-titres automatiques", "Active les sous-titres quand ils sont disponibles", prefs.subtitles) {
                    update(prefs.copy(subtitles = it))
                }
            }
            item {
                SwitchRow(Icons.Filled.History, "Reprendre la lecture", "Films et épisodes reprennent là où vous vous êtes arrêté", prefs.resume) {
                    update(prefs.copy(resume = it))
                }
            }
            item {
                SwitchRow(Icons.Filled.SkipNext, "Épisode suivant automatique", "Enchaîne les épisodes d'une série", prefs.autoNext) {
                    update(prefs.copy(autoNext = it))
                }
            }

            // ------------------------------------------------------- Affichage
            item { SectionTitle("Affichage des listes") }
            item {
                SettingRow(Icons.Filled.Folder, "Tri des dossiers", prefs.folderSort.label) {
                    choose("Tri des dossiers", FolderSort.entries.toTypedArray(), prefs.folderSort, { it.label }) { prefs.copy(folderSort = it) }
                }
            }
            item {
                SettingRow(Icons.Filled.SortByAlpha, "Tri des chaînes, films et séries", prefs.itemSort.label) {
                    choose("Tri du contenu", ItemSort.entries.toTypedArray(), prefs.itemSort, { it.label }) { prefs.copy(itemSort = it) }
                }
            }
            item {
                SwitchRow(Icons.Filled.Block, "Masquer les dossiers adultes", "Cache les dossiers « Adult », « XXX », « +18 »…", prefs.hideAdult) {
                    update(prefs.copy(hideAdult = it))
                }
            }

            item { SectionTitle("À propos") }
            item { InfoRow(Icons.Filled.Info, "Version", BuildConfig.VERSION_NAME) }
        }
    }

    choice?.let { dialog ->
        AlertDialog(
            onDismissRequest = { choice = null },
            title = { Text(dialog.title) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { focus.requestFocusSafely() }
                    dialog.options.forEachIndexed { index, option ->
                        val selected = index == dialog.selected
                        FocusCard(
                            onClick = {
                                dialog.onSelect(index)
                                choice = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            focusRequester = if (selected) focus else null,
                            focusScale = 1.02f,
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (selected) Icons.Filled.RadioButtonChecked else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else AppColors.TextSecondary,
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(option, color = Color.White)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { choice = null }) { Text("Annuler") }
            },
        )
    }

    if (chooseTheme) {
        ThemeDialog(
            current = prefs.theme,
            onSelect = { update(prefs.copy(theme = it)) },
            onDismiss = { chooseTheme = false },
        )
    }
}

/** Choix du thème : aperçu des couleurs de chaque fond d'écran. */
@Composable
private fun ThemeDialog(current: BackgroundTheme, onSelect: (BackgroundTheme) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thème du fond d'écran") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocusSafely() }
                BackgroundTheme.entries.forEach { theme ->
                    val palette = theme.palette()
                    val selected = theme == current
                    FocusCard(
                        onClick = {
                            onSelect(theme)
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        focusedColor = palette.accent,
                        focusRequester = if (selected) focus else null,
                        focusScale = 1.02f,
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Aperçu : fond, carte et couleur de sélection du thème
                            Box(
                                modifier = Modifier
                                    .size(width = 72.dp, height = 44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.background)
                                    .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(
                                        Modifier
                                            .size(width = 22.dp, height = 16.dp)
                                            .background(palette.card, RoundedCornerShape(3.dp)),
                                    )
                                    Box(
                                        Modifier
                                            .size(width = 22.dp, height = 16.dp)
                                            .background(palette.accent, RoundedCornerShape(3.dp)),
                                    )
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                            Text(
                                theme.label,
                                modifier = Modifier.weight(1f),
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            )
                            if (selected) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = "Thème actuel", tint = Color.White)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fermer") }
        },
    )
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    value: String?,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    FocusCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp),
        focusRequester = focusRequester,
        focusScale = 1.02f,
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                if (value != null) {
                    Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    FocusCard(
        onClick = { onChange(!checked) },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp),
        focusScale = 1.02f,
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            // Le clic est géré par toute la ligne (pratique à la télécommande).
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, title: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Masque le mot de passe contenu dans un lien (ex. « password=•••• »). */
private fun maskSecrets(link: String): String =
    Regex("(?i)(password|pass|pwd)=([^&]+)").replace(link) { "${it.groupValues[1]}=••••" }
