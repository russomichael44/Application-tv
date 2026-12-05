package com.applicationtv.iptv.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.applicationtv.iptv.data.LoginMode
import com.applicationtv.iptv.desktop.remote.DesktopNetwork
import com.applicationtv.iptv.desktop.remote.PhoneEntryPage
import com.applicationtv.iptv.remote.RemoteCredentials
import com.applicationtv.iptv.remote.RemoteLoginServer
import com.applicationtv.iptv.remote.RemoteReply
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Saisie depuis le téléphone : adresse de la page à ouvrir (contenue dans le QR code). */
@Stable
class PhoneEntryState {
    internal var ip by mutableStateOf<String?>(null)
    internal var port by mutableIntStateOf(0)
    internal var token by mutableStateOf("")
    internal var checked by mutableStateOf(false)
    internal var failed by mutableStateOf(false)

    val url: String?
        get() {
            val address = ip ?: return null
            return if (port > 0) "http://$address:$port/$token" else null
        }
}

/**
 * Petit serveur web local actif tant que l'écran est affiché et [enabled] vrai.
 * [defaults] : serveur et type de connexion pré-remplis sur le téléphone.
 */
@Composable
fun rememberPhoneEntry(
    enabled: Boolean,
    defaults: () -> Pair<String, LoginMode>,
    onReceived: (RemoteCredentials) -> Deferred<RemoteReply>,
): PhoneEntryState {
    val state = remember { PhoneEntryState() }
    val currentDefaults by rememberUpdatedState(defaults)
    val currentOnReceived by rememberUpdatedState(onReceived)

    DisposableEffect(enabled) {
        if (!enabled || !PhoneEntryPage.available) {
            state.failed = enabled
            return@DisposableEffect onDispose { }
        }
        val server = RemoteLoginServer(
            page = {
                val (serverUrl, mode) = currentDefaults()
                PhoneEntryPage.render(serverUrl, mode)
            },
            onReceived = { currentOnReceived(it) },
            screen = "le PC",
        )
        if (server.start()) {
            state.token = server.token
            state.port = server.port
            state.failed = false
        } else {
            state.failed = true
        }
        onDispose {
            server.stop()
            state.port = 0
        }
    }

    // L'adresse peut changer (Wi-Fi rebranché, autre réseau…).
    LaunchedEffect(enabled) {
        while (enabled) {
            state.ip = withContext(Dispatchers.IO) { DesktopNetwork.address() }
            state.checked = true
            delay(5_000)
        }
    }
    return state
}

/** Encadré « Saisir avec votre téléphone » : QR code, étapes et adresse à taper. */
@Composable
fun PhoneEntryPanel(
    state: PhoneEntryState,
    notice: String?,
    modifier: Modifier = Modifier,
    onHide: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text("Saisir avec votre téléphone", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        val url = state.url
        when {
            state.failed -> Text(
                "La saisie depuis le téléphone n'a pas pu démarrer sur ce PC. Saisissez vos identifiants dans le formulaire.",
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
            url == null && !state.checked -> CircularProgressIndicator(Modifier.size(32.dp))
            url == null -> Text(
                "Connectez ce PC à votre box (Wi-Fi ou câble Ethernet) pour afficher le QR code.",
                color = AppColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
            else -> {
                QrCode(url, Modifier.size(200.dp))
                Text(
                    "1. Mettez le téléphone sur le même réseau (même box) que le PC.\n" +
                        "2. Scannez le QR code avec l'appareil photo.\n" +
                        "3. Écrivez ou collez vos identifiants, puis touchez « Envoyer sur le PC ».",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.TextSecondary,
                )
                Text(
                    "Si Windows affiche une alerte du pare-feu pour TVPro, cliquez sur « Autoriser » : " +
                        "sinon le téléphone ne pourra pas joindre le PC.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.Gold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    "Sans QR code, tapez cette adresse dans le navigateur du téléphone :",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.TextSecondary,
                    textAlign = TextAlign.Center,
                )
                SelectionContainer {
                    Text(url, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
        }
        if (notice != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color(0xFF3DDC97), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(notice, color = Color(0xFF3DDC97), fontWeight = FontWeight.SemiBold)
            }
        }
        if (onHide != null) {
            TextButton(onClick = onHide) { Text("Masquer le QR code") }
        }
    }
}

/** QR code dessiné en noir sur fond blanc. */
@Composable
fun QrCode(text: String, modifier: Modifier = Modifier) {
    val matrix: BitMatrix? = remember(text) {
        try {
            QRCodeWriter().encode(
                text,
                BarcodeFormat.QR_CODE,
                0,
                0,
                mapOf(EncodeHintType.MARGIN to 2, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
            )
        } catch (e: Exception) {
            null
        }
    }
    Canvas(modifier.background(Color.White, RoundedCornerShape(10.dp)).padding(6.dp)) {
        val qr = matrix ?: return@Canvas
        val cell = size.minDimension / qr.width
        val dot = Size(cell + 0.6f, cell + 0.6f) // léger chevauchement : pas de lignes blanches
        for (y in 0 until qr.height) {
            for (x in 0 until qr.width) {
                if (qr.get(x, y)) drawRect(Color.Black, topLeft = Offset(x * cell, y * cell), size = dot)
            }
        }
    }
}
