package com.applicationtv.iptv.desktop.ui

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.applicationtv.iptv.data.AccessDeniedException
import com.applicationtv.iptv.data.AccountStatusException
import com.applicationtv.iptv.data.AuthException
import com.applicationtv.iptv.data.EmptyPlaylistException
import com.applicationtv.iptv.data.HttpStatusException
import com.applicationtv.iptv.data.InvalidServerException
import com.applicationtv.iptv.desktop.Desktop
import com.google.gson.stream.MalformedJsonException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import javax.net.ssl.SSLException

/** Petit message en bas de la fenêtre (équivalent du « Toast » Android). */
val LocalToast = staticCompositionLocalOf<(String) -> Unit> { {} }

// ---------------------------------------------------------------- Chargement

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

class Loadable<T>(val state: Load<T>, val retry: () -> Unit)

/** Charge des données ([block]) et permet de réessayer en cas d'erreur. */
@Composable
fun <T> rememberLoad(vararg keys: Any?, block: suspend () -> T): Loadable<T> {
    var attempt by remember { mutableIntStateOf(0) }
    val state by produceState<Load<T>>(Load.Loading, *keys, attempt) {
        value = Load.Loading
        value = try {
            Load.Ready(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Load.Failed(e.toUserMessage())
        }
    }
    return Loadable(state) { attempt++ }
}

fun Throwable.toUserMessage(): String = when (this) {
    is AuthException -> "Identifiant ou mot de passe incorrect."
    is AccountStatusException -> when (status.lowercase()) {
        "expired" -> "Votre abonnement a expiré. Contactez votre fournisseur."
        "banned" -> "Votre compte a été suspendu. Contactez votre fournisseur."
        else -> "Votre compte est désactivé. Contactez votre fournisseur."
    }
    is InvalidServerException -> "L'adresse saisie est invalide (elle doit commencer par http:// ou https://)."
    is AccessDeniedException -> "Accès refusé par le serveur : lien invalide ou abonnement expiré."
    is EmptyPlaylistException -> "Aucune chaîne trouvée : ce lien ne semble pas être une liste M3U valide."
    is HttpStatusException -> "Le serveur a répondu avec une erreur (code $code)."
    is UnknownHostException -> "Serveur introuvable. Vérifiez votre connexion Internet."
    is SocketTimeoutException -> "Le serveur met trop de temps à répondre. Réessayez."
    is ConnectException -> "Impossible de joindre le serveur."
    is SSLException -> "Erreur de connexion sécurisée avec le serveur."
    is MalformedJsonException, is IllegalStateException, is NumberFormatException ->
        "La réponse du serveur est illisible."
    is IOException -> "Erreur réseau : ${message ?: javaClass.simpleName}"
    else -> "Erreur inattendue : ${message ?: javaClass.simpleName}"
}

@Composable
fun LoadingBox(message: String = "Chargement…") {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.size(16.dp))
        Text(message, color = AppColors.TextSecondary)
    }
}

@Composable
fun ErrorBox(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp))
        Spacer(Modifier.size(12.dp))
        Text(message, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 560.dp))
        Spacer(Modifier.size(20.dp))
        ActionButton("Réessayer", Icons.Filled.Refresh, onRetry)
    }
}

@Composable
fun EmptyBox(message: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(message, color = AppColors.TextSecondary, textAlign = TextAlign.Center)
    }
}

// ---------------------------------------------------------------- Éléments

@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 24.dp, top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour (Échap)")
            }
            Spacer(Modifier.width(6.dp))
        } else {
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), content = actions)
    }
}

/** Carte cliquable qui s'éclaire au survol de la souris (ou au clavier avec Tab). */
@Composable
fun HoverCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    color: Color = MaterialTheme.colorScheme.surface,
    hoverColor: Color = LocalPalette.current.accent,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val highlighted = hovered || focused
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (highlighted) hoverColor else color)
            .then(if (focused) Modifier.border(2.dp, Color.White, shape) else Modifier)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = contentAlignment,
        content = content,
    )
}

@Composable
fun ActionButton(
    text: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true,
) {
    val palette = LocalPalette.current
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 46.dp).pointerHoverIcon(PointerIcon.Hand),
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) palette.accent else palette.cardHigh,
            contentColor = Color.White,
        ),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SearchField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = true,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) { Icon(Icons.Filled.Close, contentDescription = "Effacer") }
            }
        },
        shape = RoundedCornerShape(24.dp),
    )
}

/** 1:05:09 ou 5:09 */
fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) else String.format(Locale.ROOT, "%d:%02d", m, s)
}

// ---------------------------------------------------------------- Images

/** Logos et affiches téléchargés une fois puis gardés en mémoire (réduits à [ImageCache.load] maxWidth). */
object ImageCache {
    private val cache = object : LinkedHashMap<String, ImageBitmap>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean = size > 300
    }
    private val failed = HashSet<String>()

    fun cached(url: String, maxWidth: Int): ImageBitmap? = synchronized(cache) { cache["$maxWidth|$url"] }

    suspend fun load(url: String, maxWidth: Int): ImageBitmap? {
        cached(url, maxWidth)?.let { return it }
        if (synchronized(failed) { url in failed }) return null
        val bitmap = withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder().url(url).build()
                val bytes = Desktop.repository.client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) response.body?.bytes() else null
                }
                bytes?.let { decode(it, maxWidth) }
            } catch (e: Exception) {
                null
            }
        }
        if (bitmap != null) {
            synchronized(cache) { cache["$maxWidth|$url"] = bitmap }
        } else {
            synchronized(failed) { failed += url }
        }
        return bitmap
    }

    private fun decode(bytes: ByteArray, maxWidth: Int): ImageBitmap {
        val image = Image.makeFromEncoded(bytes)
        if (image.width <= maxWidth) return image.toComposeImageBitmap()
        val height = (image.height * maxWidth.toFloat() / image.width).toInt().coerceAtLeast(1)
        val surface = Surface.makeRasterN32Premul(maxWidth, height)
        surface.canvas.drawImageRect(
            image,
            Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
            Rect.makeWH(maxWidth.toFloat(), height.toFloat()),
            SamplingMode.LINEAR,
            null,
            true,
        )
        return surface.makeImageSnapshot().toComposeImageBitmap()
    }
}

/** Image téléchargée depuis [url] ; [placeholder] tant qu'elle n'est pas là. */
@Composable
fun NetImage(
    url: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    maxWidth: Int = 360,
    placeholder: ImageVector? = null,
) {
    val valid = url?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) }
    val bitmap by produceState(valid?.let { ImageCache.cached(it, maxWidth) }, valid, maxWidth) {
        if (valid != null && value == null) value = ImageCache.load(valid, maxWidth)
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image != null) {
            Image(image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = contentScale)
        } else if (placeholder != null) {
            Icon(placeholder, contentDescription = null, tint = AppColors.TextSecondary.copy(alpha = 0.5f), modifier = Modifier.size(36.dp))
        }
    }
}
