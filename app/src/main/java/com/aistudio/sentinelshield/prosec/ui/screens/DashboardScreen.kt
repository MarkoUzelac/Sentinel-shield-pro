package com.aistudio.sentinelshield.prosec.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.aistudio.sentinelshield.prosec.model.EvidenceStatus
import com.aistudio.sentinelshield.prosec.model.SentinelSystemState
import com.aistudio.sentinelshield.prosec.model.ThreatClassification
import com.aistudio.sentinelshield.prosec.telemetry.GeospatialEngine
import com.aistudio.sentinelshield.prosec.telemetry.evaluateSignalQuality
import com.aistudio.sentinelshield.prosec.telemetry.getBandDescription
import com.aistudio.sentinelshield.prosec.ui.components.*
import com.aistudio.sentinelshield.prosec.ui.theme.*

@Composable
fun DashboardScreen(
    state: SentinelSystemState,
    onRefresh: () -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onNavigateToTowers: () -> Unit,
    onNavigateToRadar: () -> Unit,
    onNavigateToMap: () -> Unit,
    onNavigateToNetwork: () -> Unit,
    onNavigateToSecurity: () -> Unit,
    onStartRfBandScan: () -> Unit = {},
    onStopRfBandScan: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    var selectedSimIndex by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefresh()
        val hasLocation =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasPhone =
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        if (hasLocation && hasPhone) {
            onStartService()
        }
    }

    val servingCell = state.cellular.servingCell
    val servingEntity = state.cellEntities.firstOrNull { it.registered } ?: state.cellEntities.firstOrNull()
    val subscriptions = state.cellular.subscriptions
    val activeSim = subscriptions.getOrNull(selectedSimIndex.coerceIn(0, (subscriptions.size - 1).coerceAtLeast(0)))

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Command Center Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                ) {
                    Text(
                        text = "PHOSPHOR COMMAND",
                        style = MaterialTheme.typography.headlineMedium,
                        color = PhosphorTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "REAL-TIME CELLULAR & GEOSPATIAL TELEMETRY",
                        style = MaterialTheme.typography.labelSmall,
                        color = PhosphorPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = onRefresh,
                    enabled = !state.isRefreshing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PhosphorSurfaceElevated,
                        contentColor = PhosphorPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("dashboard_refresh_button")
                ) {
                    if (state.isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = PhosphorPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Scan Hardware Telemetry",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (state.isRefreshing) "UPDATING" else "SCAN",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (state.isRefreshing) {
                TacticalLoadingBanner(
                    message = "Polling cellular, GNSS, Wi-Fi, BLE & network subsystems...",
                    modifier = Modifier.testTag("dashboard_loading_banner")
                )
            }

            // Foreground CellTelemetryService Live Control Card
            TacticalCard(
                title = "Telemetry Service",
                icon = Icons.Default.CellTower,
                status = if (state.serviceState.isForegroundRunning) EvidenceStatus.ACTIVE else state.cellular.status,
                action = {
                    Button(
                        onClick = {
                            if (state.serviceState.isForegroundRunning) {
                                onStopService()
                            } else {
                                val needed = mutableListOf<String>()
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                                    needed += Manifest.permission.ACCESS_FINE_LOCATION
                                }
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
                                    needed += Manifest.permission.READ_PHONE_STATE
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    needed += Manifest.permission.POST_NOTIFICATIONS
                                }
                                if (needed.isNotEmpty()) {
                                    permissionLauncher.launch(needed.toTypedArray())
                                } else {
                                    onStartService()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.serviceState.isForegroundRunning) StatusCritical.copy(alpha = 0.2f) else PhosphorPrimary.copy(alpha = 0.2f),
                            contentColor = if (state.serviceState.isForegroundRunning) StatusCritical else PhosphorPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_service_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (state.serviceState.isForegroundRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (state.serviceState.isForegroundRunning) "STOP" else "START LIVE",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            ) {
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
                            text = activeSim?.carrierName ?: "Operator Unidentified",
                            style = MaterialTheme.typography.titleMedium,
                            color = PhosphorTextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(servingCell?.technology ?: "NO RADIO")
                                append(" · ")
                                append(if (state.serviceState.isForegroundRunning) "FGS TELEPHONY CALLBACK ACTIVE" else "ON-DEMAND SNAPSHOT MODE")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.serviceState.isForegroundRunning) PhosphorPrimary else PhosphorTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        SignalStrengthBar(
                            signalDbm = servingCell?.signalDbm,
                            signalLevel = servingCell?.signalLevel
                        )
                        Text(
                            text = evaluateSignalQuality(servingCell?.technology ?: "UNKNOWN", servingCell?.signalDbm),
                            style = MaterialTheme.typography.labelSmall,
                            color = PhosphorSecondaryGreen
                        )
                    }
                }

                if (subscriptions.size > 1) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        subscriptions.forEachIndexed { idx, sub ->
                            FilterChip(
                                selected = selectedSimIndex == idx,
                                onClick = { selectedSimIndex = idx },
                                label = {
                                    Text(
                                        text = "SIM ${sub.simSlotIndex + 1}: ${sub.carrierName ?: "Sub"}",
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                TelemetryRow("Power Profile", state.serviceState.batteryMode, accentColor = PhosphorCyan)
                TelemetryRow("Service Callbacks", state.serviceState.callbackCount.toString())
                TelemetryRow("WorkManager Idle Sync", if (state.serviceState.workManagerScheduled) "SCHEDULED (15m · IDLE)" else "PAUSED")
            }

            // System Integrity Matrix
            TacticalCard(
                title = "Subsystem Integrity Matrix",
                icon = Icons.Default.Security
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DomainStatusPill("Cellular", state.cellular.status, Modifier.weight(1f))
                        DomainStatusPill("GNSS/GPS", state.gps.status, Modifier.weight(1f))
                        DomainStatusPill("Compass", state.compass.status, Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DomainStatusPill("Wi-Fi", state.wifi.status, Modifier.weight(1f))
                        DomainStatusPill("BLE", state.ble.status, Modifier.weight(1f))
                        DomainStatusPill("Network", state.network.status, Modifier.weight(1f))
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

            // Full Live Radio Telemetry Grid (MCC, MNC, CI, eNodeB, NCI, TAC, PCI, EARFCN, RSRP, RSRQ, RSSI, SINR)
            TacticalCard(
                title = "Live Radio Telemetry Matrix",
                icon = Icons.Default.Sensors,
                status = state.cellular.status,
                action = {
                    TextButton(
                        onClick = onNavigateToTowers,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_inspect_towers_button")
                    ) {
                        Text("ALL CELLS (${state.cellEntities.size})", color = PhosphorCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            ) {
                if (servingCell == null) {
                    TacticalEmptyState(
                        title = if (state.cellular.status == EvidenceStatus.UNAVAILABLE) {
                            "Cellular Radio Access Restricted"
                        } else {
                            "Awaiting Serving Cell Telemetry"
                        },
                        description = if (state.cellular.status == EvidenceStatus.UNAVAILABLE) {
                            "Grant ACCESS_FINE_LOCATION and READ_PHONE_STATE permissions to capture live modem cell identity and signal metrics."
                        } else {
                            "No registered serving cell reported by the device modem yet. Tap Scan Radio to re-poll TelephonyManager."
                        },
                        icon = Icons.Default.CellTower,
                        accentColor = if (state.cellular.status == EvidenceStatus.UNAVAILABLE) PhosphorAmber else PhosphorCyan,
                        actionLabel = if (!state.isRefreshing) "SCAN RADIO" else null,
                        actionTestTag = "dashboard_empty_scan_button",
                        onAction = onRefresh,
                        modifier = Modifier.testTag("dashboard_cellular_empty_state")
                    )
                } else {
                    val eNodeB = servingEntity?.eNodeBId ?: GeospatialEngine.computeLteEnodeBId(servingCell.technology, servingCell.cellId)
                    val nrCellId = if (servingCell.technology == "NR") servingCell.cellId else null
                    val lteCellId = if (servingCell.technology != "NR") servingCell.cellId else null
                    val freshnessLabel = state.cellular.freshnessMs?.let { "${it / 1000}s ago" } ?: "UNVERIFIED"
                    val confidence = servingEntity?.confidenceLabel ?: state.cellular.status.name

                    val metrics = listOf(
                        LiveMetricSpec("MCC", servingCell.mcc ?: "N/A", "code", "Mobile Country Code", freshnessLabel, confidence),
                        LiveMetricSpec("MNC", servingCell.mnc ?: "N/A", "code", "Mobile Network Code", freshnessLabel, confidence),
                        LiveMetricSpec("CELL ID", lteCellId?.toString() ?: "N/A", "id", "E-UTRAN / Cell Identity", freshnessLabel, confidence),
                        LiveMetricSpec("eNodeB ID", eNodeB?.toString() ?: "N/A", "id", "LTE Base Station (CI >> 8)", freshnessLabel, confidence),
                        LiveMetricSpec("NR CELL ID", nrCellId?.toString() ?: "N/A", "id", "5G NR Cell Identity (NCI)", freshnessLabel, confidence),
                        LiveMetricSpec("TAC / LAC", servingCell.areaCode?.toString() ?: "N/A", "area", "Tracking / Location Area Code", freshnessLabel, confidence),
                        LiveMetricSpec("PCI", servingCell.pci?.toString() ?: "N/A", "id", "Physical Cell Identifier", freshnessLabel, confidence),
                        LiveMetricSpec("EARFCN / NR", servingCell.channelNumber?.toString() ?: "N/A", "ch", getBandDescription(servingCell.technology, servingCell.channelNumber), freshnessLabel, confidence),
                        LiveMetricSpec("RSRP", servingCell.rsrp?.let { "$it" } ?: "N/A", "dBm", "Reference Signal Received Power", freshnessLabel, confidence),
                        LiveMetricSpec("RSRQ", servingCell.rsrq?.let { "$it" } ?: "N/A", "dB", "Reference Signal Quality", freshnessLabel, confidence),
                        LiveMetricSpec("RSSI", (servingCell.rssi ?: servingCell.signalDbm)?.let { "$it" } ?: "N/A", "dBm", "Received Signal Strength", freshnessLabel, confidence),
                        LiveMetricSpec("SINR", servingCell.sinr?.let { "$it" } ?: "N/A", "dB", "Signal-to-Interference-Noise", freshnessLabel, confidence)
                    )

                    metrics.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { metric ->
                                LiveTelemetryMetricCard(metric, Modifier.weight(1f))
                            }
                        }
                    }

                    EvidenceProvenanceFooter(
                        source = state.cellular.source,
                        capturedAt = state.cellular.capturedAt,
                        provenance = state.cellular.provenance,
                        freshnessMs = state.cellular.freshnessMs
                    )
                }
            }

            // Real-Time Signal Strength Telemetry Chart
            RealTimeSignalChartCard(
                samples = state.signalTimeline,
                isLiveActive = state.serviceState.isForegroundRunning || state.isRefreshing
            )

            // RF Frequency Band & Detected Tower Scanner Service Card
            RfBandScannerCard(
                summary = state.rfBandScan,
                onStartScan = onStartRfBandScan,
                onStopScan = onStopRfBandScan
            )

            // Threat & Anomaly Summary Card
            val anomalyCount = state.threats.count { it.classification == ThreatClassification.POTENTIAL_ANOMALY }
            val verifiedCount = state.threats.count { it.classification == ThreatClassification.VERIFIED }

            TacticalCard(
                title = "Security Assessment",
                icon = Icons.Default.Shield,
                action = {
                    TextButton(
                        onClick = onNavigateToSecurity,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_security_center_button")
                    ) {
                        Text("DETAILS", color = PhosphorCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            ) {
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
                            text = if (anomalyCount > 0) "$anomalyCount UNUSUAL / FLAGGED" else "NORMAL OBSERVATIONS",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (anomalyCount > 0) PhosphorAmber else PhosphorSecondaryGreen,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$verifiedCount verified · ${state.threats.size} evidence checks",
                            style = MaterialTheme.typography.bodySmall,
                            color = PhosphorTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    StatusBadge(status = if (anomalyCount > 0) EvidenceStatus.STALE else EvidenceStatus.ACTIVE)
                }
            }

            // Quick Navigation Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onNavigateToRadar,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("dashboard_action_radar"),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PhosphorPrimary)
                ) {
                    Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("SCANNER", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onNavigateToMap,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("dashboard_action_map"),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PhosphorCyan)
                ) {
                    Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("LIVE MAP", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onNavigateToNetwork,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("dashboard_action_network"),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PhosphorSecondaryGreen)
                ) {
                    Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("SPEED", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private data class LiveMetricSpec(
    val label: String,
    val value: String,
    val unit: String,
    val explanation: String,
    val freshness: String,
    val sourceConfidence: String
)

@Composable
private fun LiveTelemetryMetricCard(
    spec: LiveMetricSpec,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(PhosphorBgSecondary)
            .border(0.5.dp, PhosphorBorder, RoundedCornerShape(6.dp))
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = spec.label, style = MaterialTheme.typography.labelSmall, color = PhosphorCyan)
            Text(text = spec.freshness, fontSize = 8.sp, fontFamily = JetBrainsMonoFontFamily, color = TextMuted)
        }
        Spacer(modifier = Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = spec.value,
                fontSize = 15.sp,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = if (spec.value == "N/A") TextMuted else PhosphorPrimary
            )
            Text(
                text = spec.unit,
                fontSize = 9.sp,
                fontFamily = JetBrainsMonoFontFamily,
                color = PhosphorTextSecondary
            )
        }
        Text(
            text = spec.explanation,
            fontSize = 9.sp,
            color = PhosphorTextSecondary,
            maxLines = 1
        )
        Text(
            text = spec.sourceConfidence,
            fontSize = 8.sp,
            fontFamily = JetBrainsMonoFontFamily,
            color = TextMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun DomainStatusPill(
    label: String,
    status: EvidenceStatus,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(2.dp)) {
        Text(
            text = label.uppercase(),
            fontSize = 9.sp,
            fontFamily = JetBrainsMonoFontFamily,
            color = PhosphorTextSecondary
        )
        Spacer(modifier = Modifier.height(2.dp))
        StatusBadge(status = status)
    }
}
