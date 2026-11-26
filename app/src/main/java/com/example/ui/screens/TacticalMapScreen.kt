package com.example.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.telemetry.GeospatialEngine
import com.example.telemetry.getBandDescription
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MapLayerSettings
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun TacticalMapScreen(
    state: SentinelSystemState,
    mapLayers: MapLayerSettings,
    selectedCellEntity: CellEntity?,
    onSelectCellEntity: (String?) -> Unit,
    onToggleLayer: ((MapLayerSettings) -> MapLayerSettings) -> Unit,
    onNavigateToRadar: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    var panOffsetX by remember { mutableFloatStateOf(0f) }
    var panOffsetY by remember { mutableFloatStateOf(0f) }
    var zoomScale by remember { mutableFloatStateOf(1.0f) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val hasGps = state.gps.latitude != null && state.gps.longitude != null
    val compassDeg = state.compass.azimuthDegrees ?: state.gps.bearingDeg

    val filteredCells = remember(state.cellEntities, mapLayers) {
        state.cellEntities.filter { cell ->
            val roleAllowed = (cell.registered && mapLayers.showServingCell) ||
                (!cell.registered && mapLayers.showNeighbors)
            val techAllowed = when (cell.technology.uppercase()) {
                "NR" -> mapLayers.showNr5g
                "LTE" -> mapLayers.showLte4g
                else -> mapLayers.showLegacy2g3g
            }
            roleAllowed && techAllowed
        }
    }

    val verifiedLocatedCells = remember(filteredCells, hasGps) {
        if (!hasGps) emptyList()
        else filteredCells.filter {
            it.locationVerificationStatus == LocationVerificationStatus.VERIFIED_EXTERNAL &&
                it.coordinates != null
        }
    }

    val unlocatedCells = remember(filteredCells, verifiedLocatedCells) {
        val locatedIds = verifiedLocatedCells.map { it.id }.toSet()
        filteredCells.filter { it.id !in locatedIds }
    }

    // Auto-pan to focus on selected verified cell when selected from Radar
    LaunchedEffect(selectedCellEntity?.id, hasGps, canvasSize) {
        val sel = selectedCellEntity ?: return@LaunchedEffect
        val geo = GeospatialEngine.distanceAndBearingToCell(state.gps, sel) ?: return@LaunchedEffect
        if (canvasSize.width > 0 && canvasSize.height > 0) {
            val maxPlotRadius = (minOf(canvasSize.width, canvasSize.height) / 2f) * zoomScale * 0.85f
            val frac = (geo.first / 3000.0).toFloat().coerceIn(0.15f, 0.95f)
            val rad = Math.toRadians((geo.second - 90f).toDouble()).toFloat()
            panOffsetX = -(maxPlotRadius * frac * cos(rad)) * 0.4f
            panOffsetY = -(maxPlotRadius * frac * sin(rad)) * 0.4f
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "MapPulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "MapMarkerPulse"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Map Top Header + GPS + Smart Compass Readout
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "GEOSPATIAL CELL MAP",
                    style = MaterialTheme.typography.titleLarge,
                    color = PhosphorTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (hasGps) {
                        "GPS %.5f, %.5f (±%.0fm) · HDG %s".format(
                            state.gps.latitude,
                            state.gps.longitude,
                            state.gps.accuracyMeters ?: 0f,
                            compassDeg?.let { "${it.roundToInt()}°" } ?: "N/A"
                        )
                    } else {
                        "DEVICE GPS: UNAVAILABLE · HDG ${compassDeg?.let { "${it.roundToInt()}°" } ?: "N/A"}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasGps) PhosphorPrimary else PhosphorAmber,
                    maxLines = 1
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
                        .background(PhosphorSurfaceElevated, CircleShape)
                        .testTag("map_recenter_button")
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "Center on Device GPS", tint = PhosphorCyan, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .size(36.dp)
                        .background(PhosphorSurfaceElevated, CircleShape)
                        .testTag("map_refresh_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Telemetry", tint = PhosphorPrimary, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Technology & Layer Filters
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = mapLayers.showNr5g,
                onClick = { onToggleLayer { it.copy(showNr5g = !it.showNr5g) } },
                label = { Text("5G NR", fontSize = 10.sp) }
            )
            FilterChip(
                selected = mapLayers.showLte4g,
                onClick = { onToggleLayer { it.copy(showLte4g = !it.showLte4g) } },
                label = { Text("4G LTE", fontSize = 10.sp) }
            )
            FilterChip(
                selected = mapLayers.showLegacy2g3g,
                onClick = { onToggleLayer { it.copy(showLegacy2g3g = !it.showLegacy2g3g) } },
                label = { Text("3G/2G", fontSize = 10.sp) }
            )
            FilterChip(
                selected = mapLayers.showNeighbors,
                onClick = { onToggleLayer { it.copy(showNeighbors = !it.showNeighbors) } },
                label = { Text("Neighbors", fontSize = 10.sp) }
            )
            FilterChip(
                selected = mapLayers.showRangeRings,
                onClick = { onToggleLayer { it.copy(showRangeRings = !it.showRangeRings) } },
                label = { Text("Rings", fontSize = 10.sp) }
            )
        }

        // Geospatial Canvas (Plots ONLY Verified Tower Coordinates relative to Device GPS)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(PhosphorBgSecondary)
                .border(1.dp, PhosphorBorder, RoundedCornerShape(10.dp))
                .onSizeChanged { canvasSize = it }
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        panOffsetX += dragAmount.x
                        panOffsetY += dragAmount.y
                    }
                }
                .pointerInput(verifiedLocatedCells, panOffsetX, panOffsetY, zoomScale, canvasSize) {
                    detectTapGestures { tapOffset ->
                        if (canvasSize.width == 0 || canvasSize.height == 0 || !hasGps) return@detectTapGestures
                        val centerX = canvasSize.width / 2f + panOffsetX
                        val centerY = canvasSize.height / 2f + panOffsetY
                        val radius = (minOf(canvasSize.width, canvasSize.height) / 2f) * zoomScale * 0.85f

                        val hit = verifiedLocatedCells.minByOrNull { cell ->
                            val geo = GeospatialEngine.distanceAndBearingToCell(state.gps, cell) ?: return@minByOrNull Float.MAX_VALUE
                            val frac = (geo.first / 3000.0).toFloat().coerceIn(0.15f, 0.95f)
                            val rad = Math.toRadians((geo.second - 90f).toDouble()).toFloat()
                            val tx = centerX + (radius * frac * cos(rad))
                            val ty = centerY + (radius * frac * sin(rad))
                            hypot(tapOffset.x - tx, tapOffset.y - ty)
                        }

                        if (hit != null) {
                            val geo = GeospatialEngine.distanceAndBearingToCell(state.gps, hit)
                            if (geo != null) {
                                val frac = (geo.first / 3000.0).toFloat().coerceIn(0.15f, 0.95f)
                                val rad = Math.toRadians((geo.second - 90f).toDouble()).toFloat()
                                val tx = centerX + (radius * frac * cos(rad))
                                val ty = centerY + (radius * frac * sin(rad))
                                if (hypot(tapOffset.x - tx, tapOffset.y - ty) <= 60f) {
                                    onSelectCellEntity(hit.id)
                                }
                            }
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width / 2f + panOffsetX
                val centerY = size.height / 2f + panOffsetY
                val radius = (size.minDimension / 2f) * zoomScale * 0.85f

                // Tactical Grid
                val gridSize = 40.dp.toPx() * zoomScale
                var x = centerX % gridSize
                while (x < size.width) {
                    drawLine(
                        color = PhosphorBorder.copy(alpha = 0.45f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1f
                    )
                    x += gridSize
                }
                var y = centerY % gridSize
                while (y < size.height) {
                    drawLine(
                        color = PhosphorBorder.copy(alpha = 0.45f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f
                    )
                    y += gridSize
                }

                // Distance Rings (e.g. 750m, 1.5km, 2.25km, 3km)
                if (mapLayers.showRangeRings) {
                    listOf(0.25f, 0.5f, 0.75f, 1.0f).forEach { step ->
                        drawCircle(
                            color = PhosphorPrimary.copy(alpha = 0.14f),
                            radius = radius * step,
                            center = Offset(centerX, centerY),
                            style = Stroke(width = 1f)
                        )
                    }
                }

                // Device GPS + Accuracy + Smart Compass Heading Cone
                if (hasGps) {
                    if (mapLayers.showGpsAccuracyRing) {
                        val accRadius = ((state.gps.accuracyMeters ?: 15f) * 1.8f * zoomScale).coerceIn(14f, radius * 0.35f)
                        drawCircle(
                            color = PhosphorCyan.copy(alpha = 0.12f),
                            radius = accRadius,
                            center = Offset(centerX, centerY)
                        )
                        drawCircle(
                            color = PhosphorCyan.copy(alpha = 0.45f),
                            radius = accRadius,
                            center = Offset(centerX, centerY),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }

                    if (mapLayers.showCompassHeading && compassDeg != null) {
                        val coneLength = 52.dp.toPx()
                        val hRadLeft = Math.toRadians((compassDeg - 90f - 18f).toDouble()).toFloat()
                        val hRadRight = Math.toRadians((compassDeg - 90f + 18f).toDouble()).toFloat()
                        val conePath = Path().apply {
                            moveTo(centerX, centerY)
                            lineTo(centerX + coneLength * cos(hRadLeft), centerY + coneLength * sin(hRadLeft))
                            lineTo(centerX + coneLength * cos(hRadRight), centerY + coneLength * sin(hRadRight))
                            close()
                        }
                        drawPath(conePath, color = PhosphorPrimary.copy(alpha = 0.18f))
                    }

                    drawCircle(color = PhosphorCyan, radius = 7.dp.toPx(), center = Offset(centerX, centerY))
                    drawCircle(color = PhosphorTextPrimary, radius = 3.dp.toPx(), center = Offset(centerX, centerY))
                }

                // Plot ONLY Verified Cell Tower Coordinates
                verifiedLocatedCells.forEach { cell ->
                    val geo = GeospatialEngine.distanceAndBearingToCell(state.gps, cell) ?: return@forEach
                    val frac = (geo.first / 3000.0).toFloat().coerceIn(0.15f, 0.95f)
                    val rad = Math.toRadians((geo.second - 90f).toDouble()).toFloat()
                    val tx = centerX + (radius * frac * cos(rad))
                    val ty = centerY + (radius * frac * sin(rad))

                    val color = when (cell.technology.uppercase()) {
                        "NR" -> PhosphorPrimary
                        "LTE" -> PhosphorSecondaryGreen
                        else -> PhosphorAmber
                    }
                    val isSelected = selectedCellEntity?.id == cell.id

                    if (cell.registered) {
                        drawLine(
                            color = color.copy(alpha = 0.5f),
                            start = Offset(centerX, centerY),
                            end = Offset(tx, ty),
                            strokeWidth = 2.dp.toPx()
                        )
                    }

                    if (isSelected) {
                        drawCircle(
                            color = color.copy(alpha = pulseAlpha * 0.45f),
                            radius = 18.dp.toPx(),
                            center = Offset(tx, ty)
                        )
                        drawCircle(
                            color = PhosphorCyan,
                            radius = 12.dp.toPx(),
                            center = Offset(tx, ty),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    drawCircle(color = color, radius = if (isSelected) 7.dp.toPx() else 5.dp.toPx(), center = Offset(tx, ty))
                }
            }

            // North Alignment Indicator
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(PhosphorBgPrimary.copy(alpha = 0.85f))
                    .border(0.5.dp, PhosphorBorder, RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "TRUE NORTH ▲ · VERIFIED TOWERS: ${verifiedLocatedCells.size}",
                    fontSize = 9.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = PhosphorPrimary
                )
            }

            // Zoom Controls
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = { zoomScale = (zoomScale * 1.25f).coerceAtMost(3.5f) },
                    modifier = Modifier.size(32.dp).background(PhosphorSurfaceElevated.copy(alpha = 0.9f), CircleShape)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Zoom In", tint = PhosphorTextPrimary, modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = { zoomScale = (zoomScale / 1.25f).coerceAtLeast(0.5f) },
                    modifier = Modifier.size(32.dp).background(PhosphorSurfaceElevated.copy(alpha = 0.9f), CircleShape)
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Zoom Out", tint = PhosphorTextPrimary, modifier = Modifier.size(16.dp))
                }
            }

            // Provenance Legend
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(PhosphorBgPrimary.copy(alpha = 0.88f))
                    .border(0.5.dp, PhosphorBorder, RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (verifiedLocatedCells.isNotEmpty()) {
                        "PLOTTED: VERIFIED EXTERNAL TOWER COORDINATES ONLY"
                    } else {
                        "NO VERIFIED TOWER COORDINATES · UNLOCATED OBSERVATIONS BELOW"
                    },
                    fontSize = 8.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = if (verifiedLocatedCells.isNotEmpty()) PhosphorSecondaryGreen else PhosphorAmber
                )
            }
        }

        // Unlocated Cell Observations Tray (Never plotted at fake coordinates!)
        if (unlocatedCells.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "UNLOCATED CELL OBSERVATIONS — COORDINATES UNKNOWN (${unlocatedCells.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = PhosphorAmber
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    unlocatedCells.forEach { cell ->
                        val isSel = selectedCellEntity?.id == cell.id
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSel) PhosphorPrimary.copy(alpha = 0.16f) else PhosphorSurface)
                                .border(1.dp, if (isSel) PhosphorPrimary else PhosphorBorder, RoundedCornerShape(6.dp))
                                .clickable { onSelectCellEntity(if (isSel) null else cell.id) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${cell.technology} ${cell.cellId ?: cell.pci ?: "?"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = PhosphorTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = cell.signalDbm?.let { "${it}dBm" } ?: "N/A",
                                style = MaterialTheme.typography.labelSmall,
                                color = PhosphorPrimary
                            )
                        }
                    }
                }
            }
        }

        // Selected Cell Detail Card (Synchronized with Radar)
        val targetCell = selectedCellEntity ?: state.cellEntities.firstOrNull { it.registered }
        if (targetCell != null) {
            val geo = GeospatialEngine.distanceAndBearingToCell(state.gps, targetCell)
            TacticalCard(
                title = "${targetCell.technology} · ${if (targetCell.registered) "Serving Tower" else "Neighbor Cell"}",
                icon = Icons.Default.CellTower,
                status = if (targetCell.locationVerificationStatus == LocationVerificationStatus.VERIFIED_EXTERNAL) {
                    EvidenceStatus.ACTIVE
                } else {
                    EvidenceStatus.ACTIVE_UNVERIFIED
                },
                action = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                onSelectCellEntity(targetCell.id)
                                onNavigateToRadar()
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("map_view_on_radar_button")
                        ) {
                            Text("RADAR", color = PhosphorPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        if (selectedCellEntity != null) {
                            TextButton(
                                onClick = { onSelectCellEntity(null) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("CLEAR", color = PhosphorCyan, fontSize = 10.sp)
                            }
                        }
                    }
                }
            ) {
                TelemetryRow("Cell ID / PCI", "${targetCell.cellId ?: "N/A"} / ${targetCell.pci ?: "N/A"}")
                TelemetryRow("Band", getBandDescription(targetCell.technology, targetCell.channelNumber))
                TelemetryRow(
                    "Tower Location",
                    targetCell.coordinates?.let { "%.5f, %.5f (${it.source})".format(it.latitude, it.longitude) }
                        ?: "UNKNOWN (NO VERIFIED COORDINATES)",
                    accentColor = if (targetCell.coordinates != null) PhosphorSecondaryGreen else PhosphorAmber
                )
                TelemetryRow(
                    "Distance / Bearing",
                    geo?.let { "${GeospatialEngine.formatDistanceMeters(it.first)} @ ${it.second.roundToInt()}°" }
                        ?: "UNAVAILABLE"
                )
                Spacer(modifier = Modifier.height(6.dp))
                SignalHistorySparkline(samples = targetCell.signalHistory)
            }
        }
    }
}
