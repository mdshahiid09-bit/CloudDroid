package com.clouddroid.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDarkPrimary = Color(0xFF121417)
val BgDarkSurface = Color(0xFF1A1D23)
val BgDarkElevated = Color(0xFF22262E)
val BorderHairline = Color(0xFF2D333B)
val AccentBlue = Color(0xFF3B82F6)
val AccentEmerald = Color(0xFF10B981)
val AccentAmber = Color(0xFFF59E0B)
val AccentError = Color(0xFFEF4444)
val TextPrimary = Color(0xFFE6EDF3)
val TextSecondary = Color(0xFF8B949E)

private val CloudDroidColorScheme = darkColorScheme(
    primary = AccentBlue,
    onPrimary = Color.White,
    secondary = AccentEmerald,
    background = BgDarkPrimary,
    surface = BgDarkSurface,
    surfaceVariant = BgDarkElevated,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary,
    outline = BorderHairline,
    error = AccentError
)

@Composable
fun CloudDroidTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CloudDroidColorScheme,
        content = content
    )
}
