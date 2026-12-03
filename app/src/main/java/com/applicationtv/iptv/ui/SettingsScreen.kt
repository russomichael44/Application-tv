package com.applicationtv.iptv.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.applicationtv.iptv.BuildConfig
import com.applicationtv.iptv.IptvApplication
import com.applicationtv.iptv.data.AppSettings
import com.applicationtv.iptv.data.AspectMode
import com.applicationtv.iptv.data.AudioLanguage
import com.applicationtv.iptv.data.BufferSize
import com.applicationtv.iptv.data.FolderSort
import com.applicationtv.iptv.data.ItemSort
import com.applicationtv.iptv.data.LiveFormat
import com.applicationtv.iptv.data.LoginMode
import com.applicationtv.iptv.data.PlayerChoice
import com.applicationtv.iptv.data.Preferences
import com.applicationtv.iptv.data.StreamUrls
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private class ChoiceDialog(
    val title: String,
    val options: List<String>,
    val selected: Int,
    val onSelect: (Int) -> Unit,
)

/** Paramètres : réglages de lecture, affichage et compte. */
@Composable
fun SettingsScreen(onBack: () -> Unit, onLoggedOut: () -> Unit) {
    val app = IptvApplication.instance
    val context = LocalContext.current
    var prefs by remember { mutableStateOf(app.settings.preferences) }
    var account by remember { mutableStateOf(app.repository.account) }
    var choice by remember { mutableStateOf<ChoiceDialog?>(null) }
    var editServer by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    var server by remember { mutableStateOf(app.settings.serverUrl) }
    var savedServer by remember { mutableStateOf(app.settings.serverUrl) }
    val isM3u = app.settings.loginMode == LoginMode.M3U
    var editM3u by remember { mutableStateOf(false) }
    var m3uDraft by remember { mutableStateOf(app.settings.m3uUrl) }
    var savedM3u by remember { mutableStateOf(app.settings.m3uUrl) }
    val firstFocus = remember { FocusRequester() }

    fun update(new: Preferences) {
        app.settings.preferences = new
        prefs = new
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
            // ------------------------------------------------------- Lecture
            item { SectionTitle("Lecture") }
            item {
                SettingRow(
                    icon = Icons.Filled.OndemandVideo,
                    title = "Lecteur vidéo",
                    value = prefs.player.label,
                    focusRequester = firstFocus,
                ) {
                    choose("Lecteur vidéo", PlayerChoice.entries.toTypedArray(), prefs.player, { it.label }) { prefs.copy(player = it) }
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
                SettingRow(Icons.Filled.AspectRatio, "Format de l'image", prefs.aspect.label) {
                    choose("Format de l'image", AspectMode.entries.toTypedArray(), prefs.aspect, { it.label }) { prefs.copy(aspect = it) }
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

            // ------------------------------------------------------- Compte
            item { SectionTitle("Compte") }
            item { InfoRow(Icons.Filled.Link, "Type de connexion", app.settings.loginMode.label) }
            if (isM3u) {
                item {
                    SettingRow(Icons.Filled.Link, "Lien de la liste M3U", maskSecrets(savedM3u)) {
                        m3uDraft = savedM3u
                        editM3u = true
                    }
                }
                item {
                    InfoRow(
                        Icons.Filled.Info,
                        "Contenu de la liste",
                        app.repository.m3uSummary() ?: "chargé à l'ouverture d'une rubrique",
                    )
                }
            } else {
                item { InfoRow(Icons.Filled.Person, "Identifiant", account?.username ?: app.settings.username) }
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
                item {
                    SettingRow(Icons.Filled.Dns, "Adresse du serveur", savedServer) {
                        server = savedServer
                        editServer = true
                    }
                }
            }
            item {
                SettingRow(Icons.Filled.Sync, "Recharger les listes", "Récupère à nouveau les chaînes, films et séries") {
                    app.repository.clearCache()
                    Toast.makeText(context, "Les listes seront rechargées.", Toast.LENGTH_SHORT).show()
                }
            }
            item {
                SettingRow(Icons.Filled.DeleteSweep, "Effacer l'historique de lecture", "Oublie les positions de reprise") {
                    app.progress.clearAll()
                    Toast.makeText(context, "Historique effacé.", Toast.LENGTH_SHORT).show()
                }
            }
            item {
                SettingRow(Icons.AutoMirrored.Filled.Logout, "Se déconnecter", "Revenir à l'écran de connexion") {
                    confirmLogout = true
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
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(option)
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

    if (editServer) {
        AlertDialog(
            onDismissRequest = { editServer = false },
            title = { Text("Adresse du serveur") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Ne la modifiez que si votre fournisseur vous a communiqué une nouvelle adresse.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedTextField(
                        value = server,
                        onValueChange = { server = it },
                        singleLine = true,
                        modifier = Modifier.widthIn(min = 280.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                    TextButton(onClick = { server = AppSettings.DEFAULT_SERVER }) {
                        Text("Rétablir l'adresse par défaut")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (server.isNotBlank()) {
                        app.settings.serverUrl = StreamUrls.base(server) + "/"
                        savedServer = app.settings.serverUrl
                        app.repository.clearCache()
                    }
                    editServer = false
                }) { Text("Enregistrer") }
            },
            dismissButton = {
                TextButton(onClick = { editServer = false }) { Text("Annuler") }
            },
        )
    }

    if (editM3u) {
        AlertDialog(
            onDismissRequest = { editM3u = false },
            title = { Text("Lien de la liste M3U") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "La liste sera téléchargée à nouveau avec ce lien.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedTextField(
                        value = m3uDraft,
                        onValueChange = { m3uDraft = it },
                        maxLines = 4,
                        modifier = Modifier.widthIn(min = 280.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (m3uDraft.isNotBlank()) {
                        app.settings.m3uUrl = m3uDraft
                        savedM3u = app.settings.m3uUrl
                        app.repository.clearCache()
                    }
                    editM3u = false
                }) { Text("Enregistrer") }
            },
            dismissButton = {
                TextButton(onClick = { editM3u = false }) { Text("Annuler") }
            },
        )
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Se déconnecter ?") },
            text = {
                Text(
                    if (isM3u) {
                        "Vous devrez saisir à nouveau le lien M3U. Vos favoris et réglages sont conservés."
                    } else {
                        "Vous devrez saisir à nouveau votre mot de passe. Vos favoris et réglages sont conservés."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    app.settings.logout()
                    app.repository.clearCache()
                    onLoggedOut()
                }) { Text("Se déconnecter") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text("Annuler") }
            },
        )
    }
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
