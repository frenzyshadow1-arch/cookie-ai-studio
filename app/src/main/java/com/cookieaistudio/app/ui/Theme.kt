package com.cookieaistudio.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Warm-dark charcoal + peach palette matching the user's reference screenshot
val BgDark = Color(0xFF0F0D0B)
val SurfaceDark = Color(0xFF191614)
val SurfaceElevated = Color(0xFF221E1A)
val InputBg = Color(0xFF13110F)
val BorderSubtle = Color(0xFF352F29)

val AccentPeach = Color(0xFFE7AE82)
val AccentPeachText = Color(0xFF1A120C)
val AccentAmberSoft = Color(0xFFD9A773)
val AccentGreen = Color(0xFF4ADE80)
val AccentRed = Color(0xFFF87171)

// Backwards-compatible aliases used by existing components
val AccentCyan = AccentPeach
val AccentPurple = AccentAmberSoft
val AccentAmber = AccentAmberSoft

val TextPrimary = Color(0xFFF4F0EC)
val TextSecondary = Color(0xFF9C9187)
val TextMuted = Color(0xFF736960)

private val AppDarkColors = darkColorScheme(
    primary = AccentPeach,
    onPrimary = AccentPeachText,
    secondary = AccentAmberSoft,
    onSecondary = AccentPeachText,
    tertiary = AccentGreen,
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
    error = AccentRed,
    onError = Color(0xFF240909)
)

@Composable
fun CookieAITheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppDarkColors,
        content = content
    )
}
