package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EvidenceStatus
import com.example.model.SentinelSystemState
import com.example.model.ThreatClassification
import com.example.telemetry.evaluateSignalQuality
import com.example.telemetry.getBandDescription
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun DashboardScreen(
    state: SentinelSystemState,
    onRefresh: () -> Unit,
    onNavigateToTowers: () -> Unit,
    onNavigateToRadar: () -> Unit,
    onNavigateToNetwork: () -> Unit,
    onNavigateToSecurity: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "SENTINEL SHIELD PRO",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "EVIDENCE-FIRST NATIVE INTELLIGENCE",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonCyan
                )
            }

            Button(
                onClick = onRefresh,
                enabled = !state.isRefreshing,
                colors = ButtonDefaults.buttonColors(
                    containerColor = TacticalDarkSurfaceVariant,
                    contentColor = NeonCyan
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("dashboard_refresh_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh Telemetry",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (state.isRefreshing) "UPDATING…" else "SCAN",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // System Telemetry Matrix (6 key domains)
        TacticalCard(
            title = "Telemetry Integrity Matrix",
            icon = Icons.Default.Security
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DomainStatusPill("Cellular", state.cellular.status, Modifier.weight(1f))
                    DomainStatusPill("GNSS/GPS", state.gps.status, Modifier.weight(1f))
                    DomainStatusPill("Wi-Fi", state.wifi.status, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DomainStatusPill("BLE", state.ble.status, Modifier.weight(1f))
                    DomainStatusPill("Network", state.network.status, Modifier.weight(1f))
                    DomainStatusPill("VPN", state.vpn.status, Modifier.weight(1f))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            EvidenceProvenanceFooter(
                source = "Native Android Subsystems",
                capturedAt = state.lastTelemetryUpdate ?: "UNAVAILABLE",
                provenance = "multi_domain_evidence_aggregator",
                freshnessMs = state.cellular.freshnessMs
            )
        }

        // Primary Serving Cell Card
        val servingCell = state.cellular.servingCell
        TacticalCard(
            title = "Serving Cell Telemetry",
            icon = Icons.Default.CellTower,
            status = state.cellular.status,
            action = {
                TextButton(
                    onClick = onNavigateToTowers,
                    contentPadding = PaddingValues(4.dp),
                    modifier = Modifier.testTag("dashboard_inspect_towers_button")
                ) {
                    Text("INSPECT", color = NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        ) {
            if (servingCell != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "${servingCell.technology} ${servingCell.mcc ?: "---"}-${servingCell.mnc ?: "--"}",
                            style = MaterialTheme.typography.titleMedium,
                            color = NeonGreen,
                            fontWeight = FontWeight.Bold
                        )
                        val subName = state.cellular.subscriptions.firstOrNull()?.carrierName
                        Text(
                            text = subName ?: "Operator Unidentified",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        SignalStrengthBar(
                            signalDbm = servingCell.signalDbm,
                            signalLevel = servingCell.signalLevel
                        )
                        Text(
                            text = servingCell.signalDbm?.let { "$it dBm" } ?: "UNAVAILABLE",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTerminalGreen
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = TacticalDarkCardBorder)
                Spacer(modifier = Modifier.height(10.dp))

                TelemetryRow("Cell ID (CI/NCI)", servingCell.cellId?.toString() ?: "UNAVAILABLE")
                TelemetryRow("Tracking / Location Area", servingCell.areaCode?.toString() ?: "UNAVAILABLE")
                TelemetryRow("Physical Cell ID (PCI)", servingCell.pci?.toString() ?: "UNAVAILABLE")
                servingCell.channelNumber?.let {
                    TelemetryRow("Frequency Band", getBandDescription(servingCell.technology, it))
                }
                TelemetryRow("Signal Quality", evaluateSignalQuality(servingCell.technology, servingCell.signalDbm))

                EvidenceProvenanceFooter(
                    source = state.cellular.source,
                    capturedAt = state.cellular.capturedAt,
                    provenance = state.cellular.provenance,
                    freshnessMs = state.cellular.freshnessMs
                )
            } else {
                Text(
                    text = if (state.cellular.status == EvidenceStatus.UNAVAILABLE) {
                        "Cellular radio access requires ACCESS_FINE_LOCATION and READ_PHONE_STATE permissions."
                    } else {
                        "No serving cell currently reported by device modem."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        // Threat & Anomaly Summary Card
        val anomalyCount = state.threats.count { it.classification == ThreatClassification.POTENTIAL_ANOMALY }
        val verifiedCount = state.threats.count { it.classification == ThreatClassification.VERIFIED }

        TacticalCard(
            title = "Threat Anomaly Monitor",
            icon = Icons.Default.Shield,
            action = {
                TextButton(
                    onClick = onNavigateToSecurity,
                    contentPadding = PaddingValues(4.dp),
                    modifier = Modifier.testTag("dashboard_security_center_button")
                ) {
                    Text("CENTER", color = NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (anomalyCount > 0) "$anomalyCount ANOMALIES FLAGGED" else "NO ANOMALIES DETECTED",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (anomalyCount > 0) StatusCritical else NeonGreen,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$verifiedCount verified indicators · ${state.threats.size} evaluations",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                StatusBadge(
                    status = if (anomalyCount > 0) EvidenceStatus.ERROR else EvidenceStatus.ACTIVE
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            state.threats.take(2).forEach { finding ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (finding.classification == ThreatClassification.POTENTIAL_ANOMALY) Icons.Default.Warning else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (finding.classification == ThreatClassification.POTENTIAL_ANOMALY) StatusCritical else NeonGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = finding.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                        Text(
                            text = finding.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Quick Tactical Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onNavigateToRadar,
                modifier = Modifier
                    .weight(1f)
                    .testTag("dashboard_action_radar"),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan)
            ) {
                Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("RADAR", fontSize = 12.sp)
            }

            OutlinedButton(
                onClick = onNavigateToNetwork,
                modifier = Modifier
                    .weight(1f)
                    .testTag("dashboard_action_network"),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonGreen)
            ) {
                Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("SPEED", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun DomainStatusPill(
    label: String,
    status: EvidenceStatus,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .padding(2.dp)
    ) {
        Text(
            text = label.uppercase(),
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.height(2.dp))
        StatusBadge(status = status)
    }
}
