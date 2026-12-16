package com.uzylabs.sentinelshield.prosec.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uzylabs.sentinelshield.prosec.model.InitStepItem
import com.uzylabs.sentinelshield.prosec.model.InitStepStatus
import com.uzylabs.sentinelshield.prosec.ui.theme.*
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun InitializationScreen(
    steps: List<InitStepItem>,
    initCompleted: Boolean,
    hasMissingCriticalPermissions: Boolean,
    onContinueToDashboard: () -> Unit,
    onOpenPermissionWizard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val sweepAngle = if (reducedMotion) {
        45f
    } else {
        val infinite = rememberInfiniteTransition(label = "InitRadar")
        val animatedSweep by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "InitSweep"
        )
        animatedSweep
    }
    val palette = LocalSentinelPalette.current

    val completedCount = steps.count { it.status != InitStepStatus.INITIALIZING }
    val progress = (completedCount.toFloat() / steps.size.coerceAtLeast(1)).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PhosphorBgPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        Spacer(modifier = Modifier.height(8.dp))

        // Animated Phosphor Matrix Startup Radar Emblem
        Box(
            modifier = Modifier.size(132.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = (size.minDimension / 2f) - 4.dp.toPx()
                listOf(0.35f, 0.68f, 1.0f).forEach { frac ->
                    drawCircle(
                        color = palette.primary.copy(alpha = if (frac == 1f) 0.45f else 0.18f),
                        radius = r * frac,
                        center = c,
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }
                val rad = Math.toRadians((sweepAngle - 90f).toDouble()).toFloat()
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to Color.Transparent,
                        0.82f to Color.Transparent,
                        1.0f to palette.primary.copy(alpha = 0.28f),
                        center = c
                    ),
                    startAngle = sweepAngle - 135f,
                    sweepAngle = 45f,
                    useCenter = true
                )
                drawLine(
                    color = palette.primary,
                    start = c,
                    end = Offset(c.x + r * cos(rad), c.y + r * sin(rad)),
                    strokeWidth = 2.dp.toPx()
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(PhosphorSurface)
                    .border(1.dp, PhosphorPrimary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = "Sentinel Shield PRO",
                    tint = PhosphorPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "SENTINEL SHIELD PRO™",
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            color = PhosphorTextPrimary,
            letterSpacing = 1.2.sp
        )
        Text(
            text = "PHOSPHOR MATRIX INITIALIZATION",
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = PhosphorPrimary,
            letterSpacing = 1.1.sp
        )

        Spacer(modifier = Modifier.height(12.dp))

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = PhosphorPrimary,
            trackColor = PhosphorSurfaceElevated
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (initCompleted) "AUDIT COMPLETE" else "RUNNING REAL HARDWARE & OS CHECKS...",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = PhosphorTextSecondary
            )
            Text(
                text = "${(progress * 100).toInt()}%",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = PhosphorPrimary,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(steps, key = { it.code }) { step ->
                InitStepRow(step)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (initCompleted) {
            if (hasMissingCriticalPermissions) {
                Button(
                    onClick = onOpenPermissionWizard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .testTag("init_open_wizard_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PhosphorPrimary,
                        contentColor = PhosphorBgPrimary
                    )
                ) {
                    Text(
                        text = "REVIEW MISSING PERMISSIONS",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onContinueToDashboard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .testTag("init_limited_mode_button"),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PhosphorCyan)
                ) {
                    Text(
                        text = "CONTINUE IN LIMITED MODE",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Button(
                    onClick = onContinueToDashboard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .testTag("init_enter_command_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PhosphorPrimary,
                        contentColor = PhosphorBgPrimary
                    )
                ) {
                    Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "ENTER COMMAND CENTER",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun InitStepRow(step: InitStepItem) {
    val (badgeColor, statusText) = when (step.status) {
        InitStepStatus.INITIALIZING -> PhosphorCyan to "INITIALIZING"
        InitStepStatus.READY -> PhosphorSecondaryGreen to "READY"
        InitStepStatus.PERMISSION_REQUIRED -> PhosphorAmber to "PERMISSION REQUIRED"
        InitStepStatus.DISABLED -> PhosphorAmber to "DISABLED"
        InitStepStatus.UNAVAILABLE -> StatusUnavailable to "UNAVAILABLE"
        InitStepStatus.HARDWARE_UNSUPPORTED -> PhosphorRed to "HW UNSUPPORTED"
        InitStepStatus.CONNECTION_ERROR -> PhosphorRed to "CONNECTION ERROR"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(PhosphorSurface)
            .border(0.6.dp, PhosphorBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = "${step.code} — ${step.title}",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = PhosphorTextPrimary
            )
            Text(
                text = step.detail,
                fontSize = 10.sp,
                color = PhosphorTextSecondary,
                maxLines = 2
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(badgeColor.copy(alpha = 0.16f))
                .border(0.6.dp, badgeColor.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                .padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
            Text(
                text = statusText,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = badgeColor
            )
        }
    }
}
