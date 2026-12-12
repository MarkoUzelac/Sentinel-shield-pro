package com.uzylabs.sentinelshield.prosec.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uzylabs.sentinelshield.prosec.model.CellEvidence
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.SentinelSystemState
import com.uzylabs.sentinelshield.prosec.telemetry.evaluateSignalQuality
import com.uzylabs.sentinelshield.prosec.telemetry.getBandDescription
import com.uzylabs.sentinelshield.prosec.ui.components.*
import com.uzylabs.sentinelshield.prosec.ui.theme.*

@Composable
fun CellTowersScreen(
    state: SentinelSystemState,
    selectedCell: CellEvidence?,
    onSelectCell: (CellEvidence?) -> Unit,
    onRefresh: () -> Unit,
    onStartRfBandScan: () -> Unit = {},
    onStopRfBandScan: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val servingCell = state.cellular.servingCell
    val neighborCells = state.cellular.neighborCells

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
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
                            text = "CELL TOWER INTELLIGENCE",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "TOWERS: ${state.rfBandScan.detectedTowerCount} · CELLS: ${state.cellular.cells.size} (${if (servingCell != null) 1 else 0} SERVING, ${neighborCells.size} NEIGHBORS)",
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
                            .testTag("towers_refresh_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Cell Towers", tint = NeonGreen)
                    }
                }
            }

            if (state.isRefreshing && servingCell == null) {
                item {
                    TacticalLoadingBanner(
                        message = "Querying modem serving & neighboring cell towers...",
                        modifier = Modifier.testTag("towers_loading_state")
                    )
                }
            }

            // Active SIM / Subscriptions Card
            if (state.cellular.subscriptions.isNotEmpty()) {
                item {
                    TacticalCard(
                        title = "Active Subscriptions (${state.cellular.subscriptions.size})",
                        icon = Icons.Default.SimCard
                    ) {
                        state.cellular.subscriptions.forEach { sub ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    Text(
                                        text = sub.carrierName ?: "Carrier Unspecified",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Slot ${sub.simSlotIndex} · SubID ${sub.subscriptionId} · ISO ${sub.countryIso ?: "--"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (sub.isNetworkRoaming) {
                                    StatusBadge(status = EvidenceStatus.STALE)
                                }
                            }
                        }
                    }
                }
            }

            // Primary Serving Cell Card
            item {
                if (servingCell != null) {
                    TacticalCard(
                        title = "Primary Serving Cell (Registered)",
                        icon = Icons.Default.CellTower,
                        status = EvidenceStatus.ACTIVE,
                        action = {
                            IconButton(
                                onClick = {
                                    val info = "Tech: ${servingCell.technology}, MCC: ${servingCell.mcc}, MNC: ${servingCell.mnc}, CI: ${servingCell.cellId}, TAC: ${servingCell.areaCode}, PCI: ${servingCell.pci}, Signal: ${servingCell.signalDbm}dBm"
                                    copyToClipboard(context, "Serving Cell Telemetry", info)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("towers_copy_serving_button")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy Serving Cell Telemetry", tint = NeonCyan, modifier = Modifier.size(18.dp))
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
                                    text = "${servingCell.technology} (MCC ${servingCell.mcc ?: "---"} / MNC ${servingCell.mnc ?: "--"})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = NeonGreen,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                servingCell.channelNumber?.let {
                                    Text(
                                        text = getBandDescription(servingCell.technology, it),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                SignalStrengthBar(signalDbm = servingCell.signalDbm, signalLevel = servingCell.signalLevel)
                                Text(
                                    text = servingCell.signalDbm?.let { "$it dBm" } ?: "UNAVAILABLE",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextTerminalGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = TacticalDarkCardBorder)
                        Spacer(modifier = Modifier.height(8.dp))

                        TelemetryRow("Cell ID (CI / NCI)", servingCell.cellId?.toString() ?: "UNAVAILABLE")
                        TelemetryRow("Tracking / Location Area (TAC/LAC)", servingCell.areaCode?.toString() ?: "UNAVAILABLE")
                        TelemetryRow("Physical Cell ID (PCI / PSC)", servingCell.pci?.toString() ?: "UNAVAILABLE")
                        servingCell.rsrp?.let { TelemetryRow("RSRP (Reference Signal Power)", "$it dBm") }
                        servingCell.rsrq?.let { TelemetryRow("RSRQ (Reference Signal Quality)", "$it dB") }
                        servingCell.sinr?.let { TelemetryRow("SINR (Signal-to-Interference-Noise)", "$it dB") }
                        servingCell.rssi?.let { TelemetryRow("RSSI (Received Signal Strength)", "$it dBm") }
                        servingCell.bandwidthKhz?.let { TelemetryRow("Channel Bandwidth", "${it / 1000} MHz") }
                        TelemetryRow("Signal Evaluation", evaluateSignalQuality(servingCell.technology, servingCell.signalDbm))

                        EvidenceProvenanceFooter(
                            source = state.cellular.source,
                            capturedAt = state.cellular.capturedAt,
                            provenance = state.cellular.provenance,
                            freshnessMs = state.cellular.freshnessMs
                        )
                    }
                } else {
                    TacticalEmptyState(
                        title = when {
                            state.cellular.provenance == "telephony_radio_access_unsupported" -> "Cellular Radio Hardware Unsupported"
                            state.cellular.status == EvidenceStatus.UNAVAILABLE -> "Cellular Access Unavailable"
                            else -> "No Serving Cell Detected"
                        },
                        description = when {
                            state.cellular.provenance == "telephony_radio_access_unsupported" ->
                                "This device does not expose FEATURE_TELEPHONY_RADIO_ACCESS. Android cannot provide cellular CellInfo on this hardware."
                            state.cellular.status == EvidenceStatus.UNAVAILABLE ->
                                "Grant ACCESS_FINE_LOCATION and enable Android Location Services. READ_PHONE_STATE is optional for SIM/subscription metadata."
                            else ->
                                "No registered serving cell currently detected by the radio subsystem."
                        },
                        icon = Icons.Default.CellTower,
                        accentColor = if (state.cellular.status == EvidenceStatus.UNAVAILABLE) PhosphorAmber else NeonCyan,
                        actionLabel = if (!state.isRefreshing) "SCAN TOWERS" else null,
                        actionTestTag = "towers_empty_scan_button",
                        onAction = onRefresh,
                        modifier = Modifier.testTag("towers_empty_state")
                    )
                }
            }

            // Neighboring Cells Header
            item {
                Text(
                    text = "NEIGHBORING OBSERVED CELLS (${neighborCells.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            // Neighboring Cells List
            if (neighborCells.isEmpty()) {
                item {
                    TacticalEmptyState(
                        title = "No Neighboring Cell Towers",
                        description = "No neighboring cell towers currently reported by the device modem.",
                        icon = Icons.Default.Sensors,
                        accentColor = TextMuted
                    )
                }
            } else {
                itemsIndexed(neighborCells) { index, cell ->
                    val isSelected = selectedCell == cell
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) NeonCyan else TacticalDarkCardBorder,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable(onClickLabel = "Inspect neighbor tower #${index + 1}") {
                                onSelectCell(if (isSelected) null else cell)
                            },
                        colors = CardDefaults.cardColors(containerColor = TacticalDarkCard)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    Text(
                                        text = "#${index + 1}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NeonCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${cell.technology} (MCC ${cell.mcc ?: "---"} / MNC ${cell.mnc ?: "--"})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Text(
                                    text = cell.signalDbm?.let { "$it dBm" } ?: "UNAVAILABLE",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextTerminalCyan,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "CI: ${cell.cellId ?: "N/A"} · PCI: ${cell.pci ?: "N/A"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                cell.channelNumber?.let {
                                    Text(
                                        text = "EARFCN/ARFCN: $it",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Local RF Frequency Band & Detected Tower Scanner Card
            item {
                RfBandScannerCard(
                    summary = state.rfBandScan,
                    onStartScan = onStartRfBandScan,
                    onStopScan = onStopRfBandScan
                )
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
}
