package com.uzylabs.sentinelshield.prosec.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uzylabs.sentinelshield.prosec.model.*
import com.uzylabs.sentinelshield.prosec.telemetry.GeospatialEngine
import com.uzylabs.sentinelshield.prosec.telemetry.getBandDescription
import com.uzylabs.sentinelshield.prosec.ui.components.*
import com.uzylabs.sentinelshield.prosec.ui.theme.*
import com.uzylabs.sentinelshield.prosec.viewmodel.RadarObservation
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Maps live Cellular, Wi-Fi, and BLE observations for Radar IQ.
 * Only cells with verified geographic coordinates and a valid live GPS fix receive
 * polar coordinates (angleDegrees + distanceNormalized). Unlocated cells, Wi-Fi APs,
 * and BLE devices remain strictly in the non-directional signal feed without synthetic geometry.
 */
fun buildRadarObservations(
    cellEntities: List<CellEntity>,
    wifi: WifiEvidence,
    ble: BleEvidence,
    gps: GpsEvidence
): List<RadarObservation> {
    val list = mutableListOf<RadarObservation>()

    cellEntities.forEach { cell ->
        val geo = GeospatialEngine.distanceAndBearingToCell(gps, cell)
        val isVerified = geo != null &&
            cell.locationVerificationStatus == LocationVerificationStatus.VERIFIED_EXTERNAL &&
            geo.first.isFinite() &&
            geo.second.isFinite()
        val angle = if (isVerified) geo.second else null
        val normalizedDist = if (isVerified) {
            (geo.first / 3000.0).toFloat().takeIf { it.isFinite() }?.coerceIn(0.15f, 0.92f)
        } else {
            null
        }
        val validDistMeters = if (isVerified && normalizedDist != null) geo.first else null

        list += RadarObservation(
            id = "cell_${cell.id}",
            cellEntityId = cell.id,
            label = "${cell.technology} ${if (cell.registered) "SERVING" else "NEIGHBOR"} · CI ${cell.cellId ?: cell.pci ?: "?"}",
            category = "CELLULAR",
            technology = cell.technology,
            signalDbm = cell.signalDbm ?: -105,
            angleDegrees = angle,
            distanceNormalized = normalizedDist,
            isLocationVerified = isVerified && angle != null && normalizedDist != null,
            distanceMeters = validDistMeters,
            details = "MCC ${cell.mcc ?: "--"} / MNC ${cell.mnc ?: "--"} · PCI ${cell.pci ?: "N/A"} · TAC ${cell.areaCode ?: "N/A"}",
            timestamp = cell.lastObservationTimestamp,
            rawPayload = cell
        )
    }

    wifi.nearbyScans.forEach { ap ->
        list += RadarObservation(
            id = "wifi_${ap.bssid}",
            cellEntityId = null,
            label = ap.ssid.ifBlank { "Hidden SSID" },
            category = "WIFI",
            technology = "WI-FI",
            signalDbm = ap.rssi,
            angleDegrees = null,
            distanceNormalized = null,
            isLocationVerified = false,
            distanceMeters = null,
            details = "BSSID ${ap.bssid} · ${ap.frequencyMhz} MHz",
            timestamp = wifi.capturedAt,
            rawPayload = ap
        )
    }

    ble.devices.filter { it.rssi != null }.forEach { device ->
        val dbm = device.rssi ?: return@forEach
        list += RadarObservation(
            id = "ble_${device.address}",
            cellEntityId = null,
            label = device.name ?: "BLE ${device.address.takeLast(5)}",
            category = "BLE",
            technology = "BLE",
            signalDbm = dbm,
            angleDegrees = null,
            distanceNormalized = null,
            isLocationVerified = false,
            distanceMeters = null,
            details = "MAC ${device.address} · ${device.type}${if (device.isRandomizedAddress) " · RANDOMIZED" else ""}",
            timestamp = ble.capturedAt,
            rawPayload = device
        )
    }

    return list
}

fun selectPlottedRadarTargets(observations: List<RadarObservation>): List<RadarObservation> =
    observations.filter { obs ->
        obs.isLocationVerified &&
            obs.angleDegrees?.isFinite() == true &&
            obs.distanceNormalized?.isFinite() == true &&
            obs.distanceMeters?.isFinite() == true
    }

