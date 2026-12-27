package com.uzylabs.sentinelshield.prosec.ui.screens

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.SentinelSystemState
import com.uzylabs.sentinelshield.prosec.telemetry.evaluateSignalQuality
import com.uzylabs.sentinelshield.prosec.telemetry.getBandDescription
import com.uzylabs.sentinelshield.prosec.ui.components.*
import com.uzylabs.sentinelshield.prosec.ui.theme.*

@Composable
fun SignalIntelScreen(
    state: SentinelSystemState,
    onRefresh: () -> Unit,
    onStartRfBandScan: () -> Unit = {},
    onStopRfBandScan: () -> Unit = {},
    bridgeMetrics: com.uzylabs.sentinelshield.prosec.telemetry.TelephonyBridgeMetrics = com.uzylabs.sentinelshield.prosec.telemetry.TelephonyBridgeMetrics(),
    latestEnvelope: com.uzylabs.sentinelshield.prosec.telemetry.TelephonyObservationEnvelope? = null,
    isBridgeScanning: Boolean = false,
    onTriggerActiveScan: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val servingCell = state.cellular.servingCell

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
            // Header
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
                        text = "SIGNAL INTELLIGENCE",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "DEEP RF SPECTRUM & PHYSICAL LAYER TELEMETRY",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeonCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("signal_intel_refresh_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Signal Telemetry", tint = NeonGreen)
                }
            }

            if (state.isRefreshing && servingCell == null) {
                TacticalLoadingBanner(
                    message = "Sampling RF physical layer (RSRP, RSRQ, SINR, RSSI)...",
                    modifier = Modifier.testTag("signal_intel_loading_state")
                )
            }

            if (servingCell == null) {
                TacticalEmptyState(
                    title = if (state.cellular.status == EvidenceStatus.UNAVAILABLE) "RF Physical Layer Unavailable" else "No Active Serving Radio",
                    description = if (state.cellular.status == EvidenceStatus.UNAVAILABLE) {
                        when (state.cellular.provenance) {
                            "telephony_hardware_unsupported" -> "Cellular radio hardware is unsupported on this device."
                            "no_cells_in_range" -> "No cellular signal observed by the modem."
                            else -> "Cellular CellInfo measurements require ACCESS_FINE_LOCATION permission and Location Services."
                        }
                    } else {
                        "No serving cell currently broadcasting physical layer telemetry to the modem."
                    },
                    icon = Icons.Default.SignalCellularAlt,
                    accentColor = if (state.cellular.status == EvidenceStatus.UNAVAILABLE) PhosphorAmber else NeonCyan,
                    actionLabel = if (!state.isRefreshing) "SCAN SIGNAL" else null,
                    actionTestTag = "signal_intel_empty_scan_button",
                    onAction = onRefresh,
                    modifier = Modifier.testTag("signal_intel_empty_state")
                )

                RealTimeSignalChartCard(
                    samples = state.signalTimeline,
                    isLiveActive = state.serviceState.isForegroundRunning || state.isRefreshing
                )

                BridgeIntegrityCard(
                    metrics = bridgeMetrics,
                    latestEnvelope = latestEnvelope,
                    onTriggerActiveScan = onTriggerActiveScan,
                    isScanning = isBridgeScanning
                )

                RfBandScannerCard(
                    summary = state.rfBandScan,
                    onStartScan = onStartRfBandScan,
                    onStopScan = onStopRfBandScan
                )
            } else {
                // Signal Power & Quality Metrics
                TacticalCard(
                    title = "RF Power & Quality Gauges",
                    icon = Icons.Default.Sensors,
                    status = EvidenceStatus.ACTIVE
                ) {
                    // Signal dBm & Level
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
                                text = evaluateSignalQuality(servingCell.technology, servingCell.signalDbm),
                                style = MaterialTheme.typography.headlineMedium,
                                color = NeonGreen,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Composite Signal Evaluation",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = servingCell.signalDbm?.let { "$it dBm" } ?: "UNAVAILABLE",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextTerminalGreen,
                                fontWeight = FontWeight.Bold
                            )
                            SignalStrengthBar(signalDbm = servingCell.signalDbm, signalLevel = servingCell.signalLevel)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = TacticalDarkCardBorder)
                    Spacer(modifier = Modifier.height(10.dp))

                    // Detailed metrics
                    SignalMetricRow(
                        label = "RSRP (Reference Signal Received Power)",
                        value = servingCell.rsrp?.let { "$it dBm" } ?: "UNAVAILABLE",
                        hint = "Optimal: > -80 dBm, Usable: > -105 dBm",
                        progress = servingCell.rsrp?.let { (it + 140f) / 100f }
                    )

                    SignalMetricRow(
                        label = "RSRQ (Reference Signal Received Quality)",
                        value = servingCell.rsrq?.let { "$it dB" } ?: "UNAVAILABLE",
                        hint = "Optimal: > -10 dB, Usable: > -15 dB",
                        progress = servingCell.rsrq?.let { (it + 20f) / 17f }
                    )

                    SignalMetricRow(
                        label = "SINR (Signal to Interference-plus-Noise)",
                        value = servingCell.sinr?.let { "$it dB" } ?: "UNAVAILABLE",
                        hint = "Optimal: > 13 dB, Fair: 0 to 12 dB",
                        progress = servingCell.sinr?.let { (it + 10f) / 40f }
                    )

                    SignalMetricRow(
                        label = "RSSI (Received Signal Strength Indicator)",
                        value = servingCell.rssi?.let { "$it dBm" } ?: "UNAVAILABLE",
                        hint = "Total wideband received power",
                        progress = servingCell.rssi?.let { (it + 110f) / 60f }
                    )
                }

                // Real-Time Signal Strength Telemetry Chart
                RealTimeSignalChartCard(
                    samples = state.signalTimeline,
                    isLiveActive = state.serviceState.isForegroundRunning || state.isRefreshing
                )

                // Secure Telephony Bridge Integrity Card
                BridgeIntegrityCard(
                    metrics = bridgeMetrics,
                    latestEnvelope = latestEnvelope,
                    onTriggerActiveScan = onTriggerActiveScan,
                    isScanning = isBridgeScanning
                )

                // Local RF Frequency Bands & Detected Tower Count
                RfBandScannerCard(
                    summary = state.rfBandScan,
                    onStartScan = onStartRfBandScan,
                    onStopScan = onStopRfBandScan
                )

                // Frequency Band & Channel Details
                TacticalCard(
                    title = "Channel & Spectrum Allocation",
                    icon = Icons.Default.Tune
                ) {
                    servingCell.channelNumber?.let { channel ->
                        TelemetryRow("Radio Channel (EARFCN/NRARFCN)", channel.toString())
                        TelemetryRow("Frequency Band Designation", getBandDescription(servingCell.technology, channel))
                    }
                    servingCell.bandwidthKhz?.let {
                        TelemetryRow("Channel Bandwidth", "${it / 1000} MHz (${it} kHz)")
                    }
                    TelemetryRow("Radio Technology Generation", servingCell.technology)
                    TelemetryRow("Serving State", if (servingCell.registered) "REGISTERED (Serving Traffic)" else "UNREGISTERED")

                    EvidenceProvenanceFooter(
                        source = state.cellular.source,
                        capturedAt = state.cellular.capturedAt,
                        provenance = state.cellular.provenance,
                        freshnessMs = state.cellular.freshnessMs
                    )
                }

                // SIM Card & Operator Telemetry
                TacticalCard(
                    title = "SIM & Subscription Intelligence",
                    icon = Icons.Default.SimCard
                ) {
                    if (state.cellular.subscriptions.isEmpty()) {
                        Text("No active cellular subscription or SIM card detected.", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                    } else {
                        state.cellular.subscriptions.forEach { sub ->
                            SubscriptionMetadataChips(subscription = sub)
                            Spacer(modifier = Modifier.height(4.dp))
                            TelemetryRow("Carrier Name", sub.carrierName ?: "UNAVAILABLE")
                            TelemetryRow("Display Name", sub.displayName ?: "UNAVAILABLE")
                            TelemetryRow("SIM Hardware Slot", "Slot ${sub.simSlotIndex} (${if (sub.isEmbedded) "eSIM" else "Physical SIM"})")
                            TelemetryRow("Subscription ID", sub.subscriptionId.toString())
                            val plmn = listOfNotNull(sub.mcc, sub.mnc).joinToString("-").ifBlank { "UNAVAILABLE" }
                            TelemetryRow("PLMN (MCC-MNC)", plmn)
                            TelemetryRow("Country ISO", sub.countryIso ?: "UNAVAILABLE")
                            TelemetryRow("Roaming Flag", if (sub.isNetworkRoaming) "ROAMING ACTIVE" else "HOME NETWORK")
                            TelemetryRow("Source Provenance", sub.provenance)
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalMetricRow(
    label: String,
    value: String,
    hint: String,
    progress: Float? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                    .padding(end = 8.dp)
            )
            Text(text = value, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
        }
        if (progress != null) {
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = NeonCyan,
                trackColor = TacticalDarkSurfaceVariant
            )
        }
        Text(text = hint, style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.padding(top = 2.dp))
    }
}
