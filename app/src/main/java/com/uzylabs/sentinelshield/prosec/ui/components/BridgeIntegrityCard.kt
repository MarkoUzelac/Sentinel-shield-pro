package com.uzylabs.sentinelshield.prosec.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.telemetry.TelephonyBridgeMetrics
import com.uzylabs.sentinelshield.prosec.telemetry.TelephonyObservationEnvelope
import com.uzylabs.sentinelshield.prosec.telemetry.TelephonyProvenance
import com.uzylabs.sentinelshield.prosec.ui.theme.JetBrainsMonoFontFamily
import com.uzylabs.sentinelshield.prosec.ui.theme.LocalReducedMotion
import com.uzylabs.sentinelshield.prosec.ui.theme.NeonCyan
import com.uzylabs.sentinelshield.prosec.ui.theme.NeonGreen
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorAmber
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorBorder
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorBorderSubtle
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorPrimary
import com.uzylabs.sentinelshield.prosec.ui.theme.StatusActive
import com.uzylabs.sentinelshield.prosec.ui.theme.StatusCritical
import com.uzylabs.sentinelshield.prosec.ui.theme.StatusUnavailable
import com.uzylabs.sentinelshield.prosec.ui.theme.StatusUnverified
import com.uzylabs.sentinelshield.prosec.ui.theme.TacticalDarkBackground
import com.uzylabs.sentinelshield.prosec.ui.theme.TacticalDarkSurfaceVariant
import com.uzylabs.sentinelshield.prosec.ui.theme.TextMuted
import com.uzylabs.sentinelshield.prosec.ui.theme.TextPrimary
import com.uzylabs.sentinelshield.prosec.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class BridgeHealthDisplay(
    val status: EvidenceStatus,
    val label: String,
    val color: Color,
    val shouldPulse: Boolean
)

