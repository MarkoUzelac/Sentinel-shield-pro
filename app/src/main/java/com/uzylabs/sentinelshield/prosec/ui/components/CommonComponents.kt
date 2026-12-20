package com.uzylabs.sentinelshield.prosec.ui.components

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.ui.theme.*

@Composable
fun StatusBadge(
    status: EvidenceStatus,
    modifier: Modifier = Modifier,
    labelOverride: String? = null
) {
    val (bgColor, textColor, defaultLabel) = when (status) {
        EvidenceStatus.ACTIVE -> Triple(StatusActive.copy(alpha = 0.14f), StatusActive, "ACTIVE")
        EvidenceStatus.STALE -> Triple(StatusStale.copy(alpha = 0.14f), StatusStale, "STALE")
        EvidenceStatus.ACTIVE_UNVERIFIED -> Triple(StatusUnverified.copy(alpha = 0.14f), StatusUnverified, "UNVERIFIED")
        EvidenceStatus.UNAVAILABLE -> Triple(StatusUnavailable.copy(alpha = 0.14f), StatusUnavailable, "UNAVAILABLE")
        EvidenceStatus.ERROR -> Triple(StatusCritical.copy(alpha = 0.14f), StatusCritical, "ERROR")
    }
    val label = labelOverride?.takeIf { it.isNotBlank() } ?: defaultLabel

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .border(0.8.dp, textColor.copy(alpha = 0.38f), RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "Status $label"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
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
            fontWeight = FontWeight.SemiBold,
            fontFamily = JetBrainsMonoFontFamily,
            letterSpacing = 0.5.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun TacticalLoadingBanner(
    message: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(0.8.dp, PhosphorCyan.copy(alpha = 0.42f), RoundedCornerShape(14.dp))
            .semantics(mergeDescendants = true) {
                contentDescription = message
            },
        shape = RoundedCornerShape(14.dp),
        color = PhosphorSurface,
        shadowElevation = 3.dp,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = PhosphorPrimary
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = PhosphorCyan,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
            }
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = PhosphorPrimary,
                trackColor = PhosphorSurfaceElevated
            )
        }
    }
}

@Composable
fun TacticalEmptyState(
    title: String,
    description: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    accentColor: Color = PhosphorCyan,
    actionLabel: String? = null,
    actionTestTag: String? = null,
    onAction: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(0.8.dp, PhosphorBorder.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        color = PhosphorSurface,
        shadowElevation = 2.dp,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.12f))
                    .border(0.8.dp, accentColor.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = PhosphorTextPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = PhosphorTextSecondary,
                textAlign = TextAlign.Center
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(modifier = Modifier.height(2.dp))
                OutlinedButton(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = accentColor.copy(alpha = 0.08f),
                        contentColor = accentColor
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .let { if (actionTestTag != null) it.testTag(actionTestTag) else it }
                ) {
                    Text(
                        text = actionLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp
                    )
                }
            }
        }
    }
}

@Composable
fun TacticalCard(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    status: EvidenceStatus? = null,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, PhosphorBorder.copy(alpha = 0.68f), RoundedCornerShape(16.dp)),
        colors = CardDefaults.elevatedCardColors(
            containerColor = TacticalDarkCard
        ),
        elevation = CardDefaults.elevatedCardElevation(
            defaultElevation = 4.dp,
            pressedElevation = 6.dp
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (icon != null) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(TacticalDarkSurfaceVariant)
                                .border(0.8.dp, NeonCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = title,
                                tint = NeonCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 12.sp,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (status != null) {
                        StatusBadge(status = status)
                    }
                    action?.invoke()
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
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
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Text(
            text = value,
            style = if (isMono) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
            color = accentColor ?: TextPrimary,
            fontWeight = if (isMono) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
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
            .padding(top = 10.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(0.6.dp, PhosphorBorderSubtle, RoundedCornerShape(10.dp))
            .background(TacticalDarkBackground.copy(alpha = 0.55f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Source: $source",
                fontSize = 10.sp,
                fontFamily = JetBrainsMonoFontFamily,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Text(
                text = freshnessMs?.let { "${it}ms" } ?: "UNAVAILABLE",
                fontSize = 10.sp,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    freshnessMs == null -> TextMuted
                    freshnessMs > 300_000 -> StatusStale
                    else -> StatusActive
                },
                maxLines = 1,
                softWrap = false
            )
        }
        Text(
            text = "Verification: $provenance",
            fontSize = 10.sp,
            fontFamily = JetBrainsMonoFontFamily,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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
        modifier = modifier.semantics {
            contentDescription = signalDbm?.let { "Signal strength $it dBm, $activeBars of $maxBars bars" }
                ?: "Signal strength unavailable"
        },
        horizontalArrangement = Arrangement.spacedBy(3.5.dp),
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
                    .width(4.5.dp)
                    .height(barHeight)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

@Composable
fun SignalHistorySparkline(
    samples: List<com.uzylabs.sentinelshield.prosec.model.SignalSample>,
    modifier: Modifier = Modifier,
    lineColor: Color = PhosphorPrimary
) {
    val values = samples.mapNotNull { it.signalDbm }
    if (values.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(PhosphorBgPrimary.copy(alpha = 0.65f))
                .border(0.6.dp, PhosphorBorder.copy(alpha = 0.6f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (values.isEmpty()) "Signal history awaiting samples" else "1 sample captured (${values.first()} dBm)",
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
        Spacer(modifier = Modifier.height(6.dp))
        val palette = LocalSentinelPalette.current
        androidx.compose.foundation.Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(PhosphorBgPrimary.copy(alpha = 0.72f))
                .border(0.6.dp, PhosphorBorder.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp)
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
                    color = if (index == values.lastIndex) palette.cyan else lineColor,
                    radius = if (index == values.lastIndex) 3.dp.toPx() else 1.8.dp.toPx(),
                    center = androidx.compose.ui.geometry.Offset(x, y)
                )
            }
        }
    }
}

@Composable
fun SubscriptionMetadataChips(
    subscription: com.uzylabs.sentinelshield.prosec.model.SubscriptionEvidence,
    modifier: Modifier = Modifier
) {
    val palette = LocalSentinelPalette.current
    val plmn = listOfNotNull(
        subscription.mcc?.takeIf { it.isNotBlank() },
        subscription.mnc?.takeIf { it.isNotBlank() }
    ).joinToString("-").takeIf { it.isNotBlank() }
    val provenanceLabel = when (subscription.provenance) {
        "android_subscription_manager_esim" -> "SUB_MGR · eSIM"
        "android_subscription_manager_multisim" -> "SUB_MGR · MULTI"
        "android_subscription_manager" -> "SUB_MGR"
        else -> subscription.provenance.uppercase()
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("subscription_chips_${subscription.subscriptionId}"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MetadataChip(
            label = if (subscription.isEmbedded) "eSIM" else "SIM",
            accent = if (subscription.isEmbedded) palette.cyan else PhosphorTextSecondary
        )
        if (plmn != null) {
            MetadataChip(
                label = "PLMN $plmn",
                accent = palette.primary
            )
        }
        if (subscription.isNetworkRoaming) {
            MetadataChip(
                label = "ROAMING",
                accent = PhosphorAmber
            )
        }
        MetadataChip(
            label = provenanceLabel,
            accent = TextMuted
        )
    }
}

@Composable
private fun MetadataChip(
    label: String,
    accent: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(0.6.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

