package com.uzylabs.sentinelshield.prosec.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

fun buildSentinelColorScheme(palette: SentinelSkinPalette): ColorScheme = darkColorScheme(
    primary = palette.primary,
    onPrimary = palette.bgPrimary,
    primaryContainer = palette.surfaceElevated,
    onPrimaryContainer = palette.primary,
    secondary = palette.secondaryGreen,
    onSecondary = palette.bgPrimary,
    secondaryContainer = palette.surfaceElevated,
    onSecondaryContainer = palette.secondaryGreen,
    tertiary = palette.cyan,
    onTertiary = palette.bgPrimary,
    tertiaryContainer = palette.surfaceElevated,
    onTertiaryContainer = palette.cyan,
    background = palette.bgPrimary,
    onBackground = palette.textPrimary,
    surface = palette.bgSecondary,
    onSurface = palette.textPrimary,
    surfaceVariant = palette.surface,
    onSurfaceVariant = palette.textSecondary,
    surfaceContainerLowest = palette.bgPrimary,
    surfaceContainerLow = palette.bgSecondary,
    surfaceContainer = palette.surface,
    surfaceContainerHigh = palette.surfaceElevated,
    surfaceContainerHighest = palette.surfaceHighest,
    outline = palette.border,
    outlineVariant = palette.borderSubtle,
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
    skin: SentinelSkin = SentinelSkin.PHOSPHOR_MATRIX,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = remember(skin) { skin.toPalette() }
    val colorScheme = remember(palette) { buildSentinelColorScheme(palette) }

    CompositionLocalProvider(
        LocalSentinelPalette provides palette,
        LocalReducedMotion provides reducedMotion
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = SentinelShapes,
            content = content
        )
    }
}
