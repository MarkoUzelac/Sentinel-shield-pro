package com.uzylabs.sentinelshield.prosec.ui.theme

import androidx.compose.ui.graphics.Color

// PHOSPHOR MATRIX — Refined OLED Cybersecurity Palette
val PhosphorBgPrimary = Color(0xFF060A08)
val PhosphorBgSecondary = Color(0xFF0B120E)
val PhosphorSurface = Color(0xFF111C16)
val PhosphorSurfaceElevated = Color(0xFF17261E)
val PhosphorSurfaceHighest = Color(0xFF1E3126)
val PhosphorPrimary = Color(0xFFB7FF00)
val PhosphorSecondaryGreen = Color(0xFF5EE878)
val PhosphorCyan = Color(0xFF18DEFF)
val PhosphorAmber = Color(0xFFFFB533)
val PhosphorOrange = Color(0xFFFF8C00)
val PhosphorRed = Color(0xFFFF4757)
val PhosphorTextPrimary = Color(0xFFECF6EE)
val PhosphorTextSecondary = Color(0xFF9AB0A2)
val PhosphorBorder = Color(0xFF253A2D)
val PhosphorBorderSubtle = Color(0xFF1B2B21)

// Semantic Tactical Aliases mapped cleanly to Phosphor Matrix
val TacticalDarkBackground = PhosphorBgPrimary
val TacticalDarkSurface = PhosphorBgSecondary
val TacticalDarkCard = PhosphorSurface
val TacticalDarkCardBorder = PhosphorBorder
val TacticalDarkSurfaceVariant = PhosphorSurfaceElevated

// Phosphor & Telemetry Accent Colors
val NeonCyan = PhosphorCyan
val NeonCyanGlow = Color(0xFF6CEBFF)
val NeonGreen = PhosphorPrimary
val NeonGreenGlow = PhosphorSecondaryGreen

// Evidence & Security Status Colors
val StatusActive = PhosphorSecondaryGreen
val StatusStale = PhosphorAmber
val StatusUnverified = PhosphorCyan
val StatusUnavailable = Color(0xFF72867A)
val StatusCritical = PhosphorRed

// Typography & Contrast
val TextPrimary = PhosphorTextPrimary
val TextSecondary = PhosphorTextSecondary
val TextMuted = Color(0xFF6F8578)
val TextTerminalGreen = PhosphorPrimary
val TextTerminalCyan = PhosphorCyan
