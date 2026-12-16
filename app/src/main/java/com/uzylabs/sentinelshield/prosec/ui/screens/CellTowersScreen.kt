package com.uzylabs.sentinelshield.prosec.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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

    val infiniteTransition = rememberInfiniteTransition(label = "CellTowerPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "TowerPulseAlpha"
    )
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.32f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "TowerPulseScale"
    )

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
                            color = PhosphorTextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (servingCell != null) {
                                PulsingBeaconDot(
                                    color = PhosphorPrimary,
                                    pulseAlpha = pulseAlpha,
                                    pulseScale = pulseScale
                                )
                            }
                            Text(
                                text = "TOWERS: ${state.rfBandScan.detectedTowerCount} · CELLS: ${state.cellular.cells.size} (${if (servingCell != null) 1 else 0} SERVING, ${neighborCells.size} NEIGHBORS)",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = PhosphorCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .background(PhosphorSurfaceElevated, CircleShape)
                            .border(0.8.dp, PhosphorBorder, CircleShape)
                            .testTag("towers_refresh_button")
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Refresh Cell Towers",
                            tint = PhosphorPrimary,
                            modifier = Modifier.size(20.dp)
                        )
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
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.cellular.subscriptions.forEach { sub ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(PhosphorSurfaceElevated.copy(alpha = 0.72f))
                                        .border(0.8.dp, PhosphorBorderSubtle, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                            color = PhosphorTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Slot ${sub.simSlotIndex} · SubID ${sub.subscriptionId} · ISO ${sub.countryIso ?: "--"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = PhosphorTextSecondary,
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
            }

            // Primary Serving Cell Card
            item {
                if (servingCell != null) {
                    TacticalCard(
                        title = "Primary Serving Cell",
                        subtitle = "Registered Base Station Telemetry",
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
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "Copy Serving Cell Telemetry",
                                    tint = PhosphorCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    ) {
                        // Highlighted Hero Banner with Pulsing Link Indicator
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            PhosphorPrimary.copy(alpha = 0.12f),
                                            PhosphorSurfaceElevated
                                        )
                                    )
                                )
                                .border(
                                    width = 1.dp,
                                    color = PhosphorPrimary.copy(alpha = 0.32f + (pulseAlpha * 0.25f)),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PulsingBeaconDot(
                                        color = PhosphorPrimary,
                                        pulseAlpha = pulseAlpha,
                                        pulseScale = pulseScale
                                    )
                                    Text(
                                        text = "${servingCell.technology} · MCC ${servingCell.mcc ?: "---"} / MNC ${servingCell.mnc ?: "--"}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = PhosphorPrimary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                servingCell.channelNumber?.let {
                                    Text(
                                        text = getBandDescription(servingCell.technology, it),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = PhosphorTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                SignalStrengthBar(signalDbm = servingCell.signalDbm, signalLevel = servingCell.signalLevel)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = servingCell.signalDbm?.let { "$it dBm" } ?: "UNAVAILABLE",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = PhosphorPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Elevated KPI Summary Grid
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TowerMetricTile(
                                label = "CELL ID",
                                value = servingCell.cellId?.toString() ?: "N/A",
                                accent = PhosphorCyan,
                                modifier = Modifier.weight(1f)
                            )
                            TowerMetricTile(
                                label = "TAC / LAC",
                                value = servingCell.areaCode?.toString() ?: "N/A",
                                accent = PhosphorTextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            TowerMetricTile(
                                label = "PCI / PSC",
                                value = servingCell.pci?.toString() ?: "N/A",
                                accent = PhosphorSecondaryGreen,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(PhosphorBgSecondary.copy(alpha = 0.72f))
                                .border(0.8.dp, PhosphorBorderSubtle, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            servingCell.rsrp?.let { TelemetryRow("RSRP (Reference Power)", "$it dBm") }
                            servingCell.rsrq?.let { TelemetryRow("RSRQ (Signal Quality)", "$it dB") }
                            servingCell.sinr?.let { TelemetryRow("SINR (Interference Ratio)", "$it dB") }
                            servingCell.rssi?.let { TelemetryRow("RSSI (Received Strength)", "$it dBm") }
                            servingCell.bandwidthKhz?.let { TelemetryRow("Channel Bandwidth", "${it / 1000} MHz") }
                            TelemetryRow(
                                "Signal Evaluation",
                                evaluateSignalQuality(servingCell.technology, servingCell.signalDbm),
                                accentColor = PhosphorSecondaryGreen
                            )
                        }

                        EvidenceProvenanceFooter(
                            source = state.cellular.source,
                            capturedAt = state.cellular.capturedAt,
                            provenance = state.cellular.provenance,
                            freshnessMs = state.cellular.freshnessMs
                        )
                    }
                } else {
                    TacticalEmptyState(
                        title = if (state.cellular.status == EvidenceStatus.UNAVAILABLE) "Cellular Access Unavailable" else "No Serving Cell Detected",
                        description = if (state.cellular.status == EvidenceStatus.UNAVAILABLE) {
                            when (state.cellular.provenance) {
                                "telephony_hardware_unsupported" -> "This device does not declare supported cellular radio hardware."
                                "no_cells_in_range" -> "No cellular towers reported by the modem (no SIM/signal or airplane mode)."
                                else -> "Ensure ACCESS_FINE_LOCATION is granted and Location Services are enabled to query live towers."
                            }
                        } else {
                            "No registered serving cell currently detected by the radio subsystem."
                        },
                        icon = Icons.Default.CellTower,
                        accentColor = if (state.cellular.status == EvidenceStatus.UNAVAILABLE) PhosphorAmber else PhosphorCyan,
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
                    fontFamily = JetBrainsMonoFontFamily,
                    color = PhosphorTextSecondary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            // Neighboring Cells List with Expandable Animated Details View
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
                    val animatedContainerColor by animateColorAsState(
                        targetValue = if (isSelected) PhosphorSurfaceElevated else PhosphorSurface,
                        animationSpec = tween(durationMillis = 240),
                        label = "NeighborContainer"
                    )
                    val animatedBorderColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            PhosphorCyan.copy(alpha = 0.55f + (pulseAlpha * 0.35f))
                        } else {
                            PhosphorBorder.copy(alpha = 0.72f)
                        },
                        animationSpec = tween(durationMillis = 240),
                        label = "NeighborBorder"
                    )

                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .border(
                                width = if (isSelected) 1.3.dp else 0.9.dp,
                                color = animatedBorderColor,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClickLabel = "Inspect neighbor tower #${index + 1}") {
                                onSelectCell(if (isSelected) null else cell)
                            },
                        colors = CardDefaults.elevatedCardColors(containerColor = animatedContainerColor),
                        elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (isSelected) 6.dp else 3.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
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
                                    if (isSelected) {
                                        PulsingBeaconDot(
                                            color = PhosphorCyan,
                                            pulseAlpha = pulseAlpha,
                                            pulseScale = pulseScale
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(PhosphorCyan.copy(alpha = 0.14f))
                                            .border(0.7.dp, PhosphorCyan.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = "#${index + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = PhosphorCyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = "${cell.technology} (MCC ${cell.mcc ?: "---"} / MNC ${cell.mnc ?: "--"})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = PhosphorTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = cell.signalDbm?.let { "$it dBm" } ?: "UNAVAILABLE",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = PhosphorCyan,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Icon(
                                        imageVector = if (isSelected) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = if (isSelected) "Collapse tower details" else "Expand tower details",
                                        tint = if (isSelected) PhosphorCyan else PhosphorTextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "CI: ${cell.cellId ?: "N/A"} · PCI: ${cell.pci ?: "N/A"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = PhosphorTextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                cell.channelNumber?.let {
                                    Text(
                                        text = "EARFCN/ARFCN: $it",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = TextMuted
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = isSelected,
                                enter = expandVertically(tween(240)) + fadeIn(tween(200)),
                                exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(PhosphorBgSecondary.copy(alpha = 0.8f))
                                        .border(0.8.dp, PhosphorCyan.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "TOWER RF DETAILS",
                                            fontSize = 10.sp,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = PhosphorCyan
                                        )
                                        SignalStrengthBar(
                                            signalDbm = cell.signalDbm,
                                            signalLevel = cell.signalLevel
                                        )
                                    }
                                    HorizontalDivider(color = PhosphorBorderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                                    TelemetryRow("Band / Channel", getBandDescription(cell.technology, cell.channelNumber))
                                    TelemetryRow("TAC / LAC", cell.areaCode?.toString() ?: "UNAVAILABLE")
                                    cell.rsrp?.let { TelemetryRow("RSRP", "$it dBm") }
                                    cell.rsrq?.let { TelemetryRow("RSRQ", "$it dB") }
                                    cell.sinr?.let { TelemetryRow("SINR", "$it dB") }
                                    cell.rssi?.let { TelemetryRow("RSSI", "$it dBm") }
                                    TelemetryRow(
                                        "Signal Quality",
                                        evaluateSignalQuality(cell.technology, cell.signalDbm),
                                        accentColor = PhosphorPrimary
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    OutlinedButton(
                                        onClick = {
                                            val info = "Neighbor #${index + 1}: ${cell.technology}, MCC: ${cell.mcc}, MNC: ${cell.mnc}, CI: ${cell.cellId}, TAC: ${cell.areaCode}, PCI: ${cell.pci}, Signal: ${cell.signalDbm}dBm"
                                            copyToClipboard(context, "Neighbor Tower Telemetry", info)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, PhosphorCyan.copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = null,
                                            tint = PhosphorCyan,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "COPY TOWER TELEMETRY",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = PhosphorCyan
                                        )
                                    }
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

@Composable
private fun PulsingBeaconDot(
    color: Color,
    pulseAlpha: Float,
    pulseScale: Float
) {
    Box(
        modifier = Modifier.size(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .graphicsLayer {
                    scaleX = pulseScale
                    scaleY = pulseScale
                }
                .clip(CircleShape)
                .background(color.copy(alpha = pulseAlpha * 0.35f))
        )
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}

@Composable
private fun TowerMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(PhosphorSurfaceElevated)
            .border(0.8.dp, PhosphorBorderSubtle, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontFamily = JetBrainsMonoFontFamily,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontSize = 13.sp,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
}

