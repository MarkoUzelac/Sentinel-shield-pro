package com.aistudio.sentinelshield.prosec.ui.theme

import androidx.compose.ui.graphics.Color

// PHOSPHOR MATRIX — Official OLED Cybersecurity Palette
val PhosphorBgPrimary = Color(0xFF050806)
val PhosphorBgSecondary = Color(0xFF0A100D)
val PhosphorSurface = Color(0xFF101A14)
val PhosphorSurfaceElevated = Color(0xFF16241C)
val PhosphorPrimary = Color(0xFFB7FF00)
val PhosphorSecondaryGreen = Color(0xFF64E572)
val PhosphorCyan = Color(0xFF00D9FF)
val PhosphorAmber = Color(0xFFFFB020)
val PhosphorRed = Color(0xFFFF3B45)
val PhosphorTextPrimary = Color(0xFFE8F5E9)
val PhosphorTextSecondary = Color(0xFF91A398)
val PhosphorBorder = Color(0xFF24372B)

// Semantic Tactical Aliases mapped cleanly to Phosphor Matrix
val TacticalDarkBackground = PhosphorBgPrimary
val TacticalDarkSurface = PhosphorBgSecondary
val TacticalDarkCard = PhosphorSurface
val TacticalDarkCardBorder = PhosphorBorder
val TacticalDarkSurfaceVariant = PhosphorSurfaceElevated

// Phosphor & Telemetry Accent Colors
val NeonCyan = PhosphorCyan
val NeonCyanGlow = Color(0xFF5CE7FF)
val NeonGreen = PhosphorPrimary
val NeonGreenGlow = PhosphorSecondaryGreen

// Evidence & Security Status Colors
val StatusActive = PhosphorSecondaryGreen
val StatusStale = PhosphorAmber
val StatusUnverified = PhosphorCyan
val StatusUnavailable = Color(0xFF6A7D72)
val StatusCritical = PhosphorRed

// Typography & Contrast
val TextPrimary = PhosphorTextPrimary
val TextSecondary = PhosphorTextSecondary
val TextMuted = Color(0xFF677A6F)
val TextTerminalGreen = PhosphorPrimary
val TextTerminalCyan = PhosphorCyan
