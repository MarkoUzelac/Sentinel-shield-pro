package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val TacticalColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = TacticalDarkBackground,
    primaryContainer = TacticalDarkSurfaceVariant,
    onPrimaryContainer = NeonCyanGlow,
    secondary = NeonGreen,
    onSecondary = TacticalDarkBackground,
    secondaryContainer = TacticalDarkSurfaceVariant,
    onSecondaryContainer = NeonGreenGlow,
    tertiary = StatusStale,
    onTertiary = TacticalDarkBackground,
    background = TacticalDarkBackground,
    onBackground = TextPrimary,
    surface = TacticalDarkSurface,
    onSurface = TextPrimary,
    surfaceVariant = TacticalDarkCard,
    onSurfaceVariant = TextSecondary,
    outline = TacticalDarkCardBorder,
    error = StatusCritical,
    onError = Color.White
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TacticalColorScheme,
        typography = Typography,
        content = content
    )
}
