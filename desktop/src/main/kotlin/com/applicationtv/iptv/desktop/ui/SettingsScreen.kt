package com.applicationtv.iptv.desktop.ui

import androidx.compose.foundation.VerticalScrollbar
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.applicationtv.iptv.data.AspectMode
import com.applicationtv.iptv.data.AudioLanguage
import com.applicationtv.iptv.data.BackgroundTheme
import com.applicationtv.iptv.data.BufferSize
import com.applicationtv.iptv.data.FolderSort
import com.applicationtv.iptv.data.ItemSort
import com.applicationtv.iptv.data.LiveFormat
import com.applicationtv.iptv.data.Preferences
import com.applicationtv.iptv.data.TextSize
import com.applicationtv.iptv.desktop.Desktop
import com.applicationtv.iptv.desktop.player.Vlc

/** Choix en cours d'édition : titre, options et application du choix. */
private class Choice<T>(
    val title: String,
    val options: List<T>,
    val selected: T,
    val label: (T) -> String,
    val apply: (Preferences, T) -> Preferences,
)

@Composable
fun SettingsScreen(onBack: (() -> Unit)?, onPlaylists: () -> Unit) {
    val settings = Desktop.settings
    val prefs = settings.preferences
    val toast = LocalToast.current
    var choice by remember { mutableStateOf<Choice<*>?>(null) }
    fun update(change: (Preferences) -> Preferences) {
        settings.preferences = change(settings.preferences)
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title = "Paramètres", subtitle = settings.activePlaylist?.name, onBack = onBack)
        val listState = rememberLazyListState()
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 40.dp, end = 40.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { SectionTitle("Playlists") }
                item {
                    SettingRow(Icons.AutoMirrored.Filled.List, "Mes playlists", settings.activePlaylist?.let { "Active : ${it.name}" } ?: "Aucune", onPlaylists)
                }
                item {
                    SettingRow(Icons.Filled.Sync, "Recharger les listes", "Récupère à nouveau les chaînes, films et séries") {
                        Desktop.repository.clearCache()
                        toast("Les listes seront rechargées.")
                    }
                }
                item {
                    SettingRow(Icons.Filled.DeleteSweep, "Effacer l'historique de lecture", "Oublie les positions de reprise de cette playlist") {
                        Desktop.progress.clearAll()
                        toast("Historique effacé.")
                    }
                }

                item { SectionTitle("Affichage") }
                item {
                    SettingRow(Icons.Filled.Palette, "Thème", prefs.theme.label) {
                        choice = Choice("Thème", BackgroundTheme.entries, prefs.theme, { it.label }) { p, v -> p.copy(theme = v) }
                    }
                }
                item {
                    SettingRow(Icons.Filled.TextFields, "Taille du texte", prefs.textSize.label) {
                        choice = Choice("Taille du texte", TextSize.entries, prefs.textSize, { it.label }) { p, v -> p.copy(textSize = v) }
                    }
                }
                item {
                    SettingRow(Icons.Filled.FolderOpen, "Tri des dossiers", prefs.folderSort.label) {
                        choice = Choice("Tri des dossiers", FolderSort.entries, prefs.folderSort, { it.label }) { p, v -> p.copy(folderSort = v) }
                    }
                }
                item {
                    SettingRow(Icons.AutoMirrored.Filled.Sort, "Tri des chaînes, films et séries", prefs.itemSort.label) {
                        choice = Choice("Tri des listes", ItemSort.entries, prefs.itemSort, { it.label }) { p, v -> p.copy(itemSort = v) }
                    }
                }
                item {
                    SwitchRow(Icons.Filled.VisibilityOff, "Masquer les contenus adultes", "Dossiers « adulte », « XXX »…", prefs.hideAdult) { on ->
                        update { it.copy(hideAdult = on) }
                    }
                }

                item { SectionTitle("Lecture") }
                item {
                    SettingRow(Icons.Filled.AspectRatio, "Format de l'image", prefs.aspect.label) {
                        choice = Choice("Format de l'image", AspectMode.entries, prefs.aspect, { it.label }) { p, v -> p.copy(aspect = v) }
                    }
                }
                item {
                    SettingRow(Icons.Filled.Tv, "Format des chaînes en direct", prefs.liveFormat.label) {
                        choice = Choice("Format du direct", LiveFormat.entries, prefs.liveFormat, { it.label }) { p, v -> p.copy(liveFormat = v) }
                    }
                }
                item {
                    SettingRow(Icons.Filled.Speed, "Mémoire tampon", prefs.buffer.label) {
                        choice = Choice("Mémoire tampon", BufferSize.entries, prefs.buffer, { it.label }) { p, v -> p.copy(buffer = v) }
                    }
                }
                item {
                    SettingRow(Icons.Filled.Language, "Langue audio préférée", prefs.audioLanguage.label) {
                        choice = Choice("Langue audio", AudioLanguage.entries, prefs.audioLanguage, { it.label }) { p, v -> p.copy(audioLanguage = v) }
                    }
                }
                item {
                    SwitchRow(Icons.Filled.ClosedCaption, "Sous-titres activés", "Affiche les sous-titres quand il y en a", prefs.subtitles) { on ->
                        update { it.copy(subtitles = on) }
                    }
                }
                item {
                    SwitchRow(Icons.Filled.History, "Reprendre là où je me suis arrêté", "Films et épisodes", prefs.resume) { on ->
                        update { it.copy(resume = on) }
                    }
                }
                item {
                    SwitchRow(Icons.Filled.SkipNext, "Épisode suivant automatique", "Enchaîne les épisodes d'une série", prefs.autoNext) { on ->
                        update { it.copy(autoNext = on) }
                    }
                }

                item { SectionTitle("À propos") }
                item {
                    val vlc = Vlc.version?.let { "VLC $it" } ?: Vlc.error?.let { "VLC introuvable : $it" } ?: "VLC intégré"
                    SettingRow(Icons.Filled.Info, "TVPro pour Windows ${Desktop.version}", vlc, onClick = null)
                }
            }
            VerticalScrollbar(
                adapter = rememberScrollbarAdapter(listState),
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
            )
        }
    }

    choice?.let { current ->
        ChoiceDialog(current, onDismiss = { choice = null }) { change ->
            update(change)
            choice = null
        }
    }
}

@Composable
private fun <T> ChoiceDialog(choice: Choice<T>, onDismiss: () -> Unit, onApply: ((Preferences) -> Preferences) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(choice.title) },
        text = {
            Column(Modifier.widthIn(min = 360.dp)) {
                choice.options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onApply { p -> choice.apply(p, option) } }
                            .pointerHoverIcon(PointerIcon.Hand)
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == choice.selected, onClick = { onApply { p -> choice.apply(p, option) } })
                        Spacer(Modifier.width(8.dp))
                        Text(choice.label(option))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        modifier = Modifier.padding(top = 18.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = LocalPalette.current.accentLight,
    )
}

@Composable
private fun SettingRow(icon: ImageVector, title: String, value: String, onClick: (() -> Unit)?) {
    val content: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(value, style = MaterialTheme.typography.bodyMedium, color = AppColors.TextSecondary)
            }
        }
    }
    if (onClick != null) {
        HoverCard(onClick = onClick, modifier = Modifier.fillMaxWidth(), hoverColor = LocalPalette.current.cardHigh) { content() }
    } else {
        Box(Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, value: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    HoverCard(onClick = { onChange(!checked) }, modifier = Modifier.fillMaxWidth(), hoverColor = LocalPalette.current.cardHigh) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(value, style = MaterialTheme.typography.bodyMedium, color = AppColors.TextSecondary)
            }
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}
