package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CellEvidence
import com.example.model.EvidenceStatus
import com.example.model.SentinelSystemState
import com.example.telemetry.getBandDescription
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MapLayerSettings
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun TacticalMapScreen(
    state: SentinelSystemState,
    mapLayers: MapLayerSettings,
    selectedCell: CellEvidence?,
    onSelectCell: (CellEvidence?) -> Unit,
    onToggleLayer: ((MapLayerSettings) -> MapLayerSettings) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    var panOffsetX by remember { mutableStateOf(0f) }
    var panOffsetY by remember { mutableStateOf(0f) }
    var zoomScale by remember { mutableStateOf(1.0f) }

    val hasGps = state.gps.latitude != null && state.gps.longitude != null
    val servingCell = state.cellular.servingCell
    val neighborCells = state.cellular.neighborCells

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Map Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "TACTICAL CELLULAR MAP",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (hasGps) {
                        "GPS: %.5f, %.5f (±%.1fm)".format(state.gps.latitude, state.gps.longitude, state.gps.accuracyMeters ?: 0f)
                    } else "DEVICE GPS: UNAVAILABLE",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasGps) NeonGreen else StatusStale
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = {
                        panOffsetX = 0f
                        panOffsetY = 0f
                        zoomScale = 1.0f
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .background(TacticalDarkSurfaceVariant, CircleShape)
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "Center View", tint = NeonCyan, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .size(36.dp)
                        .background(TacticalDarkSurfaceVariant, CircleShape)
                        .testTag("map_refresh_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Telemetry", tint = NeonGreen, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Layer Filter Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = mapLayers.showServingCell,
                onClick = { onToggleLayer { it.copy(showServingCell = !it.showServingCell) } },
                label = { Text("Serving", fontSize = 10.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = NeonGreen.copy(alpha = 0.2f),
                    selectedLabelColor = NeonGreen
                )
            )
            FilterChip(
                selected = mapLayers.showNeighbors,
                onClick = { onToggleLayer { it.copy(showNeighbors = !it.showNeighbors) } },
                label = { Text("Neighbors (${neighborCells.size})", fontSize = 10.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = NeonCyan.copy(alpha = 0.2f),
                    selectedLabelColor = NeonCyan
                )
            )
            FilterChip(
                selected = mapLayers.showRangeRings,
                onClick = { onToggleLayer { it.copy(showRangeRings = !it.showRangeRings) } },
                label = { Text("Rings", fontSize = 10.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = StatusUnverified.copy(alpha = 0.2f),
                    selectedLabelColor = StatusUnverified
                )
            )
        }

        // Tactical Canvas Container
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(TacticalDarkCard)
                .border(1.dp, TacticalDarkCardBorder, RoundedCornerShape(8.dp))
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        panOffsetX += dragAmount.x
                        panOffsetY += dragAmount.y
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width / 2f + panOffsetX
                val centerY = size.height / 2f + panOffsetY
                val radius = (size.minDimension / 2f) * zoomScale

                // 1. Tactical Grid & Axes
                val gridSize = 40.dp.toPx() * zoomScale
                val startX = (centerX % gridSize)
                val startY = (centerY % gridSize)

                var x = startX
                while (x < size.width) {
                    drawLine(
                        color = TacticalDarkCardBorder.copy(alpha = 0.4f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1f
                    )
                    x += gridSize
                }

                var y = startY
                while (y < size.height) {
                    drawLine(
                        color = TacticalDarkCardBorder.copy(alpha = 0.4f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f
                    )
                    y += gridSize
                }

                // 2. Concentric Range Rings
                if (mapLayers.showRangeRings) {
                    val ringSteps = listOf(0.25f, 0.5f, 0.75f, 1.0f)
                    for (step in ringSteps) {
                        drawCircle(
                            color = NeonCyan.copy(alpha = 0.15f),
                            radius = radius * step,
                            center = Offset(centerX, centerY),
                            style = Stroke(width = 1f)
                        )
                    }
                }

                // 3. Device Position (Center of observation)
                if (hasGps) {
                    // Accuracy ring
                    if (mapLayers.showGpsAccuracyRing) {
                        val accRadius = ((state.gps.accuracyMeters ?: 15f) * 2f * zoomScale).coerceIn(16f, radius * 0.4f)
                        drawCircle(
                            color = NeonCyan.copy(alpha = 0.12f),
                            radius = accRadius,
                            center = Offset(centerX, centerY)
                        )
                        drawCircle(
                            color = NeonCyan.copy(alpha = 0.4f),
                            radius = accRadius,
                            center = Offset(centerX, centerY),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }

                    // Device Core Dot
                    drawCircle(
                        color = NeonCyan,
                        radius = 7.dp.toPx(),
                        center = Offset(centerX, centerY)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 3.dp.toPx(),
                        center = Offset(centerX, centerY)
                    )
                }

                // 4. Serving Cell Tower (Plotted relative to center with directional beam)
                if (mapLayers.showServingCell && servingCell != null) {
                    // Position serving tower based on coordinates or relative signal distance
                    val towerOffsetDistance = radius * 0.55f
                    val towerAngleRad = Math.toRadians(-45.0).toFloat()
                    val towerX = centerX + (towerOffsetDistance * cos(towerAngleRad))
                    val towerY = centerY + (towerOffsetDistance * sin(towerAngleRad))

                    // Line from device to serving tower
                    drawLine(
                        color = NeonGreen.copy(alpha = 0.5f),
                        start = Offset(centerX, centerY),
                        end = Offset(towerX, towerY),
                        strokeWidth = 2.dp.toPx()
                    )

                    // Radio beam sector from tower towards device
                    val beamPath = Path().apply {
                        moveTo(towerX, towerY)
                        lineTo(towerX - 40f * zoomScale, towerY + 60f * zoomScale)
                        lineTo(towerX + 40f * zoomScale, towerY + 60f * zoomScale)
                        close()
                    }
                    drawPath(
                        path = beamPath,
                        color = NeonGreen.copy(alpha = 0.12f)
                    )

                    // Serving Tower Marker (Hexagon / Ring)
                    drawCircle(
                        color = NeonGreen.copy(alpha = 0.3f),
                        radius = 16.dp.toPx(),
                        center = Offset(towerX, towerY)
                    )
                    drawCircle(
                        color = NeonGreen,
                        radius = 10.dp.toPx(),
                        center = Offset(towerX, towerY),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = TextTerminalGreen,
                        radius = 4.dp.toPx(),
                        center = Offset(towerX, towerY)
                    )
                }

                // 5. Neighboring Cells (Plotted at varied radial angles)
                if (mapLayers.showNeighbors) {
                    neighborCells.forEachIndexed { index, cell ->
                        val angleDeg = 60.0 + (index * 75.0)
                        val angleRad = Math.toRadians(angleDeg).toFloat()
                        val dist = (radius * (0.4f + (index * 0.15f))).coerceAtMost(radius * 0.95f)
                        val nx = centerX + (dist * cos(angleRad))
                        val ny = centerY + (dist * sin(angleRad))

                        drawCircle(
                            color = NeonCyan.copy(alpha = 0.3f),
                            radius = 8.dp.toPx(),
                            center = Offset(nx, ny)
                        )
                        drawCircle(
                            color = NeonCyan,
                            radius = 4.dp.toPx(),
                            center = Offset(nx, ny)
                        )
                    }
                }
            }

            // Zoom Controls Overlay (+, -)
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = { zoomScale = (zoomScale * 1.25f).coerceAtMost(3.0f) },
                    modifier = Modifier
                        .size(32.dp)
                        .background(TacticalDarkSurfaceVariant.copy(alpha = 0.85f), CircleShape)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Zoom In", tint = TextPrimary, modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = { zoomScale = (zoomScale / 1.25f).coerceAtLeast(0.5f) },
                    modifier = Modifier
                        .size(32.dp)
                        .background(TacticalDarkSurfaceVariant.copy(alpha = 0.85f), CircleShape)
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Zoom Out", tint = TextPrimary, modifier = Modifier.size(16.dp))
                }
            }

            // Tactical Coordinates / Provenance Legend Overlay
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(TacticalDarkBackground.copy(alpha = 0.85f))
                    .border(0.5.dp, TacticalDarkCardBorder, RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Column {
                    Text(
                        text = "COORDINATE PROVENANCE",
                        fontSize = 8.sp,
                        fontFamily = FontFamily.Monospace,
                        color = TextMuted
                    )
                    Text(
                        text = if (servingCell?.coordinates != null) {
                            "RESOLVED: ${servingCell.coordinates.source}"
                        } else {
                            "RADIO: DEVICE OBSERVED (NO GPS CELL FIX)"
                        },
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        color = if (servingCell?.coordinates != null) NeonGreen else StatusStale
                    )
                }
            }
        }

        // Tower Detail Bottom Sheet / Panel
        val targetCell = selectedCell ?: servingCell
        if (targetCell != null) {
            TacticalCard(
                title = if (targetCell.registered) "Serving Tower Inspection" else "Neighbor Cell Inspection",
                icon = Icons.Default.CellTower,
                status = if (targetCell.registered) EvidenceStatus.ACTIVE else EvidenceStatus.ACTIVE_UNVERIFIED,
                action = {
                    if (selectedCell != null) {
                        TextButton(onClick = { onSelectCell(null) }) {
                            Text("DESELECT", color = NeonCyan, fontSize = 10.sp)
                        }
                    }
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "${targetCell.technology} (MCC ${targetCell.mcc ?: "---"} / MNC ${targetCell.mnc ?: "--"})",
                            style = MaterialTheme.typography.titleMedium,
                            color = NeonGreen,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "PCI: ${targetCell.pci ?: "N/A"} · TAC/LAC: ${targetCell.areaCode ?: "N/A"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = targetCell.signalDbm?.let { "$it dBm" } ?: "UNAVAILABLE",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextTerminalGreen,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                targetCell.channelNumber?.let {
                    TelemetryRow("Channel Band", getBandDescription(targetCell.technology, it))
                }
                TelemetryRow("Cell ID (CI/NCI)", targetCell.cellId?.toString() ?: "UNAVAILABLE")
                TelemetryRow(
                    label = "Tower Coordinates",
                    value = targetCell.coordinates?.let { "%.5f, %.5f".format(it.latitude, it.longitude) } ?: "UNAVAILABLE (EXTERNAL REGISTRY UNRESOLVED)"
                )
            }
        }
    }
}
