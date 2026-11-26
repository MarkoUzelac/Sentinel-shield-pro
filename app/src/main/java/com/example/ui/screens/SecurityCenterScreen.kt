package com.example.ui.screens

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EvidenceStatus
import com.example.model.SentinelSystemState
import com.example.model.ThreatClassification
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun SecurityCenterScreen(
    state: SentinelSystemState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "SECURITY CENTER",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "EVIDENCE-BASED THREAT & ANOMALY ASSESSMENT",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeonCyan
                    )
                }

                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("security_refresh_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = NeonGreen)
                }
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
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                                color = TextPrimary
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
                                fontFamily = FontFamily.Monospace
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
                            color = TextMuted
                        )
                        Text(
                            text = finding.timestamp,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TextMuted
                        )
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
            Text(text = domain, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
            StatusBadge(status = status)
        }
        Text(text = "Source: $source", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = "Provenance: $provenance", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text(
                text = "TTL: ${freshnessMs?.let { "${it}ms" } ?: "UNAVAILABLE"}",
                style = MaterialTheme.typography.labelSmall,
                color = if (freshnessMs != null && freshnessMs > 300_000) StatusStale else NeonGreen
            )
        }
    }
}
