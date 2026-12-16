package com.uzylabs.sentinelshield.prosec.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.NetworkCell
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.SignalCellularConnectedNoInternet0Bar
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.uzylabs.sentinelshield.prosec.data.local.CellEntity
import com.uzylabs.sentinelshield.prosec.telemetry.evaluateSignalQuality
import com.uzylabs.sentinelshield.prosec.ui.CellTelemetryUiState
import com.uzylabs.sentinelshield.prosec.ui.CellViewModel
import com.uzylabs.sentinelshield.prosec.ui.PermissionManagerPanel
import com.uzylabs.sentinelshield.prosec.ui.rememberPermissionManager
import com.uzylabs.sentinelshield.prosec.ui.theme.JetBrainsMonoFontFamily
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorAmber
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorBgPrimary
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorBgSecondary
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorBorder
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorCyan
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorPrimary
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorRed
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorSecondaryGreen
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorSurface
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorSurfaceElevated
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorTextPrimary
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorTextSecondary
import com.uzylabs.sentinelshield.prosec.ui.theme.SpaceGroteskFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CELL_TECH_FILTERS = listOf("ALL", "NR", "LTE", "WCDMA", "GSM")

/**
 * Displays captured cellular telemetry observed from [CellViewModel] in a scrollable list
 * with a highlighted current connection status panel and radio technology filtering.
 */
@Composable
fun CellTelemetryScreen(
    modifier: Modifier = Modifier,
    cellViewModel: CellViewModel = viewModel(
        factory = CellViewModel.fromContext(LocalContext.current)
    )
) {
    val uiState by cellViewModel.uiState.collectAsStateWithLifecycle()
    val selectedTechnology by cellViewModel.selectedTechnology.collectAsStateWithLifecycle()
    val permissionManager = rememberPermissionManager()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PhosphorBgPrimary)
            .widthIn(max = 720.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        when (val state = uiState) {
            is CellTelemetryUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("cell_telemetry_loading"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = PhosphorPrimary)
                        Text(
                            text = "INITIALIZING CELLULAR STREAM...",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = PhosphorTextSecondary
                        )
                    }
                }
            }

            is CellTelemetryUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("cell_telemetry_error"),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = PhosphorSurface),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, PhosphorRed.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Telemetry Error",
                                tint = PhosphorRed,
                                modifier = Modifier.size(28.dp)
                            )
                            Column {
                                Text(
                                    text = "CELLULAR STREAM ERROR",
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = PhosphorRed
                                )
                                Text(
                                    text = state.message,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = PhosphorTextSecondary
                                )
                            }
                        }
                    }
                }
            }

            is CellTelemetryUiState.Success -> {
                val activeServingCell = remember(state.cells) {
                    state.cells.firstOrNull { it.registered }
                }
                val latestObservedCell = state.cells.firstOrNull()

                // Header bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CELLULAR TELEMETRY STREAM",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = PhosphorTextPrimary
                        )
                        Text(
                            text = "STORED OBSERVATIONS: ${state.totalCount} · VIEWING: ${state.cells.size}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = PhosphorCyan
                        )
                    }

                    if (state.totalCount > 0) {
                        IconButton(
                            onClick = { cellViewModel.clearTelemetry() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("cell_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Clear Captured Telemetry",
                                tint = PhosphorAmber
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Highlighted Current Connection Status Banner
                CurrentConnectionStatusCard(
                    servingCell = activeServingCell,
                    latestCell = latestObservedCell,
                    modifier = Modifier.testTag("current_connection_status_card")
                )

                if (!permissionManager.state.allGranted) {
                    Spacer(modifier = Modifier.height(10.dp))
                    PermissionManagerPanel(controller = permissionManager)
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Technology filter row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CELL_TECH_FILTERS.forEach { tech ->
                        val isSelected = selectedTechnology == tech
                        FilterChip(
                            selected = isSelected,
                            onClick = { cellViewModel.selectTechnology(tech) },
                            label = {
                                Text(
                                    text = tech,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = PhosphorSurface,
                                labelColor = PhosphorTextSecondary,
                                selectedContainerColor = PhosphorPrimary.copy(alpha = 0.2f),
                                selectedLabelColor = PhosphorPrimary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = PhosphorBorder,
                                selectedBorderColor = PhosphorPrimary.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("cell_filter_${tech.lowercase()}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (state.cells.isEmpty()) {
                    EmptyTelemetryState(
                        selectedTechnology = selectedTechnology,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("cell_telemetry_empty")
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("cell_telemetry_list"),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = state.cells,
                            key = { entity -> entity.id }
                        ) { entity ->
                            CellTelemetryRow(
                                entity = entity,
                                isHighlightedServing = entity.id == activeServingCell?.id,
                                onDelete = { cellViewModel.deleteObservation(entity.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CurrentConnectionStatusCard(
    servingCell: CellEntity?,
    latestCell: CellEntity?,
    modifier: Modifier = Modifier
) {
    val isConnected = servingCell != null
    val isMonitoringOnly = !isConnected && latestCell != null
    val activeCell = servingCell ?: latestCell

    val accentColor by animateColorAsState(
        targetValue = when {
            isConnected -> PhosphorPrimary
            isMonitoringOnly -> PhosphorCyan
            else -> PhosphorAmber
        },
        animationSpec = tween(durationMillis = 250),
        label = "connectionAccentColor"
    )

    val statusLabel = when {
        isConnected -> "CONNECTED · SERVING CELL"
        isMonitoringOnly -> "MONITORING · UNREGISTERED"
        else -> "DISCONNECTED · AWAITING TELEMETRY"
    }

    val statusIcon = when {
        isConnected -> Icons.Default.SignalCellularAlt
        isMonitoringOnly -> Icons.Default.NetworkCell
        else -> Icons.Default.SignalCellularConnectedNoInternet0Bar
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.16f),
                        PhosphorSurface,
                        PhosphorBgSecondary
                    )
                )
            )
            .border(1.2.dp, accentColor.copy(alpha = 0.75f), RoundedCornerShape(10.dp))
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = statusLabel,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = statusLabel,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = accentColor,
                        letterSpacing = 0.6.sp
                    )
                }

                if (activeCell != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(accentColor.copy(alpha = 0.18f))
                            .border(0.8.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = activeCell.technology,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = accentColor
                        )
                    }
                }
            }

            if (activeCell != null) {
                val signalColor = signalStrengthColor(activeCell.signalStrength)
                val signalQuality = evaluateSignalQuality(activeCell.technology, activeCell.signalStrength)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "CI ${activeCell.cellId?.toString() ?: "UNAVAILABLE"}",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = PhosphorTextPrimary
                        )
                        Text(
                            text = "PLMN ${activeCell.mcc ?: "--"}-${activeCell.mnc ?: "--"} · TAC ${activeCell.areaCode ?: "--"} · PCI ${activeCell.pci ?: "--"}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = PhosphorTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = activeCell.signalStrength?.let { "$it dBm" } ?: "-- dBm",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = signalColor
                        )
                        Text(
                            text = signalQuality,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = signalColor
                        )
                    }
                }

                val normalizedProgress = normalizeSignalDbm(activeCell.signalStrength)
                LinearProgressIndicator(
                    progress = { normalizedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = signalColor,
                    trackColor = PhosphorSurfaceElevated
                )

                Text(
                    text = "UPDATED ${formatCaptureTime(activeCell)}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = PhosphorTextSecondary
                )
            } else {
                Text(
                    text = "No captured cellular frames available yet. Ensure phone state and location permissions are enabled for live capture.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PhosphorTextSecondary
                )
            }
        }
    }
}

@Composable
private fun CellTelemetryRow(
    entity: CellEntity,
    isHighlightedServing: Boolean,
    onDelete: () -> Unit
) {
    val borderColor = if (isHighlightedServing || entity.registered) {
        PhosphorPrimary.copy(alpha = 0.65f)
    } else {
        PhosphorBorder
    }
    val containerColor = if (isHighlightedServing || entity.registered) {
        PhosphorSurfaceElevated
    } else {
        PhosphorSurface
    }
    val statusBadgeColor = if (entity.registered) PhosphorPrimary else PhosphorCyan
    val statusBadgeLabel = if (entity.registered) "SERVING" else "NEIGHBOR"
    val signalColor = signalStrengthColor(entity.signalStrength)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .testTag("cell_telemetry_item_${entity.id}"),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(statusBadgeColor.copy(alpha = 0.16f))
                            .border(0.8.dp, statusBadgeColor.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = statusBadgeLabel,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = statusBadgeColor
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(PhosphorBgSecondary)
                            .border(0.8.dp, PhosphorBorder, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = entity.technology,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = PhosphorTextPrimary
                        )
                    }

                    Text(
                        text = "CI ${entity.cellId?.toString() ?: "N/A"}",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = PhosphorTextPrimary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = entity.signalStrength?.let { "$it dBm" } ?: "-- dBm",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = signalColor
                    )
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("delete_cell_${entity.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete telemetry record ${entity.id}",
                            tint = PhosphorTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MCC ${entity.mcc ?: "--"} · MNC ${entity.mnc ?: "--"} · TAC ${entity.areaCode ?: "--"} · PCI ${entity.pci ?: "--"}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = PhosphorTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = evaluateSignalQuality(entity.technology, entity.signalStrength),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = signalColor
                )
                Text(
                    text = formatCaptureTime(entity),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = PhosphorTextSecondary
                )
            }
        }
    }
}

