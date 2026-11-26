package com.example.ui.screens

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CellEvidence
import com.example.model.EvidenceStatus
import com.example.model.SentinelSystemState
import com.example.telemetry.evaluateSignalQuality
import com.example.telemetry.getBandDescription
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun CellTowersScreen(
    state: SentinelSystemState,
    selectedCell: CellEvidence?,
    onSelectCell: (CellEvidence?) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val servingCell = state.cellular.servingCell
    val neighborCells = state.cellular.neighborCells

    LazyColumn(
        modifier = modifier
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
                Column {
                    Text(
                        text = "CELL TOWER INTELLIGENCE",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "TOTAL OBSERVED: ${state.cellular.cells.size} (1 SERVING, ${neighborCells.size} NEIGHBORS)",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeonCyan
                    )
                }

                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("towers_refresh_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = NeonGreen)
                }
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
                            Column {
                                Text(
                                    text = sub.carrierName ?: "Carrier Unspecified",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Slot ${sub.simSlotIndex} · SubID ${sub.subscriptionId} · ISO ${sub.countryIso ?: "--"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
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
                        IconButton(onClick = {
                            val info = "Tech: ${servingCell.technology}, MCC: ${servingCell.mcc}, MNC: ${servingCell.mnc}, CI: ${servingCell.cellId}, TAC: ${servingCell.areaCode}, PCI: ${servingCell.pci}, Signal: ${servingCell.signalDbm}dBm"
                            copyToClipboard(context, "Serving Cell Telemetry", info)
                        }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = NeonCyan, modifier = Modifier.size(18.dp))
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
                                text = "${servingCell.technology} (MCC ${servingCell.mcc ?: "---"} / MNC ${servingCell.mnc ?: "--"})",
                                style = MaterialTheme.typography.titleMedium,
                                color = NeonGreen,
                                fontWeight = FontWeight.Bold
                            )
                            servingCell.channelNumber?.let {
                                Text(
                                    text = getBandDescription(servingCell.technology, it),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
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
                TacticalCard(
                    title = "Serving Cell",
                    icon = Icons.Default.CellTower,
                    status = state.cellular.status
                ) {
                    Text(
                        text = if (state.cellular.status == EvidenceStatus.UNAVAILABLE) {
                            "Cellular access unavailable. Ensure runtime permissions (ACCESS_FINE_LOCATION and READ_PHONE_STATE) are granted."
                        } else {
                            "No registered serving cell currently detected by the radio subsystem."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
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
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(TacticalDarkCard)
                        .border(1.dp, TacticalDarkCardBorder, RoundedCornerShape(8.dp))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No neighboring cell towers currently reported by device modem.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }
            }
        } else {
            itemsIndexed(neighborCells) { index, cell ->
                val isSelected = selectedCell == cell
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) NeonCyan else TacticalDarkCardBorder,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelectCell(if (isSelected) null else cell) },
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                    fontWeight = FontWeight.Bold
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
                                color = TextSecondary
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
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
}
