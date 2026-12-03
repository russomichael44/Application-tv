package com.applicationtv.iptv.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object AppColors {
    val Background = Color(0xFF0D1117)
    val Surface = Color(0xFF161B22)
    val SurfaceHigh = Color(0xFF21262D)
    val Focused = Color(0xFF2D3A55)
    val Primary = Color(0xFF5B8CFF)
    val Gold = Color(0xFFFFC447)
    val TextSecondary = Color(0xFF9DA7B3)

    val Live = listOf(Color(0xFFE5484D), Color(0xFFB4235F))
    val Movies = listOf(Color(0xFF2F6BEA), Color(0xFF3B2FB5))
    val Series = listOf(Color(0xFF8B3FE0), Color(0xFF5B21B6))
    val Settings = listOf(Color(0xFF3D4756), Color(0xFF252C36))
}

private val colorScheme = darkColorScheme(
    primary = AppColors.Primary,
    onPrimary = Color.White,
    secondary = AppColors.Gold,
    onSecondary = Color.Black,
    background = AppColors.Background,
    onBackground = Color(0xFFE6EDF3),
    surface = AppColors.Surface,
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = AppColors.SurfaceHigh,
    onSurfaceVariant = AppColors.TextSecondary,
    surfaceContainerHigh = AppColors.SurfaceHigh,
    error = Color(0xFFFF6B6B),
)

@Composable
fun IptvTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colorScheme, content = content)
}
