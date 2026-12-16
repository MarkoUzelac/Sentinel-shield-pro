package com.uzylabs.sentinelshield.prosec.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class SentinelSkinPalette(
    val bgPrimary: Color,
    val bgSecondary: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceHighest: Color,
    val primary: Color,
    val secondaryGreen: Color,
    val cyan: Color,
    val cyanGlow: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val border: Color,
    val borderSubtle: Color,
    val statusUnavailable: Color,
    val previewSwatches: List<Color>
)

fun SentinelSkin.toPalette(): SentinelSkinPalette = when (this) {
    SentinelSkin.PHOSPHOR_MATRIX -> SentinelSkinPalette(
        bgPrimary = Color(0xFF060A08),
        bgSecondary = Color(0xFF0B120E),
        surface = Color(0xFF111C16),
        surfaceElevated = Color(0xFF17261E),
        surfaceHighest = Color(0xFF1E3126),
        primary = Color(0xFFB7FF00),
        secondaryGreen = Color(0xFF5EE878),
        cyan = Color(0xFF18DEFF),
        cyanGlow = Color(0xFF6CEBFF),
        textPrimary = Color(0xFFECF6EE),
        textSecondary = Color(0xFF9AB0A2),
        textMuted = Color(0xFF6F8578),
        border = Color(0xFF253A2D),
        borderSubtle = Color(0xFF1B2B21),
        statusUnavailable = Color(0xFF72867A),
        previewSwatches = listOf(Color(0xFF060A08), Color(0xFFB7FF00), Color(0xFF5EE878), Color(0xFF18DEFF))
    )

    SentinelSkin.ARCTIC_CYAN -> SentinelSkinPalette(
        bgPrimary = Color(0xFF050910),
        bgSecondary = Color(0xFF09111B),
        surface = Color(0xFF0F1A29),
        surfaceElevated = Color(0xFF15253A),
        surfaceHighest = Color(0xFF1D314B),
        primary = Color(0xFF2FE4FF),
        secondaryGreen = Color(0xFF4BE2B0),
        cyan = Color(0xFF78B7FF),
        cyanGlow = Color(0xFF8CF0FF),
        textPrimary = Color(0xFFECF5FC),
        textSecondary = Color(0xFF9AB2C9),
        textMuted = Color(0xFF6E879E),
        border = Color(0xFF223850),
        borderSubtle = Color(0xFF18293B),
        statusUnavailable = Color(0xFF6F869B),
        previewSwatches = listOf(Color(0xFF050910), Color(0xFF2FE4FF), Color(0xFF4BE2B0), Color(0xFF78B7FF))
    )

    SentinelSkin.AMBER_COMMAND -> SentinelSkinPalette(
        bgPrimary = Color(0xFF0A0805),
        bgSecondary = Color(0xFF120E08),
        surface = Color(0xFF1C160E),
        surfaceElevated = Color(0xFF271F14),
        surfaceHighest = Color(0xFF33281A),
        primary = Color(0xFFFFC130),
        secondaryGreen = Color(0xFF70E070),
        cyan = Color(0xFF42D6C8),
        cyanGlow = Color(0xFFFFE082),
        textPrimary = Color(0xFFFAF3E6),
        textSecondary = Color(0xFFBFB096),
        textMuted = Color(0xFF8A7C66),
        border = Color(0xFF3D3120),
        borderSubtle = Color(0xFF2B2216),
        statusUnavailable = Color(0xFF8A7F6E),
        previewSwatches = listOf(Color(0xFF0A0805), Color(0xFFFFC130), Color(0xFF42D6C8), Color(0xFF70E070))
    )

    SentinelSkin.OBSIDIAN_STEALTH -> SentinelSkinPalette(
        bgPrimary = Color(0xFF07080B),
        bgSecondary = Color(0xFF0D1015),
        surface = Color(0xFF141920),
        surfaceElevated = Color(0xFF1B222C),
        surfaceHighest = Color(0xFF232C38),
        primary = Color(0xFF32E6A6),
        secondaryGreen = Color(0xFF6BE88D),
        cyan = Color(0xFF5CC8FF),
        cyanGlow = Color(0xFF8EEAD0),
        textPrimary = Color(0xFFE9EEF5),
        textSecondary = Color(0xFF94A2B5),
        textMuted = Color(0xFF687689),
        border = Color(0xFF283342),
        borderSubtle = Color(0xFF1D2530),
        statusUnavailable = Color(0xFF6E7B8C),
        previewSwatches = listOf(Color(0xFF07080B), Color(0xFF32E6A6), Color(0xFF5CC8FF), Color(0xFF6BE88D))
    )
}

val LocalSentinelPalette = staticCompositionLocalOf { SentinelSkin.PHOSPHOR_MATRIX.toPalette() }
val LocalReducedMotion = staticCompositionLocalOf { false }

// Fixed high-contrast semantic threat & warning colors (invariant across skins for IMSI / anomaly safety)
val PhosphorAmber = Color(0xFFFFB533)
val PhosphorOrange = Color(0xFFFF8C00)
val PhosphorRed = Color(0xFFFF4757)
val StatusStale = PhosphorAmber
val StatusCritical = PhosphorRed

// Dynamic skin-reactive tokens backed by LocalSentinelPalette
val PhosphorBgPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.bgPrimary
val PhosphorBgSecondary: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.bgSecondary
val PhosphorSurface: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.surface
val PhosphorSurfaceElevated: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.surfaceElevated
val PhosphorSurfaceHighest: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.surfaceHighest
val PhosphorPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.primary
val PhosphorSecondaryGreen: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.secondaryGreen
val PhosphorCyan: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.cyan
val PhosphorTextPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.textPrimary
val PhosphorTextSecondary: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.textSecondary
val PhosphorBorder: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.border
val PhosphorBorderSubtle: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.borderSubtle

// Semantic Tactical Aliases mapped dynamically to the active skin
val TacticalDarkBackground: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.bgPrimary
val TacticalDarkSurface: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.bgSecondary
val TacticalDarkCard: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.surface
val TacticalDarkCardBorder: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.border
val TacticalDarkSurfaceVariant: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.surfaceElevated

// Phosphor & Telemetry Accent Colors
val NeonCyan: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.cyan
val NeonCyanGlow: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.cyanGlow
val NeonGreen: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.primary
val NeonGreenGlow: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.secondaryGreen

// Evidence & Security Status Colors
val StatusActive: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.secondaryGreen
val StatusUnverified: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.cyan
val StatusUnavailable: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.statusUnavailable

// Typography & Contrast
val TextPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.textPrimary
val TextSecondary: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.textSecondary
val TextMuted: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.textMuted
val TextTerminalGreen: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.primary
val TextTerminalCyan: Color
    @Composable @ReadOnlyComposable get() = LocalSentinelPalette.current.cyan
