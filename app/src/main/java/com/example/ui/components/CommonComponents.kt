package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EvidenceStatus
import com.example.ui.theme.*

@Composable
fun StatusBadge(
    status: EvidenceStatus,
    modifier: Modifier = Modifier
) {
    val (bgColor, textColor, label) = when (status) {
        EvidenceStatus.ACTIVE -> Triple(StatusActive.copy(alpha = 0.15f), StatusActive, "ACTIVE")
        EvidenceStatus.STALE -> Triple(StatusStale.copy(alpha = 0.15f), StatusStale, "STALE")
        EvidenceStatus.ACTIVE_UNVERIFIED -> Triple(StatusUnverified.copy(alpha = 0.15f), StatusUnverified, "UNVERIFIED")
        EvidenceStatus.UNAVAILABLE -> Triple(StatusUnavailable.copy(alpha = 0.15f), StatusUnavailable, "UNAVAILABLE")
        EvidenceStatus.ERROR -> Triple(StatusCritical.copy(alpha = 0.15f), StatusCritical, "ERROR")
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .border(1.dp, textColor.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(textColor)
        )
        Text(
            text = label,
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
fun TacticalCard(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    status: EvidenceStatus? = null,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, TacticalDarkCardBorder, RoundedCornerShape(8.dp)),
        colors = CardDefaults.cardColors(
            containerColor = TacticalDarkCard
        ),
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (icon != null) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(TacticalDarkSurfaceVariant)
                                .border(1.dp, NeonCyan.copy(alpha = 0.3f), RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = title,
                                tint = NeonCyan,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (status != null) {
                        StatusBadge(status = status)
                    }
                    action?.invoke()
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
fun TelemetryRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    isMono: Boolean = true,
    accentColor: Color? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Text(
            text = value,
            style = if (isMono) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
            color = accentColor ?: TextPrimary,
            fontWeight = if (isMono) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
fun EvidenceProvenanceFooter(
    source: String,
    capturedAt: String,
    provenance: String,
    freshnessMs: Long?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .border(0.5.dp, TacticalDarkCardBorder.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
            .background(TacticalDarkBackground.copy(alpha = 0.4f))
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "SOURCE: $source",
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                color = TextMuted
            )
            Text(
                text = "AGE: ${freshnessMs?.let { "${it}ms" } ?: "UNAVAILABLE"}",
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                color = if (freshnessMs != null && freshnessMs > 300_000) StatusStale else NeonGreen
            )
        }
        Text(
            text = "PROVENANCE: $provenance",
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            color = TextMuted,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
fun SignalStrengthBar(
    signalDbm: Int?,
    signalLevel: Int?,
    modifier: Modifier = Modifier,
    maxBars: Int = 4
) {
    val activeBars = signalLevel?.coerceIn(0, maxBars) ?: 0
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        for (i in 1..maxBars) {
            val barHeight = (6 + (i * 4)).dp
            val isLit = i <= activeBars
            val color = when {
                !isLit -> TacticalDarkSurfaceVariant
                activeBars <= 1 -> StatusCritical
                activeBars == 2 -> StatusStale
                else -> NeonGreen
            }
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(barHeight)
                    .clip(RoundedCornerShape(1.dp))
                    .background(color)
            )
        }
    }
}

@Composable
fun SignalHistorySparkline(
    samples: List<com.example.model.SignalSample>,
    modifier: Modifier = Modifier,
    lineColor: Color = PhosphorPrimary
) {
    val values = samples.mapNotNull { it.signalDbm }
    if (values.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(PhosphorBgPrimary.copy(alpha = 0.6f))
                .border(0.5.dp, PhosphorBorder, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (values.isEmpty()) "SIGNAL HISTORY: AWAITING SAMPLES" else "SIGNAL HISTORY: 1 SAMPLE (${values.first()} dBm)",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
        return
    }

    val minDbm = (values.minOrNull() ?: -120).coerceAtMost(-120)
    val maxDbm = (values.maxOrNull() ?: -50).coerceAtLeast(-50)
    val span = (maxDbm - minDbm).coerceAtLeast(10)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "SIGNAL HISTORY (${values.size} OBS)",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Text(
                text = "MIN ${values.minOrNull()} / MAX ${values.maxOrNull()} dBm",
                style = MaterialTheme.typography.labelSmall,
                color = lineColor
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        androidx.compose.foundation.Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(PhosphorBgPrimary.copy(alpha = 0.7f))
                .border(0.5.dp, PhosphorBorder, RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            val stepX = size.width / (values.size - 1).coerceAtLeast(1)
            val path = androidx.compose.ui.graphics.Path()
            values.forEachIndexed { index, dbm ->
                val x = index * stepX
                val normY = ((dbm - minDbm).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                val y = size.height - (normY * size.height)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = lineColor,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
            )
            values.forEachIndexed { index, dbm ->
                val x = index * stepX
                val normY = ((dbm - minDbm).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                val y = size.height - (normY * size.height)
                drawCircle(
                    color = if (index == values.lastIndex) PhosphorCyan else lineColor,
                    radius = if (index == values.lastIndex) 3.dp.toPx() else 1.8.dp.toPx(),
                    center = androidx.compose.ui.geometry.Offset(x, y)
                )
            }
        }
    }
}
