package com.aistudio.sentinelshield.prosec.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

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
    background = PhosphorBgPrimary,
    onBackground = PhosphorTextPrimary,
    surface = PhosphorBgSecondary,
    onSurface = PhosphorTextPrimary,
    surfaceVariant = PhosphorSurface,
    onSurfaceVariant = PhosphorTextSecondary,
    outline = PhosphorBorder,
    error = PhosphorRed,
    onError = Color.White
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PhosphorMatrixColorScheme,
        typography = Typography,
        content = content
    )
}
