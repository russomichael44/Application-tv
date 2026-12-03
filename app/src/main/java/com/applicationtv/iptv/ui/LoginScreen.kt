package com.applicationtv.iptv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.applicationtv.iptv.IptvApplication
import com.applicationtv.iptv.data.AppSettings
import com.applicationtv.iptv.data.LoginMode
import com.applicationtv.iptv.data.StreamUrls
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Connexion, au choix :
 *  - Xtream Codes : adresse du serveur (pré-remplie), identifiant et mot de passe ;
 *  - Lien M3U : l'adresse de la liste de lecture.
 */
@Composable
fun LoginScreen(onLoggedIn: () -> Unit) {
    val app = IptvApplication.instance
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    var mode by rememberSaveable { mutableStateOf(app.settings.loginMode) }
    var server by rememberSaveable { mutableStateOf(app.settings.serverUrl) }
    var username by rememberSaveable { mutableStateOf(app.settings.username) }
    var password by rememberSaveable { mutableStateOf("") }
    var m3uUrl by rememberSaveable { mutableStateOf(app.settings.m3uUrl) }
    var showPassword by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (loading) return
        error = null
        when (mode) {
            LoginMode.XTREAM -> {
                val user = username.trim()
                if (server.isBlank() || user.isEmpty() || password.isEmpty()) {
                    error = "Saisissez l'URL du serveur, votre identifiant et votre mot de passe."
                    return
                }
                focusManager.clearFocus()
                loading = true
                scope.launch {
                    try {
                        val serverUrl = StreamUrls.base(server) + "/"
                        app.repository.loginXtream(serverUrl, user, password)
                        app.settings.saveXtream(serverUrl, user, password)
                        onLoggedIn()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = e.toUserMessage()
                    } finally {
                        loading = false
                    }
                }
            }
            LoginMode.M3U -> {
                val url = m3uUrl.trim()
                if (url.isEmpty()) {
                    error = "Saisissez le lien de votre liste M3U."
                    return
                }
                focusManager.clearFocus()
                loading = true
                scope.launch {
                    try {
                        app.repository.loginM3u(url)
                        app.settings.saveM3u(url)
                        onLoggedIn()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = e.toUserMessage()
                    } finally {
                        loading = false
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF16213E), AppColors.Background))),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(
                Icons.Filled.LiveTv,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp),
            )
            Text(
                "Application TV",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "Choisissez votre type de connexion.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            // Choix du mode
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ModeTab(
                    label = "Xtream Codes",
                    icon = Icons.Filled.Dns,
                    selected = mode == LoginMode.XTREAM,
                    modifier = Modifier.weight(1f),
                ) {
                    mode = LoginMode.XTREAM
                    error = null
                }
                ModeTab(
                    label = "Lien M3U",
                    icon = Icons.Filled.Link,
                    selected = mode == LoginMode.M3U,
                    modifier = Modifier.weight(1f),
                ) {
                    mode = LoginMode.M3U
                    error = null
                }
            }

            when (mode) {
                LoginMode.XTREAM -> {
                    OutlinedTextField(
                        value = server,
                        onValueChange = { server = it },
                        label = { Text("URL du serveur") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Nom d'utilisateur") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Mot de passe") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showPassword) "Masquer" else "Afficher",
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                    )
                    if (StreamUrls.base(server) != StreamUrls.base(AppSettings.DEFAULT_SERVER)) {
                        TextButton(onClick = { server = AppSettings.DEFAULT_SERVER }) {
                            Text("Remettre l'URL par défaut")
                        }
                    }
                }
                LoginMode.M3U -> {
                    OutlinedTextField(
                        value = m3uUrl,
                        onValueChange = { m3uUrl = it },
                        label = { Text("Lien M3U") },
                        placeholder = { Text("http://…/get.php?username=…&password=…&type=m3u_plus") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                    )
                    Text(
                        "Les chaînes, films et séries de la liste sont rangés automatiquement par dossier.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    // Un lien « get.php?username=…&password=… » vient d'un serveur Xtream :
                    // le mode Xtream Codes donne en plus le guide TV et les résumés.
                    xtreamFromM3u(m3uUrl)?.let { (detectedServer, detectedUser, detectedPass) ->
                        TextButton(onClick = {
                            server = detectedServer
                            username = detectedUser
                            password = detectedPass
                            mode = LoginMode.XTREAM
                            error = null
                        }) {
                            Text(
                                "Ce lien vient d'un serveur Xtream : utiliser plutôt le mode Xtream Codes " +
                                    "(guide TV, résumés des films)",
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }

            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }

            if (loading) {
                Row(
                    modifier = Modifier.height(52.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    Text(
                        if (mode == LoginMode.M3U) "Téléchargement de la liste…" else "Connexion en cours…",
                    )
                }
            } else {
                ActionButton(
                    text = if (mode == LoginMode.M3U) "Charger la liste" else "Se connecter",
                    icon = Icons.AutoMirrored.Filled.Login,
                    onClick = { submit() },
                    primary = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ModeTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    FocusCard(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(28.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        focusedColor = if (selected) Color(0xFF7BA3FF) else AppColors.Focused,
        focusScale = 1.05f,
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = Color.White)
            Spacer(Modifier.size(8.dp))
            Text(
                label,
                color = Color.White,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
            )
        }
    }
}

/** Serveur, identifiant et mot de passe contenus dans un lien M3U Xtream (get.php), s'il y en a. */
internal fun xtreamFromM3u(link: String): Triple<String, String, String>? {
    val url = link.trim().toHttpUrlOrNull() ?: return null
    if (!url.encodedPath.endsWith("get.php")) return null
    val user = url.queryParameter("username")?.takeIf { it.isNotBlank() } ?: return null
    val pass = url.queryParameter("password")?.takeIf { it.isNotBlank() } ?: return null
    val defaultPort = if (url.scheme == "https") 443 else 80
    val port = if (url.port != defaultPort) ":${url.port}" else ""
    return Triple("${url.scheme}://${url.host}$port/", user, pass)
}