@Composable
fun BridgeIntegrityCard(
    metrics: TelephonyBridgeMetrics,
    latestEnvelope: TelephonyObservationEnvelope?,
    onTriggerActiveScan: () -> Unit,
    isScanning: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    var showJsonDialog by remember { mutableStateOf(false) }
    var digestCopied by remember { mutableStateOf(false) }
    var jsonCopied by remember { mutableStateOf(false) }

    val health = when {
        metrics.rejectedCount > 0L -> BridgeHealthDisplay(
            status = EvidenceStatus.ERROR,
            label = "INTEGRITY WARNINGS",
            color = StatusCritical,
            shouldPulse = false
        )
        metrics.publishedCount == 0L && latestEnvelope == null -> BridgeHealthDisplay(
            status = EvidenceStatus.UNAVAILABLE,
            label = "AWAITING TELEMETRY",
            color = StatusUnavailable,
            shouldPulse = false
        )
        metrics.verifiedReceivedCount > 0L -> BridgeHealthDisplay(
            status = EvidenceStatus.ACTIVE,
            label = "IPC VERIFIED • LIVE",
            color = StatusActive,
            shouldPulse = true
        )
        else -> BridgeHealthDisplay(
            status = EvidenceStatus.ACTIVE_UNVERIFIED,
            label = "PUBLISHED • UNVERIFIED",
            color = StatusUnverified,
            shouldPulse = false
        )
    }

    val receiverActive = metrics.isReceiverActive
    val receiverBadgeStatus = if (receiverActive) EvidenceStatus.ACTIVE else EvidenceStatus.UNAVAILABLE
    val receiverBadgeLabel = if (receiverActive) "RX NOT EXPORTED" else "RX STANDBY"

    val pulseAlpha = if (health.shouldPulse && !reducedMotion) {
        val infiniteTransition = rememberInfiniteTransition(label = "bridge_live_pulse")
        val animated by infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1000),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bridge_dot_alpha"
        )
        animated
    } else {
        1f
    }

    TacticalCard(
        title = "SECURE TELEPHONY BRIDGE",
        subtitle = "SHA-256 sealed IPC & provenance monitor",
        icon = Icons.Default.Security,
        status = health.status,
        modifier = modifier.testTag("bridge_integrity_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Live Status & Scoped Receiver Strip (adapts cleanly on narrow screens)
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackStatus = maxWidth < 340.dp
                val statusIndicator: @Composable (Modifier) -> Unit = { indicatorMod ->
                    Row(
                        modifier = indicatorMod
                            .testTag("bridge_status_indicator")
                            .semantics(mergeDescendants = true) {
                                contentDescription = "Bridge integrity status ${health.label}"
                            },
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .alpha(pulseAlpha)
                                .clip(CircleShape)
                                .background(health.color)
                        )
                        Text(
                            text = health.label,
                            fontSize = 11.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = health.color,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                val receiverBadge: @Composable () -> Unit = {
                    StatusBadge(
                        status = receiverBadgeStatus,
                        labelOverride = receiverBadgeLabel,
                        modifier = Modifier.testTag("bridge_receiver_badge")
                    )
                }

                if (stackStatus) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        statusIndicator(Modifier.fillMaxWidth())
                        receiverBadge()
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        statusIndicator(Modifier.weight(1f).padding(end = 8.dp))
                        receiverBadge()
                    }
                }
            }

            HorizontalDivider(color = PhosphorBorderSubtle)

            // 4-Column Live Metrics Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BridgeMetricTile(
                    label = "PUBLISHED",
                    value = metrics.publishedCount.toString(),
                    color = NeonCyan,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bridge_metric_published")
                )
                BridgeMetricTile(
                    label = "VERIFIED",
                    value = metrics.verifiedReceivedCount.toString(),
                    color = if (metrics.verifiedReceivedCount > 0L) StatusActive else TextSecondary,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bridge_metric_verified")
                )
                BridgeMetricTile(
                    label = "REJECTED",
                    value = metrics.rejectedCount.toString(),
                    color = if (metrics.rejectedCount > 0L) StatusCritical else TextSecondary,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bridge_metric_rejected")
                )
                BridgeMetricTile(
                    label = "SEQ",
                    value = "#${metrics.lastSequenceNumber}",
                    color = PhosphorPrimary,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bridge_metric_sequence")
                )
            }

            if (!metrics.lastVerifiedAtUtc.isNullOrBlank()) {
                Text(
                    text = "Last verified broadcast: ${metrics.lastVerifiedAtUtc}",
                    fontSize = 10.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = StatusActive,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("bridge_last_verified_text")
                )
            }

            if (!metrics.lastRejectionReason.isNullOrBlank()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bridge_rejection_banner"),
                    shape = RoundedCornerShape(10.dp),
                    color = StatusCritical.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, StatusCritical.copy(alpha = 0.42f))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Integrity rejection warning",
                            tint = StatusCritical,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Last Rejection: ${metrics.lastRejectionReason}",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusCritical,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (latestEnvelope != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(TacticalDarkSurfaceVariant.copy(alpha = 0.55f))
                        .border(0.8.dp, PhosphorBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val stackProvenance = maxWidth < 340.dp || latestEnvelope.provenance.provenanceCode.length > 18
                        if (stackProvenance) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "LATEST SEALED ENVELOPE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = TextSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                                StatusBadge(
                                    status = latestEnvelope.provenance.status,
                                    labelOverride = latestEnvelope.provenance.provenanceCode
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "LATEST SEALED ENVELOPE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = TextSecondary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                )
                                StatusBadge(
                                    status = latestEnvelope.provenance.status,
                                    labelOverride = latestEnvelope.provenance.provenanceCode
                                )
                            }
                        }
                    }

                    // Live Hardware & Permission Gate Chips
                    ProvenanceReadinessChips(provenance = latestEnvelope.provenance)

                    TelemetryRow("Envelope ID", latestEnvelope.envelopeId)
                    TelemetryRow("Collector Node", latestEnvelope.provenance.collectorNode)
                    TelemetryRow("Captured UTC", latestEnvelope.provenance.capturedAtUtc)
                    TelemetryRow(
                        "Payload Count",
                        "${latestEnvelope.observations.size} cells • ${latestEnvelope.subscriptions.size} subs"
                    )

                    // SHA-256 Digest with tactile Copy button
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(TacticalDarkBackground.copy(alpha = 0.6f))
                            .border(0.6.dp, PhosphorBorderSubtle, RoundedCornerShape(10.dp))
                            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (digestCopied) "SHA-256 DIGEST • COPIED" else "SHA-256 DIGEST",
                                    fontSize = 9.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = if (digestCopied) StatusActive else TextMuted
                                )
                                Text(
                                    text = latestEnvelope.payloadSha256,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = NeonGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("bridge_sha256_text")
                                )
                            }
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(
                                        ClipData.newPlainText("SHA-256 Digest", latestEnvelope.payloadSha256)
                                    )
                                    digestCopied = true
                                    Toast.makeText(context, "SHA-256 digest copied", Toast.LENGTH_SHORT).show()
                                    scope.launch {
                                        delay(1800)
                                        digestCopied = false
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("copy_sha256_button")
                            ) {
                                Icon(
                                    imageVector = if (digestCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                    contentDescription = if (digestCopied) "SHA-256 digest copied" else "Copy SHA-256 digest",
                                    tint = if (digestCopied) StatusActive else NeonGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        OutlinedButton(
                            onClick = { showJsonDialog = true },
                            border = BorderStroke(0.8.dp, PhosphorBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("view_envelope_json_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Code,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Inspect Wire JSON",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bridge_empty_envelope_state"),
                    shape = RoundedCornerShape(10.dp),
                    color = TacticalDarkSurfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(0.8.dp, PhosphorBorderSubtle)
                ) {
                    Text(
                        text = "No telephony observation envelopes published yet. Run an active modem scan to capture live hardware provenance.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                onClick = onTriggerActiveScan,
                enabled = !isScanning,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PhosphorPrimary,
                    contentColor = TacticalDarkBackground
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .testTag("trigger_active_scan_button")
            ) {
                if (isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = TacticalDarkBackground,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Scanning Modem (API 29+)...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(
                        imageVector = Icons.Default.Radar,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Trigger Active Modem Scan", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showJsonDialog && latestEnvelope != null) {
        val wireJson = remember(latestEnvelope.envelopeId, latestEnvelope.payloadSha256) {
            latestEnvelope.toWireJson()
        }
        AlertDialog(
            onDismissRequest = {
                showJsonDialog = false
                jsonCopied = false
            },
            title = {
                Text(
                    text = "Sealed Envelope Wire JSON",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 320.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(TacticalDarkSurfaceVariant)
                        .border(0.8.dp, PhosphorBorderSubtle, RoundedCornerShape(10.dp))
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    Text(
                        text = wireJson,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = TextPrimary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("Envelope JSON", wireJson))
                        jsonCopied = true
                        Toast.makeText(context, "Wire JSON copied", Toast.LENGTH_SHORT).show()
                        scope.launch {
                            delay(1800)
                            jsonCopied = false
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("copy_json_button")
                ) {
                    Text(
                        text = if (jsonCopied) "Copied" else "Copy JSON",
                        color = if (jsonCopied) StatusActive else NeonGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showJsonDialog = false
                        jsonCopied = false
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Close", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun ProvenanceReadinessChips(provenance: TelephonyProvenance) {
    val hwLabel = if (provenance.hasTelephonyHardware) "MODEM HW" else "NO MODEM"
    val locLabel = if (provenance.hasLocationPermission) "FINE LOC" else "NO LOC PERM"
    val gpsLabel = if (provenance.isLocationServicesEnabled) "GPS ON" else "GPS OFF"
    val simLabel = if (provenance.hasPhoneStatePermission) "SIM PERM" else "NO SIM PERM"

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bridge_provenance_chips")
    ) {
        if (maxWidth < 300.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReadinessChip(label = hwLabel, ok = provenance.hasTelephonyHardware)
                    ReadinessChip(label = locLabel, ok = provenance.hasLocationPermission)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReadinessChip(label = gpsLabel, ok = provenance.isLocationServicesEnabled)
                    ReadinessChip(label = simLabel, ok = provenance.hasPhoneStatePermission)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReadinessChip(label = hwLabel, ok = provenance.hasTelephonyHardware)
                ReadinessChip(label = locLabel, ok = provenance.hasLocationPermission)
                ReadinessChip(label = gpsLabel, ok = provenance.isLocationServicesEnabled)
                ReadinessChip(label = simLabel, ok = provenance.hasPhoneStatePermission)
            }
        }
    }
}

@Composable
private fun ReadinessChip(label: String, ok: Boolean) {
    val accent = if (ok) StatusActive else PhosphorAmber
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(0.6.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun BridgeMetricTile(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "$label $value"
        },
        shape = RoundedCornerShape(10.dp),
        color = TacticalDarkSurfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(0.8.dp, PhosphorBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                fontSize = 9.sp,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                color = TextMuted,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
