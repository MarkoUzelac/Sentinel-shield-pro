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

    val compassHeadingDeg = state.compass.azimuthDegrees?.takeIf { it.isFinite() } ?: 0f
    val activeRotationOffset = if (headingUpMode) -compassHeadingDeg else manualRotationDeg

    // Build unified RadarObservations from CellEntity + Wi-Fi + BLE
    val observations = remember(state.cellEntities, state.wifi, state.ble, state.gps) {
        val list = mutableListOf<RadarObservation>()

        state.cellEntities.forEach { cell ->
            val geo = GeospatialEngine.distanceAndBearingToCell(state.gps, cell)
            val isVerified = geo != null && cell.locationVerificationStatus == LocationVerificationStatus.VERIFIED_EXTERNAL
            val angle = geo?.second ?: 0f
            val dbm = cell.signalDbm ?: -105
            val normalizedDist = geo?.first?.let { (it / 3000.0).toFloat().coerceIn(0.15f, 0.92f) } ?: 0f
            list += RadarObservation(
                id = "cell_${cell.id}",
                cellEntityId = cell.id,
                label = "${cell.technology} ${if (cell.registered) "SERVING" else "NEIGHBOR"} · CI ${cell.cellId ?: cell.pci ?: "?"}",
                category = "CELLULAR",
                technology = cell.technology,
                signalDbm = dbm,
                angleDegrees = angle,
                distanceNormalized = normalizedDist,
                isLocationVerified = isVerified,
                distanceMeters = geo?.first,
                details = "MCC ${cell.mcc ?: "--"} / MNC ${cell.mnc ?: "--"} · PCI ${cell.pci ?: "N/A"} · TAC ${cell.areaCode ?: "N/A"}",
                timestamp = cell.lastObservationTimestamp,
                rawPayload = cell
            )
        }

        state.wifi.nearbyScans.forEach { wifi ->
            val angle = 0f
            val dbm = wifi.rssi
            val normalizedDist = 0f
            list += RadarObservation(
                id = "wifi_${wifi.bssid}",
                cellEntityId = null,
                label = wifi.ssid.ifBlank { "Hidden SSID" },
                category = "WIFI",
                technology = "WI-FI",
                signalDbm = dbm,
                angleDegrees = angle,
                distanceNormalized = normalizedDist,
                isLocationVerified = false,
                distanceMeters = null,
                details = "BSSID ${wifi.bssid} · ${wifi.frequencyMhz} MHz",
                timestamp = state.wifi.capturedAt,
                rawPayload = wifi
            )
        }

        state.ble.devices.filter { it.rssi != null }.forEach { ble ->
            val dbm = ble.rssi ?: return@forEach
            val angle = 0f
            val normalizedDist = 0f
            list += RadarObservation(
                id = "ble_${ble.address}",
                cellEntityId = null,
                label = ble.name ?: "BLE ${ble.address.takeLast(5)}",
                category = "BLE",
                technology = "BLE",
                signalDbm = dbm,
                angleDegrees = angle,
                distanceNormalized = normalizedDist,
                isLocationVerified = false,
                distanceMeters = null,
                details = "MAC ${ble.address} · ${ble.type}${if (ble.isRandomizedAddress) " · RANDOMIZED" else ""}",
                timestamp = state.ble.capturedAt,
                rawPayload = ble
            )
        }

        list
    }

    val filteredObservations = remember(observations, activeFilter) {
        when (activeFilter) {
            "CELLULAR" -> observations.filter { it.category == "CELLULAR" }
            "WIFI" -> observations.filter { it.category == "WIFI" }
            "BLE" -> observations.filter { it.category == "BLE" }
            else -> observations
        }
    }

    val locatedObservations = remember(filteredObservations) {
        filteredObservations.filter { observation ->
            observation.category == "CELLULAR" &&
                observation.isLocationVerified &&
                observation.distanceMeters != null
        }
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
        modifier = modifier.fillMaxSize(),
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
                    val compassText = if (state.compass.azimuthDegrees != null) {
                        "HDG ${state.compass.azimuthDegrees.roundToInt()}° (${state.compass.source})"
                    } else {
                        "COMPASS: HARDWARE UNAVAILABLE"
                    }
                    Text(
                        text = "${filteredObservations.size} OBSERVATIONS · $compassText",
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
                            .background(if (headingUpMode) PhosphorPrimary.copy(alpha = 0.2f) else PhosphorSurfaceElevated, CircleShape)
                            .testTag("radar_heading_mode_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Explore,
                            contentDescription = "Toggle Heading-Up Compass",
                            tint = if (headingUpMode) PhosphorPrimary else PhosphorCyan,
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
                        contentDescription = "RF Radar Scope displaying ${locatedObservations.size} geolocated cellular targets for filter $activeFilter"
                    }
                    .onSizeChanged { canvasSize = it }
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, rotation ->
                        if (zoom.isFinite() && zoom > 0f) {
                            radarZoom = (radarZoom * zoom).takeIf { it.isFinite() }?.coerceIn(0.6f, 2.5f) ?: 1f
                        }
                        if (!headingUpMode && rotation.isFinite()) {
                            manualRotationDeg = (manualRotationDeg + rotation).takeIf { it.isFinite() }?.rem(360f) ?: 0f
                        }
                    }
                }
                .pointerInput(locatedObservations, radarZoom, activeRotationOffset, canvasSize) {
                    detectTapGestures { tapOffset ->
                        if (canvasSize.width == 0 || canvasSize.height == 0) return@detectTapGestures
                        val centerX = canvasSize.width / 2f
                        val centerY = canvasSize.height / 2f
                        val rawMaxRadius = ((minOf(canvasSize.width, canvasSize.height) / 2f) - 42f) * radarZoom
                        val maxRadius = if (rawMaxRadius.isFinite()) rawMaxRadius.coerceAtLeast(0f) else 0f

                        val hit = locatedObservations.minByOrNull { obs ->
                            val angleDeg = (obs.angleDegrees + activeRotationOffset - 90f)
                                .takeIf { it.isFinite() } ?: -90f
                            val rad = Math.toRadians(angleDeg.toDouble()).toFloat()
                            val normalizedDistance = obs.distanceNormalized.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.5f
                            val distPx = maxRadius * normalizedDistance
                            val bx = centerX + (distPx * cos(rad))
                            val by = centerY + (distPx * sin(rad))
                            hypot(tapOffset.x - bx, tapOffset.y - by)
                        }

                        if (hit != null) {
                            val angleDeg = (hit.angleDegrees + activeRotationOffset - 90f)
                                .takeIf { it.isFinite() } ?: -90f
                            val rad = Math.toRadians(angleDeg.toDouble()).toFloat()
                            val normalizedDistance = hit.distanceNormalized.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.5f
                            val distPx = maxRadius * normalizedDistance
                            val bx = centerX + (distPx * cos(rad))
                            val by = centerY + (distPx * sin(rad))
                            if (hypot(tapOffset.x - bx, tapOffset.y - by) <= 56f) {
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
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val rawMaxRadius = ((size.minDimension / 2f) - 18.dp.toPx()) * radarZoom
                val maxRadius = if (rawMaxRadius.isFinite()) rawMaxRadius.coerceAtLeast(0f) else 0f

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

                // Plot only externally geolocated cellular targets with a valid device GPS fix.
                locatedObservations.forEach { obs ->
                    val angleDeg = (obs.angleDegrees + activeRotationOffset - 90f)
                        .takeIf { it.isFinite() } ?: -90f
                    val angleRad = Math.toRadians(angleDeg.toDouble()).toFloat()
                    val normalizedDistance = obs.distanceNormalized.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.5f
                    val distPx = maxRadius * normalizedDistance
                    val bx = center.x + (distPx * cos(angleRad))
                    val by = center.y + (distPx * sin(angleRad))

                    val blipColor = when {
                        obs.technology == "NR" -> PhosphorPrimary
                        obs.technology == "LTE" -> PhosphorSecondaryGreen
                        obs.category == "CELLULAR" -> PhosphorAmber
                        obs.category == "WIFI" -> PhosphorCyan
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

                    // Distinct marker style for 5G NR (diamond), LTE (filled circle), Unlocated (hollow ring)
                    if (obs.technology == "NR") {
                        val r = if (isSelected) 7.dp.toPx() else 5.dp.toPx()
                        val diamond = Path().apply {
                            moveTo(bx, by - r)
                            lineTo(bx + r, by)
                            lineTo(bx, by + r)
                            lineTo(bx - r, by)
                            close()
                        }
                        drawPath(
                            path = diamond,
                            color = blipColor,
                            style = if (obs.isLocationVerified) androidx.compose.ui.graphics.drawscope.Fill else Stroke(width = 2.dp.toPx())
                        )
                    } else if (obs.category == "CELLULAR" && !obs.isLocationVerified) {
                        drawCircle(
                            color = blipColor,
                            radius = if (isSelected) 6.dp.toPx() else 4.5.dp.toPx(),
                            center = Offset(bx, by),
                            style = Stroke(width = 2.dp.toPx())
                        )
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

            if (locatedObservations.isEmpty()) {
                Text(
                    text = "NO GEO-VERIFIED CELL BEARINGS\\nSIGNAL-ONLY OBSERVATIONS REMAIN IN FEED",
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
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
                text = "PLOT = VERIFIED CELL COORDS ONLY",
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
                    description = "The scope plots only cellular cells with externally verified coordinates and a valid device GPS fix. Wi-Fi, BLE and unlocated cell observations remain available in the signal feed without invented bearings or distances.",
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
                                    } else if (obs.category == "CELLULAR") {
                                        append(" · UNLOCATED")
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