@Composable
fun RadarScreen(
    state: SentinelSystemState,
    selectedCellEntity: CellEntity?,
    selectedObservation: RadarObservation?,
    activeFilter: String,
    onSelectCellEntity: (String?) -> Unit,
    onSelectObservation: (RadarObservation?) -> Unit,
    onSetFilter: (String) -> Unit,
    onNavigateToMap: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    var radarZoom by remember { mutableFloatStateOf(1.0f) }
    var manualRotationDeg by remember { mutableFloatStateOf(0f) }
    var headingUpMode by remember { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val validCompassHeading = state.compass.azimuthDegrees?.takeIf {
        state.compass.isHardwareSensorAvailable &&
            state.compass.status == EvidenceStatus.ACTIVE &&
            it.isFinite()
    }
    val effectiveHeadingUp = headingUpMode && validCompassHeading != null
    val activeRotationOffset = if (headingUpMode && validCompassHeading != null) {
        -validCompassHeading
    } else {
        manualRotationDeg.takeIf { it.isFinite() } ?: 0f
    }

    val observations = remember(state.cellEntities, state.wifi, state.ble, state.gps) {
        buildRadarObservations(
            cellEntities = state.cellEntities,
            wifi = state.wifi,
            ble = state.ble,
            gps = state.gps
        )
    }

    val filteredObservations = remember(observations, activeFilter) {
        when (activeFilter) {
            "CELLULAR" -> observations.filter { it.category == "CELLULAR" }
            "WIFI" -> observations.filter { it.category == "WIFI" }
            "BLE" -> observations.filter { it.category == "BLE" }
            else -> observations
        }
    }

    val plottedTargets = remember(filteredObservations) {
        selectPlottedRadarTargets(filteredObservations)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "PhosphorRadar")
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "SweepAngle"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "SelectedPulse"
    )

    BoxWithConstraints(
        modifier = modifier.fillMaxSize().testTag("radar_screen_root"),
        contentAlignment = Alignment.TopCenter
    ) {
        val radarScopeHeight = if (maxHeight < 620.dp) 120.dp else 270.dp
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header + Compass Telemetry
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
                        text = "PHOSPHOR SCANNER",
                        style = MaterialTheme.typography.titleLarge,
                        color = PhosphorTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val compassText = when {
                        validCompassHeading != null ->
                            "HDG ${validCompassHeading.roundToInt()}° (${state.compass.source})"
                        !state.compass.isHardwareSensorAvailable ->
                            "NORTH-UP · COMPASS UNAVAILABLE"
                        state.compass.status == EvidenceStatus.STALE ->
                            "NORTH-UP · COMPASS UNRELIABLE"
                        else ->
                            "NORTH-UP · CALIBRATING COMPASS"
                    }
                    Text(
                        text = "${plottedTargets.size} PLOTTED / ${filteredObservations.size} FEED · $compassText",
                        style = MaterialTheme.typography.labelSmall,
                        color = PhosphorPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = { headingUpMode = !headingUpMode },
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .background(if (effectiveHeadingUp) PhosphorPrimary.copy(alpha = 0.2f) else PhosphorSurfaceElevated, CircleShape)
                            .testTag("radar_heading_mode_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Explore,
                            contentDescription = "Toggle Heading-Up Compass",
                            tint = if (effectiveHeadingUp) PhosphorPrimary else PhosphorCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            radarZoom = 1.0f
                            manualRotationDeg = 0f
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .background(PhosphorSurfaceElevated, CircleShape)
                            .testTag("radar_recenter_button")
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = "Return to Center", tint = PhosphorCyan, modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .background(PhosphorSurfaceElevated, CircleShape)
                            .testTag("radar_refresh_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh RF Observations", tint = PhosphorPrimary, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL", "CELLULAR", "WIFI", "BLE").forEach { filterKey ->
                    FilterChip(
                        selected = activeFilter == filterKey,
                        onClick = { onSetFilter(filterKey) },
                        label = { Text(filterKey, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PhosphorPrimary.copy(alpha = 0.2f),
                            selectedLabelColor = PhosphorPrimary
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("radar_filter_${filterKey.lowercase()}")
                    )
                }
            }

            // Interactive Circular Radar Scope (Pinch-to-Zoom + Rotation + Tap-to-Select)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(radarScopeHeight)
                    .clip(RoundedCornerShape(10.dp))
                    .background(PhosphorBgSecondary)
                    .border(1.dp, PhosphorBorder, RoundedCornerShape(10.dp))
                    .semantics {
                        contentDescription = "RF Radar Scope displaying ${filteredObservations.size} observations for filter $activeFilter"
                    }
                    .onSizeChanged { canvasSize = it }
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, rotation ->
                        val nextZoom = (radarZoom * zoom)
                        if (nextZoom.isFinite()) {
                            radarZoom = nextZoom.coerceIn(0.6f, 2.5f)
                        }
                        if (!effectiveHeadingUp && rotation.isFinite()) {
                            manualRotationDeg = (manualRotationDeg + rotation) % 360f
                        }
                    }
                }
                .pointerInput(plottedTargets, radarZoom, activeRotationOffset, canvasSize) {
                    detectTapGestures { tapOffset ->
                        if (canvasSize.width <= 0 || canvasSize.height <= 0) return@detectTapGestures
                        val centerX = canvasSize.width / 2f
                        val centerY = canvasSize.height / 2f
                        val maxRadius = ((minOf(canvasSize.width, canvasSize.height) / 2f) - 42f) * radarZoom
                        if (!maxRadius.isFinite() || maxRadius <= 1f) return@detectTapGestures

                        val hit = plottedTargets.minByOrNull { obs ->
                            val angle = obs.angleDegrees ?: return@minByOrNull Float.POSITIVE_INFINITY
                            val distNorm = obs.distanceNormalized ?: return@minByOrNull Float.POSITIVE_INFINITY
                            val angleDeg = angle + activeRotationOffset - 90f
                            val rad = Math.toRadians(angleDeg.toDouble()).toFloat()
                            val distPx = maxRadius * distNorm
                            val bx = centerX + (distPx * cos(rad))
                            val by = centerY + (distPx * sin(rad))
                            if (!bx.isFinite() || !by.isFinite()) Float.POSITIVE_INFINITY
                            else hypot(tapOffset.x - bx, tapOffset.y - by)
                        }

                        val hitAngle = hit?.angleDegrees
                        val hitDist = hit?.distanceNormalized
                        if (hit != null && hitAngle != null && hitDist != null) {
                            val angleDeg = hitAngle + activeRotationOffset - 90f
                            val rad = Math.toRadians(angleDeg.toDouble()).toFloat()
                            val distPx = maxRadius * hitDist
                            val bx = centerX + (distPx * cos(rad))
                            val by = centerY + (distPx * sin(rad))
                            if (bx.isFinite() && by.isFinite() && hypot(tapOffset.x - bx, tapOffset.y - by) <= 56f) {
                                onSelectObservation(hit)
                                if (hit.cellEntityId != null) {
                                    onSelectCellEntity(hit.cellEntityId)
                                }
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize().testTag("radar_canvas")) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxRadius = ((size.minDimension / 2f) - 18.dp.toPx()) * radarZoom
                if (!maxRadius.isFinite() || maxRadius <= 1f || !center.x.isFinite() || !center.y.isFinite()) {
                    return@Canvas
                }

                // Concentric rings
                listOf(0.25f, 0.5f, 0.75f, 1.0f).forEach { fraction ->
                    drawCircle(
                        color = PhosphorPrimary.copy(alpha = if (fraction == 1f) 0.3f else 0.14f),
                        radius = maxRadius * fraction,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )
                }

                // Crosshairs
                drawLine(
                    color = PhosphorBorder,
                    start = Offset(center.x, center.y - maxRadius),
                    end = Offset(center.x, center.y + maxRadius),
                    strokeWidth = 1f
                )
                drawLine(
                    color = PhosphorBorder,
                    start = Offset(center.x - maxRadius, center.y),
                    end = Offset(center.x + maxRadius, center.y),
                    strokeWidth = 1f
                )

                // Phosphor Sweep Line + Trailing Sector
                val sweepRad = Math.toRadians((sweepAngle - 90f).toDouble()).toFloat()
                val sweepEndX = center.x + (maxRadius * cos(sweepRad))
                val sweepEndY = center.y + (maxRadius * sin(sweepRad))

                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to Color.Transparent,
                        0.85f to Color.Transparent,
                        1.0f to PhosphorPrimary.copy(alpha = 0.22f),
                        center = center
                    ),
                    startAngle = sweepAngle - 135f,
                    sweepAngle = 45f,
                    useCenter = true,
                    topLeft = Offset(center.x - maxRadius, center.y - maxRadius),
                    size = androidx.compose.ui.geometry.Size(maxRadius * 2f, maxRadius * 2f)
                )

                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(PhosphorPrimary.copy(alpha = 0.9f), PhosphorPrimary.copy(alpha = 0.15f)),
                        start = center,
                        end = Offset(sweepEndX, sweepEndY)
                    ),
                    start = center,
                    end = Offset(sweepEndX, sweepEndY),
                    strokeWidth = 2.dp.toPx()
                )

                // Plot ONLY verified geolocated signal targets (zero fabricated angles/distances)
                plottedTargets.forEach { obs ->
                    val obsAngle = obs.angleDegrees ?: return@forEach
                    val obsDistNorm = obs.distanceNormalized ?: return@forEach
                    val angleDeg = obsAngle + activeRotationOffset - 90f
                    val angleRad = Math.toRadians(angleDeg.toDouble()).toFloat()
                    val distPx = maxRadius * obsDistNorm
                    val bx = center.x + (distPx * cos(angleRad))
                    val by = center.y + (distPx * sin(angleRad))
                    if (!bx.isFinite() || !by.isFinite()) return@forEach

                    val blipColor = when {
                        obs.technology == "NR" -> PhosphorPrimary
                        obs.technology == "LTE" -> PhosphorSecondaryGreen
                        else -> PhosphorAmber
                    }

                    val isSelected = selectedObservation?.id == obs.id ||
                        (obs.cellEntityId != null && obs.cellEntityId == selectedCellEntity?.id)

                    if (isSelected) {
                        drawCircle(
                            color = blipColor.copy(alpha = pulseAlpha * 0.45f),
                            radius = 15.dp.toPx(),
                            center = Offset(bx, by)
                        )
                        drawCircle(
                            color = PhosphorCyan,
                            radius = 11.dp.toPx(),
                            center = Offset(bx, by),
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }

                    if (obs.technology == "NR") {
                        val r = if (isSelected) 7.dp.toPx() else 5.dp.toPx()
                        val diamond = Path().apply {
                            moveTo(bx, by - r)
                            lineTo(bx + r, by)
                            lineTo(bx, by + r)
                            lineTo(bx - r, by)
                            close()
                        }
                        drawPath(path = diamond, color = blipColor)
                    } else {
                        drawCircle(
                            color = blipColor,
                            radius = if (isSelected) 6.dp.toPx() else 4.dp.toPx(),
                            center = Offset(bx, by)
                        )
                    }
                }

                // Device Center Marker
                drawCircle(color = PhosphorCyan, radius = 4.dp.toPx(), center = center)
                drawCircle(color = PhosphorTextPrimary, radius = 2.dp.toPx(), center = center)
            }

            // Cardinal Compass Markers (N / E / S / W)
            Text("N 0°", modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, color = PhosphorPrimary)
            Text("E 90°", modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp), style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)
            Text("S 180°", modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp), style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)
            Text("W 270°", modifier = Modifier.align(Alignment.CenterStart).padding(start = 4.dp), style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)

            // Legend & zoom corner badges (clear of cardinal markers)
            Text(
                text = "ZOOM ${"%.1f".format(radarZoom)}x",
                fontSize = 8.sp,
                fontFamily = JetBrainsMonoFontFamily,
                color = TextMuted,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            )
            Text(
                text = "VERIFIED GEO ONLY (${plottedTargets.size})",
                fontSize = 8.sp,
                fontFamily = JetBrainsMonoFontFamily,
                color = TextMuted,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            )
        }

        // Unified Selected CellEntity or RF Observation Detail Card
        if (selectedCellEntity != null) {
            val geo = GeospatialEngine.distanceAndBearingToCell(state.gps, selectedCellEntity)
            TacticalCard(
                title = "${selectedCellEntity.technology} · Cell ${selectedCellEntity.cellId ?: selectedCellEntity.pci ?: "N/A"}",
                icon = Icons.Default.CellTower,
                status = if (selectedCellEntity.locationVerificationStatus == LocationVerificationStatus.VERIFIED_EXTERNAL) {
                    EvidenceStatus.ACTIVE
                } else {
                    EvidenceStatus.ACTIVE_UNVERIFIED
                },
                action = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = onNavigateToMap,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("radar_focus_map_button")
                        ) {
                            Text("MAP", color = PhosphorPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = {
                                onSelectCellEntity(null)
                                onSelectObservation(null)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                        ) {
                            Text("CLOSE", color = PhosphorCyan, fontSize = 11.sp)
                        }
                    }
                }
            ) {
                TelemetryRow("MCC / MNC", "${selectedCellEntity.mcc ?: "--"} / ${selectedCellEntity.mnc ?: "--"}")
                TelemetryRow("PCI / TAC", "${selectedCellEntity.pci ?: "N/A"} / ${selectedCellEntity.areaCode ?: "N/A"}")
                TelemetryRow("Band / Channel", getBandDescription(selectedCellEntity.technology, selectedCellEntity.channelNumber))
                TelemetryRow(
                    "RSRP / RSRQ / SINR",
                    "${selectedCellEntity.rsrp ?: "--"} dBm · ${selectedCellEntity.rsrq ?: "--"} dB · ${selectedCellEntity.sinr ?: "--"} dB"
                )
                TelemetryRow(
                    "Distance & Bearing",
                    geo?.let { "${GeospatialEngine.formatDistanceMeters(it.first)} @ ${it.second.roundToInt()}°" }
                        ?: "UNKNOWN (TOWER UNLOCATED)",
                    accentColor = if (geo != null) PhosphorPrimary else PhosphorAmber
                )
                TelemetryRow(
                    "Tower Coordinates",
                    selectedCellEntity.coordinates?.let { "%.5f, %.5f".format(it.latitude, it.longitude) }
                        ?: "UNLOCATED OBSERVATION (NO COORDS)"
                )
                TelemetryRow("Observed / Source", "${selectedCellEntity.lastObservationTimestamp} · ${selectedCellEntity.confidenceLabel}")
                Spacer(modifier = Modifier.height(6.dp))
                SignalHistorySparkline(samples = selectedCellEntity.signalHistory)
            }
        } else if (selectedObservation != null) {
            TacticalCard(
                title = "Target Inspector: ${selectedObservation.label}",
                icon = Icons.Default.Adjust,
                action = {
                    TextButton(
                        onClick = { onSelectObservation(null) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("CLOSE", color = PhosphorCyan, fontSize = 11.sp)
                    }
                }
            ) {
                TelemetryRow("Domain", selectedObservation.category, accentColor = PhosphorCyan)
                TelemetryRow("Signal Strength", "${selectedObservation.signalDbm} dBm", accentColor = PhosphorPrimary)
                TelemetryRow("Details", selectedObservation.details)
                TelemetryRow("Observed", selectedObservation.timestamp)
            }
        }

        // Live Observation Feed with Loading & Empty states
        if (state.isRefreshing && filteredObservations.isEmpty()) {
            TacticalLoadingBanner(
                message = "Scanning RF spectrum for cellular, Wi-Fi & BLE targets...",
                modifier = Modifier.testTag("radar_loading_state")
            )
        }
        if (filteredObservations.isEmpty()) {
            Box(modifier = Modifier.weight(1f)) {
                TacticalEmptyState(
                    title = if (activeFilter == "ALL") "No RF Targets Observed" else "No $activeFilter Targets Observed",
                    description = "Ensure Location and Nearby Device permissions are enabled, or trigger a live hardware scan to populate radar blips.",
                    icon = Icons.Default.Radar,
                    accentColor = PhosphorCyan,
                    actionLabel = if (!state.isRefreshing) "SCAN RF" else null,
                    actionTestTag = "radar_empty_scan_button",
                    onAction = onRefresh,
                    modifier = Modifier.testTag("radar_empty_state")
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filteredObservations, key = { it.id }) { obs ->
                    val isSelected = selectedObservation?.id == obs.id ||
                        (obs.cellEntityId != null && obs.cellEntityId == selectedCellEntity?.id)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(PhosphorSurface)
                            .border(
                                width = if (isSelected) 1.5.dp else 0.5.dp,
                                color = if (isSelected) PhosphorPrimary else PhosphorBorder,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .clickable {
                                if (isSelected) {
                                    onSelectObservation(null)
                                    onSelectCellEntity(null)
                                } else {
                                    onSelectObservation(obs)
                                    if (obs.cellEntityId != null) {
                                        onSelectCellEntity(obs.cellEntityId)
                                    }
                                }
                            }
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
                                text = obs.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = PhosphorTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(obs.details)
                                    if (obs.distanceMeters != null) {
                                        append(" · ${GeospatialEngine.formatDistanceMeters(obs.distanceMeters)}")
                                    } else {
                                        append(" · UNLOCATED (NO COORDS)")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = PhosphorTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${obs.signalDbm} dBm",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (obs.category == "CELLULAR") PhosphorPrimary else PhosphorCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        }
    }
}
