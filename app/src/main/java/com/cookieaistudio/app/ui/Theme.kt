package com.cookieaistudio.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0B0F19)
val SurfaceDark = Color(0xFF131926)
val SurfaceElevated = Color(0xFF1B2436)
val BorderSubtle = Color(0xFF28344B)
val AccentCyan = Color(0xFF38BDF8)
val AccentPurple = Color(0xFFA78BFA)
val AccentGreen = Color(0xFF34D399)
val AccentAmber = Color(0xFFFBBF24)
val AccentRed = Color(0xFFF87171)
val TextPrimary = Color(0xFFE2E8F0)
val TextSecondary = Color(0xFF94A3B8)

private val AppDarkColors = darkColorScheme(
    primary = AccentCyan,
    onPrimary = Color(0xFF04131E),
    secondary = AccentPurple,
    onSecondary = Color(0xFF130B24),
    tertiary = AccentGreen,
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
    error = AccentRed,
    onError = Color(0xFF2A0909)
)

@Composable
fun CookieAITheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppDarkColors,
        content = content
    )
}
