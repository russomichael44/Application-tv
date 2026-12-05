package com.applicationtv.iptv.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.applicationtv.iptv.data.BackgroundTheme

object AppColors {
    val Gold = Color(0xFFFFC447)

    /** Texte secondaire, assez clair pour rester lisible sur tous les fonds. */
    val TextSecondary = Color(0xFFCAD2DC)

    val Live = listOf(Color(0xFFE5484D), Color(0xFFB4235F))
    val Movies = listOf(Color(0xFF2F6BEA), Color(0xFF3B2FB5))
    val Series = listOf(Color(0xFF8B3FE0), Color(0xFF5B21B6))
    val Playlists = listOf(Color(0xFF0E9F6E), Color(0xFF0B6B57))
    val Refresh = listOf(Color(0xFFF59E0B), Color(0xFFC2410C))
    val Settings = listOf(Color(0xFF4A5568), Color(0xFF2D3440))
}

/**
 * Couleurs d'un thème.
 *  - [accent] : fond de l'élément sélectionné (texte blanc bien lisible dessus) ;
 *  - [accentLight] : icônes, titres de section, boutons cochés.
 */
@Immutable
data class Palette(
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val card: Color,
    val cardHigh: Color,
    val accent: Color,
    val accentLight: Color,
) {
    val background: Brush get() = Brush.verticalGradient(listOf(backgroundTop, backgroundBottom))

    /** Bouton principal quand il a le focus. */
    val accentFocused: Color get() = lerp(accent, Color.White, 0.2f)
}

fun BackgroundTheme.palette(): Palette = when (this) {
    BackgroundTheme.NUIT -> Palette(
        Color(0xFF14254A), Color(0xFF070B14), Color(0xFF1C2944), Color(0xFF263556), Color(0xFF1D4ED8), Color(0xFF7AA5FF),
    )
    BackgroundTheme.NOIR -> Palette(
        Color(0xFF000000), Color(0xFF000000), Color(0xFF161616), Color(0xFF262626), Color(0xFF2563EB), Color(0xFF6CB0FF),
    )
    BackgroundTheme.OCEAN -> Palette(
        Color(0xFF004466), Color(0xFF001521), Color(0xFF0C2E42), Color(0xFF15405A), Color(0xFF0369A1), Color(0xFF4CC9F8),
    )
    BackgroundTheme.VIOLET -> Palette(
        Color(0xFF34137A), Color(0xFF0B0418), Color(0xFF27153F), Color(0xFF362057), Color(0xFF6D28D9), Color(0xFFB39BFF),
    )
    BackgroundTheme.FORET -> Palette(
        Color(0xFF0D4A37), Color(0xFF03140F), Color(0xFF12372C), Color(0xFF1A4839), Color(0xFF047857), Color(0xFF4ADE9F),
    )
    BackgroundTheme.CREPUSCULE -> Palette(
        Color(0xFF5A1A3A), Color(0xFF140510), Color(0xFF3B1529), Color(0xFF4F1D38), Color(0xFFC2410C), Color(0xFFFFA45C),
    )
    BackgroundTheme.ROUGE -> Palette(
        Color(0xFF4A0D0D), Color(0xFF0D0202), Color(0xFF301010), Color(0xFF451717), Color(0xFFB91C1C), Color(0xFFFF8A8A),
    )
    BackgroundTheme.ARDOISE -> Palette(
        Color(0xFF334050), Color(0xFF11151B), Color(0xFF262E39), Color(0xFF333D4A), Color(0xFF2563EB), Color(0xFF79B4FF),
    )
}

/** Couleurs du thème choisi dans les Paramètres. */
val LocalPalette = staticCompositionLocalOf { BackgroundTheme.NUIT.palette() }

/**
 * Thème de l'application.
 * [textScale] agrandit tous les textes (réglage « Taille du texte »).
 */
@Composable
fun IptvTheme(
    theme: BackgroundTheme = BackgroundTheme.NUIT,
    textScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    val palette = theme.palette()
    val colorScheme = darkColorScheme(
        primary = palette.accentLight,
        onPrimary = Color(0xFF0B1020),
        secondary = AppColors.Gold,
        onSecondary = Color.Black,
        background = palette.backgroundBottom,
        onBackground = Color.White,
        surface = palette.card,
        onSurface = Color.White,
        surfaceVariant = palette.cardHigh,
        onSurfaceVariant = AppColors.TextSecondary,
        surfaceContainerHigh = palette.cardHigh,
        surfaceContainerHighest = palette.cardHigh,
        outline = AppColors.TextSecondary,
        error = Color(0xFFFF8A80),
    )
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalPalette provides palette,
        LocalDensity provides Density(density.density, density.fontScale * textScale),
    ) {
        MaterialTheme(colorScheme = colorScheme) {
            // Texte blanc par défaut (sinon Compose écrit en noir hors des cartes : illisible sur fond sombre).
            CompositionLocalProvider(LocalContentColor provides Color.White, content = content)
        }
    }
}
