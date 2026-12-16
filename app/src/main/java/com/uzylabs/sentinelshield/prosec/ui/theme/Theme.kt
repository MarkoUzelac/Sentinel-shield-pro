package com.uzylabs.sentinelshield.prosec.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val PhosphorMatrixColorScheme = darkColorScheme(
    primary = PhosphorPrimary,
    onPrimary = PhosphorBgPrimary,
    primaryContainer = PhosphorSurfaceElevated,
    onPrimaryContainer = PhosphorPrimary,
    secondary = PhosphorSecondaryGreen,
    onSecondary = PhosphorBgPrimary,
    secondaryContainer = PhosphorSurfaceElevated,
    onSecondaryContainer = PhosphorSecondaryGreen,
    tertiary = PhosphorCyan,
    onTertiary = PhosphorBgPrimary,
    tertiaryContainer = PhosphorSurfaceElevated,
    onTertiaryContainer = PhosphorCyan,
    background = PhosphorBgPrimary,
    onBackground = PhosphorTextPrimary,
    surface = PhosphorBgSecondary,
    onSurface = PhosphorTextPrimary,
    surfaceVariant = PhosphorSurface,
    onSurfaceVariant = PhosphorTextSecondary,
    surfaceContainerLowest = PhosphorBgPrimary,
    surfaceContainerLow = PhosphorBgSecondary,
    surfaceContainer = PhosphorSurface,
    surfaceContainerHigh = PhosphorSurfaceElevated,
    surfaceContainerHighest = PhosphorSurfaceHighest,
    outline = PhosphorBorder,
    outlineVariant = PhosphorBorderSubtle,
    error = PhosphorRed,
    onError = Color.White,
    errorContainer = Color(0xFF3B1217),
    onErrorContainer = Color(0xFFFFDAD9)
)

val SentinelShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PhosphorMatrixColorScheme,
        typography = Typography,
        shapes = SentinelShapes,
        content = content
    )
}
