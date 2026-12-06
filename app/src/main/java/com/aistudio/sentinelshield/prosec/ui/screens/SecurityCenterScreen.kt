package com.aistudio.sentinelshield.prosec.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.sentinelshield.prosec.model.EvidenceStatus
import com.aistudio.sentinelshield.prosec.model.SentinelSystemState
import com.aistudio.sentinelshield.prosec.model.ThreatClassification
import com.aistudio.sentinelshield.prosec.ui.components.*
import com.aistudio.sentinelshield.prosec.ui.theme.*

@Composable
fun SecurityCenterScreen(
    state: SentinelSystemState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        Text(
                            text = "SECURITY CENTER",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "EVIDENCE-BASED THREAT & ANOMALY ASSESSMENT",
                            style = MaterialTheme.typography.bodySmall,
                            color = NeonCyan,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("security_refresh_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Security Findings", tint = NeonGreen)
                    }
                }
            }

            if (state.isRefreshing) {
                item {
                    TacticalLoadingBanner(
                        message = "Auditing multi-domain RF & transport evidence...",
                        modifier = Modifier.testTag("security_loading_state")
                    )
                }
            }

            // Threat & Anomaly Findings Section
            item {
                Text(
                    text = "THREAT CORRELATION FINDINGS (${state.threats.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }

            if (state.threats.isEmpty()) {
                item {
                    TacticalEmptyState(
                        title = if (state.isRefreshing) "Evaluating Security Posture..." else "No Threat Findings Recorded",
                        description = "Run a security scan to evaluate cellular downgrade indicators, GNSS integrity, and transport posture.",
                        icon = Icons.Default.Shield,
                        modifier = Modifier.testTag("security_empty_state"),
                        actionLabel = if (!state.isRefreshing) "RUN SECURITY SCAN" else null,
                        actionTestTag = "security_empty_scan_button",
                        onAction = if (!state.isRefreshing) onRefresh else null
                    )
                }
            } else {
                items(state.threats) { finding ->
                    val (badgeColor, classificationLabel) = when (finding.classification) {
                        ThreatClassification.VERIFIED -> Pair(NeonGreen, "VERIFIED")
                        ThreatClassification.POTENTIAL_ANOMALY -> Pair(StatusCritical, "POTENTIAL ANOMALY")
                        ThreatClassification.NO_DETECTED_ANOMALY -> Pair(StatusActive, "NO ANOMALY")
                        ThreatClassification.INSUFFICIENT_EVIDENCE -> Pair(StatusStale, "INSUFFICIENT EVIDENCE")
                        ThreatClassification.UNAVAILABLE -> Pair(StatusUnavailable, "UNAVAILABLE")
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, badgeColor.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
                        colors = CardDefaults.cardColors(containerColor = TacticalDarkCard)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = when (finding.classification) {
                                            ThreatClassification.POTENTIAL_ANOMALY -> Icons.Default.Warning
                                            ThreatClassification.VERIFIED -> Icons.Default.CheckCircle
                                            else -> Icons.Default.Info
                                        },
                                        contentDescription = null,
                                        tint = badgeColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = finding.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(badgeColor.copy(alpha = 0.15f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = classificationLabel,
                                        color = badgeColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = finding.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )

                            Spacer(modifier = Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(TacticalDarkBackground.copy(alpha = 0.6f))
                                    .border(0.5.dp, TacticalDarkCardBorder, RoundedCornerShape(4.dp))
                                    .padding(8.dp)
                            ) {
                                Column {
                                    Text(
                                        text = "SUPPORTING EVIDENCE:",
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = TextMuted
                                    )
                                    Text(
                                        text = finding.evidenceDetails,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = TextTerminalCyan
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "PROVENANCE: ${finding.provenance}",
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                )
                                Text(
                                    text = finding.timestamp,
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextMuted,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Provenance & Evidence Audit Trail Section
            item {
                Text(
                    text = "EVIDENCE PROVENANCE AUDIT LOG",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }

            item {
                TacticalCard(
                    title = "Hardware Telemetry Subsystems",
                    icon = Icons.Default.HistoryEdu
                ) {
                    AuditLogItem("Cellular Radio Subsystem", state.cellular.source, state.cellular.status, state.cellular.provenance, state.cellular.freshnessMs)
                    AuditLogItem("GNSS / Location Subsystem", state.gps.source, state.gps.status, state.gps.provenance, state.gps.freshnessMs)
                    AuditLogItem("Wi-Fi Adapter", state.wifi.source, state.wifi.status, state.wifi.provenance, state.wifi.freshnessMs)
                    AuditLogItem("Bluetooth / BLE Scanner", state.ble.source, state.ble.status, state.ble.provenance, state.ble.freshnessMs)
                    AuditLogItem("Network Capabilities", state.network.source, state.network.status, state.network.provenance, state.network.freshnessMs)
                    AuditLogItem("VPN Tunnel Transport", state.vpn.source, state.vpn.status, state.vpn.provenance, state.vpn.freshnessMs)
                }
            }
        }
    }
}

@Composable
private fun AuditLogItem(
    domain: String,
    source: String,
    status: EvidenceStatus,
    provenance: String,
    freshnessMs: Long?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .border(0.5.dp, TacticalDarkCardBorder, RoundedCornerShape(4.dp))
            .background(TacticalDarkBackground.copy(alpha = 0.3f))
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = domain,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            StatusBadge(status = status)
        }
        Text(
            text = "Source: $source",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Provenance: $provenance",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Text(
                text = "TTL: ${freshnessMs?.let { "${it}ms" } ?: "UNAVAILABLE"}",
                style = MaterialTheme.typography.labelSmall,
                color = if (freshnessMs != null && freshnessMs > 300_000) StatusStale else NeonGreen,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
