package com.applicationtv.iptv.ui

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.applicationtv.iptv.data.LoginMode
import com.applicationtv.iptv.remote.LocalNetwork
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

private const val PAGE_ASSET = "saisie_telephone.html"

/**
 * Appareil sans écran tactile ou téléviseur (décodeur Android, Android TV, Fire TV) :
 * le QR code de saisie depuis le téléphone y est affiché d'office.
 */
internal fun prefersPhoneEntry(context: Context): Boolean {
    val pm = context.packageManager
    val tvMode = (context.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) ==
        Configuration.UI_MODE_TYPE_TELEVISION
    return tvMode ||
        pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
        !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
}

/** Saisie depuis le téléphone : adresse de la page à ouvrir (contenue dans le QR code). */
@Stable
class PhoneEntryState {
    internal var ip by mutableStateOf<String?>(null)
    internal var port by mutableIntStateOf(0)
    internal var token by mutableStateOf("")

    /** Adresse du réseau local déjà recherchée au moins une fois. */
    internal var checked by mutableStateOf(false)
    var failed by mutableStateOf(false)
        internal set

    val url: String?
        get() {
            val address = ip ?: return null
            return if (port > 0) "http://$address:$port/$token" else null
        }
}

/**
 * Démarre le petit serveur web local tant que [enabled] est vrai et que l'application est
 * au premier plan. [defaults] : serveur et type de connexion pré-remplis sur le téléphone.
 */
@Composable
fun rememberPhoneEntry(
    enabled: Boolean,
    defaults: () -> Pair<String, LoginMode>,
    onReceived: (RemoteCredentials) -> Deferred<RemoteReply>,
): PhoneEntryState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state = remember { PhoneEntryState() }
    val currentDefaults by rememberUpdatedState(defaults)
    val currentOnReceived by rememberUpdatedState(onReceived)
    val template = remember {
        try {
            context.assets.open(PAGE_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: Exception) {
            ""
        }
    }

    DisposableEffect(enabled, lifecycleOwner) {
        if (!enabled) return@DisposableEffect onDispose { }
        var server: RemoteLoginServer? = null

        fun start() {
            if (server != null) return
            val created = RemoteLoginServer(
                page = {
                    val (serverUrl, mode) = currentDefaults()
                    template
                        .replace("__SERVEUR__", RemoteLoginServer.htmlEscape(serverUrl))
                        .replace("__MODE__", if (mode == LoginMode.M3U) "m3u" else "xtream")
                },
                onReceived = { currentOnReceived(it) },
            )
            if (created.start()) {
                server = created
                state.token = created.token
                state.port = created.port
                state.failed = false
            } else {
                state.failed = true
            }
        }

        fun stop() {
            server?.stop()
            server = null
            state.port = 0
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> start()
                Lifecycle.Event.ON_STOP -> stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            stop()
        }
    }

    // L'adresse peut changer (Wi-Fi branché après l'ouverture de l'écran…).
    LaunchedEffect(enabled) {
        while (enabled) {
            state.ip = withContext(Dispatchers.IO) { LocalNetwork.address(context) }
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
                "La saisie depuis le téléphone n'a pas pu démarrer sur cet appareil.",
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
            url == null && !state.checked -> CircularProgressIndicator(Modifier.size(32.dp))
            url == null -> Text(
                "Connectez cet appareil à votre box (Wi-Fi ou câble Ethernet) pour afficher le QR code.",
                color = AppColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
            else -> {
                QrCode(url, Modifier.size(180.dp))
                Text(
                    "1. Mettez le téléphone sur le même Wi-Fi que la TV.\n" +
                        "2. Scannez le QR code avec l'appareil photo.\n" +
                        "3. Écrivez ou collez vos identifiants, puis touchez « Envoyer sur la TV ».",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.TextSecondary,
                )
                Text(
                    "Sans QR code, tapez cette adresse dans le navigateur du téléphone :",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.TextSecondary,
                    textAlign = TextAlign.Center,
                )
                Text(url, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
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
    Canvas(
        modifier
            .background(Color.White, RoundedCornerShape(10.dp))
            .padding(6.dp),
    ) {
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