@Composable
private fun EmptyTelemetryState(
    selectedTechnology: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(PhosphorSurface)
                    .border(1.dp, PhosphorBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CellTower,
                    contentDescription = "No Cellular Telemetry",
                    tint = PhosphorPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = if (selectedTechnology == CellViewModel.FILTER_ALL) {
                    "NO TELEMETRY CAPTURED YET"
                } else {
                    "NO $selectedTechnology OBSERVATIONS"
                },
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = PhosphorTextPrimary
            )
            Text(
                text = "Start the cellular telemetry service or trigger a manual scan from the Dashboard to log live serving and neighboring cell observations.",
                style = MaterialTheme.typography.bodySmall,
                color = PhosphorTextSecondary
            )
        }
    }
}

@Composable
@androidx.compose.runtime.ReadOnlyComposable
private fun signalStrengthColor(dbm: Int?): Color = when {
    dbm == null -> PhosphorTextSecondary
    dbm >= -85 -> PhosphorSecondaryGreen
    dbm >= -100 -> PhosphorPrimary
    dbm >= -112 -> PhosphorAmber
    else -> PhosphorRed
}

private fun normalizeSignalDbm(dbm: Int?): Float {
    if (dbm == null) return 0f
    // Map typical cellular range [-125 dBm .. -55 dBm] into [0.05f .. 1.0f]
    return ((dbm + 125f) / 70f).coerceIn(0.05f, 1.0f)
}

private fun formatCaptureTime(entity: CellEntity): String {
    if (entity.capturedAt.isNotBlank()) return entity.capturedAt
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    return sdf.format(Date(entity.timestamp))
}
