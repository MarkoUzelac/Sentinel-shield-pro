package com.uzylabs.sentinelshield.prosec.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.uzylabs.sentinelshield.prosec.model.*
import com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyFinding
import com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyRiskLevel
import com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyType
import com.uzylabs.sentinelshield.prosec.telemetry.GeospatialEngine
import com.uzylabs.sentinelshield.prosec.telemetry.getBandDescription
import com.uzylabs.sentinelshield.prosec.ui.components.*
import com.uzylabs.sentinelshield.prosec.ui.theme.*
import com.uzylabs.sentinelshield.prosec.viewmodel.RadarObservation
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private val TEST_IMSI_MCCS = setOf("001", "000", "999")
private val UNENCRYPTED_CIPHERS = setOf("A5/0", "NULL", "NONE", "UNENCRYPTED")

/**
 * Maps live Cellular, Wi-Fi, and BLE observations for Radar IQ, correlating IMSI-catcher / cell
 * anomaly heuristics and real capture geolocation without ever synthesizing target bearings.
 */
fun buildRadarObservations(
    cellEntities: List<CellEntity>,
    wifi: WifiEvidence,
    ble: BleEvidence,
    gps: GpsEvidence,
    anomalies: List<CellAnomalyFinding> = emptyList()
): List<RadarObservation> {
    val list = mutableListOf<RadarObservation>()
    val validCaptureGps = gps.status != EvidenceStatus.UNAVAILABLE &&
        gps.latitude != null &&
        gps.longitude != null &&
        GeospatialEngine.isValidCoordinate(gps.latitude, gps.longitude)
    val captureLat = if (validCaptureGps) gps.latitude else null
    val captureLon = if (validCaptureGps) gps.longitude else null
    val captureAccuracy = if (validCaptureGps) gps.accuracyMeters else null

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

        val correlated = correlateAnomaliesForCell(cell, anomalies)
        val cipherUpper = cell.cipheringAlgorithm?.trim()?.uppercase(Locale.US)
        val isUnencrypted = !cell.isCipheringEncrypted || (cipherUpper != null && UNENCRYPTED_CIPHERS.contains(cipherUpper))
        val isTestMcc = cell.registered && cell.mcc?.trim() in TEST_IMSI_MCCS
        val isLegacy2g = cell.registered && (cell.technology == "GSM" || cell.technology == "CDMA")

        val intrinsicRisk = when {
            isUnencrypted || isTestMcc -> CellAnomalyRiskLevel.CRITICAL_ANOMALY
            isLegacy2g -> CellAnomalyRiskLevel.HIGH_ANOMALY
            else -> CellAnomalyRiskLevel.NORMAL
        }
        val heuristicRisk = correlated.maxByOrNull { it.riskLevel.severityOrder }?.riskLevel ?: CellAnomalyRiskLevel.NORMAL
        val finalRisk = if (intrinsicRisk.severityOrder >= heuristicRisk.severityOrder) intrinsicRisk else heuristicRisk

        val findingNotes = buildList {
            if (isUnencrypted) {
                add("Unencrypted Air-Interface (${cell.cipheringAlgorithm ?: "A5/0 Null Cipher"})")
            }
            if (isTestMcc) {
                add("Reserved / Test MCC Broadcast (${cell.mcc})")
            }
            if (isLegacy2g && !isUnencrypted) {
                add("Legacy 2G ${cell.technology} Radio Fallback")
            }
            correlated.forEach { add("${it.title} [${it.riskLevel.displayName}]") }
        }.distinct()

        val cipherLabel = cell.cipheringAlgorithm?.takeIf { it.isNotBlank() }
            ?: if (cell.isCipheringEncrypted) "ENCRYPTED (NAS/AS)" else "A5/0 UNENCRYPTED"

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
            rawPayload = cell,
            anomalyRisk = finalRisk,
            anomalyFindings = findingNotes,
            towerLatitude = cell.coordinates?.latitude,
            towerLongitude = cell.coordinates?.longitude,
            captureLatitude = captureLat,
            captureLongitude = captureLon,
            captureAccuracyMeters = captureAccuracy,
            cipheringStatus = cipherLabel
        )
    }

    wifi.nearbyScans.forEach { ap ->
        val securitySummary = when {
            ap.capabilities.contains("WPA3", ignoreCase = true) || ap.capabilities.contains("SAE", ignoreCase = true) -> "WPA3"
            ap.capabilities.contains("WPA2", ignoreCase = true) || ap.capabilities.contains("RSN", ignoreCase = true) -> "WPA2"
            ap.capabilities.contains("WPA", ignoreCase = true) -> "WPA"
            ap.capabilities.contains("WEP", ignoreCase = true) -> "WEP (WEAK)"
            else -> "OPEN"
        }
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
            details = "BSSID ${ap.bssid} · ${ap.frequencyMhz} MHz · $securitySummary",
            timestamp = wifi.capturedAt,
            rawPayload = ap,
            anomalyRisk = CellAnomalyRiskLevel.NORMAL,
            captureLatitude = captureLat,
            captureLongitude = captureLon,
            captureAccuracyMeters = captureAccuracy,
            cipheringStatus = securitySummary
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
            details = buildString {
                append("MAC ${device.address} · ${device.deviceCategory}")
                device.beaconProtocol?.let { append(" · $it") }
                if (device.isRandomizedAddress) append(" · RANDOMIZED")
            },
            timestamp = ble.capturedAt,
            rawPayload = device,
            anomalyRisk = CellAnomalyRiskLevel.NORMAL,
            captureLatitude = captureLat,
            captureLongitude = captureLon,
            captureAccuracyMeters = captureAccuracy,
            cipheringStatus = if (device.bondState == "BONDED") "BONDED" else "ADVERTISING"
        )
    }

    return list
}

private fun correlateAnomaliesForCell(
    cell: CellEntity,
    anomalies: List<CellAnomalyFinding>
): List<CellAnomalyFinding> {
    if (anomalies.isEmpty()) return emptyList()
    val cellIdStr = cell.cellId?.toString()
    return anomalies.filter { finding ->
        val evidence = finding.technicalEvidence
        val matchesCellId = cellIdStr != null && (
            evidence.contains("Cell ID: $cellIdStr") ||
                evidence.contains("Cell ID: $cellIdStr,") ||
                evidence.contains(cellIdStr)
            )
        val matchesServingContext = cell.registered && when (finding.type) {
            CellAnomalyType.RESERVED_TEST_MCC_MNC -> cell.mcc != null && evidence.contains("MCC: ${cell.mcc}")
            CellAnomalyType.UNENCRYPTED_OR_NULL_CIPHER -> !cell.isCipheringEncrypted || cell.technology == "GSM"
            CellAnomalyType.FORCED_2G_DOWNGRADE -> cell.technology == "GSM" || cell.technology == "CDMA"
            CellAnomalyType.ANOMALOUS_TAC_SHIFT,
            CellAnomalyType.UNEXPECTED_COUNTRY_SHIFT,
            CellAnomalyType.RAPID_HANDOVER_THRASHING -> true
            else -> matchesCellId
        }
        matchesCellId || matchesServingContext
    }
}

fun selectPlottedRadarTargets(observations: List<RadarObservation>): List<RadarObservation> =
    observations.filter { obs ->
        obs.isLocationVerified &&
            obs.angleDegrees?.isFinite() == true &&
            obs.distanceNormalized?.isFinite() == true &&
            obs.distanceMeters?.isFinite() == true
    }

@OptIn(ExperimentalMaterial3Api::class)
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
    cellAnomalies: List<CellAnomalyFinding> = emptyList(),
    cellAnomalyRisk: CellAnomalyRiskLevel = CellAnomalyRiskLevel.NORMAL,
    onNavigateToAnomalies: () -> Unit = {},
    onOpenPermissions: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var radarZoom by remember { mutableFloatStateOf(1.0f) }
    var manualRotationDeg by remember { mutableFloatStateOf(0f) }
    var headingUpMode by remember { mutableStateOf(false) }
    var isImmersiveMode by remember { mutableStateOf(false) }
    var showDetailSheet by remember { mutableStateOf(false) }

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

    val observations = remember(state.cellEntities, state.wifi, state.ble, state.gps, cellAnomalies) {
        buildRadarObservations(
            cellEntities = state.cellEntities,
            wifi = state.wifi,
            ble = state.ble,
            gps = state.gps,
            anomalies = cellAnomalies
        )
    }

    val anomalousObservations = remember(observations) {
        observations.filter {
            (it.anomalyRisk?.severityOrder ?: 0) >= CellAnomalyRiskLevel.HIGH_ANOMALY.severityOrder
        }
    }

    val highestRadarRisk = remember(cellAnomalyRisk, anomalousObservations) {
        val obsMax = anomalousObservations.maxByOrNull { it.anomalyRisk?.severityOrder ?: 0 }?.anomalyRisk
            ?: CellAnomalyRiskLevel.NORMAL
        if (obsMax.severityOrder >= cellAnomalyRisk.severityOrder) obsMax else cellAnomalyRisk
    }

    val filteredObservations = remember(observations, activeFilter) {
        when (activeFilter) {
            "CELLULAR" -> observations.filter { it.category == "CELLULAR" }
            "WIFI" -> observations.filter { it.category == "WIFI" }
            "BLE" -> observations.filter { it.category == "BLE" }
            "THREATS" -> observations.filter {
                (it.anomalyRisk?.severityOrder ?: 0) >= CellAnomalyRiskLevel.HIGH_ANOMALY.severityOrder
            }
            else -> observations
        }
    }

    val plottedTargets = remember(filteredObservations) {
        selectPlottedRadarTargets(filteredObservations)
    }

    val reducedMotion = LocalReducedMotion.current
    val sweepAngle: Float
    val pulseAlpha: Float
    val pulseScale: Float
    val sonarWave: Float
    if (reducedMotion) {
        sweepAngle = 45f
        pulseAlpha = 0.65f
        pulseScale = 1.0f
        sonarWave = 0f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "PhosphorRadar")
        val animatedSweep by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "SweepAngle"
        )
        val animatedPulseAlpha by infiniteTransition.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.90f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "SelectedPulse"
        )
        val animatedPulseScale by infiniteTransition.animateFloat(
            initialValue = 0.88f,
            targetValue = 1.24f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "PulseScale"
        )
        val animatedSonar by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "SonarWave"
        )
        sweepAngle = animatedSweep
        pulseAlpha = animatedPulseAlpha
        pulseScale = animatedPulseScale
        sonarWave = animatedSonar
    }

    val handleTargetTapped: (RadarObservation) -> Unit = { hit ->
        onSelectObservation(hit)
        if (hit.cellEntityId != null) {
            onSelectCellEntity(hit.cellEntityId)
        } else {
            onSelectCellEntity(null)
        }
        showDetailSheet = true
    }

    if (showDetailSheet) {
        BackHandler { showDetailSheet = false }
    } else if (isImmersiveMode) {
        BackHandler { isImmersiveMode = false }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("radar_screen_root"),
        contentAlignment = Alignment.TopCenter
    ) {
        val radarScopeHeight = if (maxHeight < 620.dp) 150.dp else 260.dp
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header + Compass & Immersive Toggle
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
                        text = "PHOSPHOR RADAR IQ",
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

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = { isImmersiveMode = true },
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .background(PhosphorSurfaceElevated, CircleShape)
                            .border(0.8.dp, PhosphorBorder, CircleShape)
                            .testTag("radar_immersive_toggle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fullscreen,
                            contentDescription = "Enter Immersive Radar Sweep",
                            tint = PhosphorPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { headingUpMode = !headingUpMode },
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .background(if (effectiveHeadingUp) PhosphorPrimary.copy(alpha = 0.18f) else PhosphorSurfaceElevated, CircleShape)
                            .border(0.8.dp, if (effectiveHeadingUp) PhosphorPrimary.copy(alpha = 0.65f) else PhosphorBorder, CircleShape)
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
                            .border(0.8.dp, PhosphorBorder, CircleShape)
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
                            .border(0.8.dp, PhosphorBorder, CircleShape)
                            .testTag("radar_refresh_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh RF Observations", tint = PhosphorPrimary, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Live IMSI-Catcher / Cell Anomaly Alert HUD Banner on Radar
            if (highestRadarRisk.severityOrder >= CellAnomalyRiskLevel.HIGH_ANOMALY.severityOrder) {
                val primaryAnomalyTarget = anomalousObservations.maxByOrNull { it.anomalyRisk?.severityOrder ?: 0 }
                RadarAnomalyAlertBanner(
                    riskLevel = highestRadarRisk,
                    finding = cellAnomalies.maxByOrNull { it.riskLevel.severityOrder },
                    anomalousCount = anomalousObservations.size,
                    hasUnlocatedAnomaly = anomalousObservations.any { !it.isLocationVerified },
                    pulseAlpha = pulseAlpha,
                    onInspectTarget = {
                        if (primaryAnomalyTarget != null) {
                            handleTargetTapped(primaryAnomalyTarget)
                        } else {
                            onNavigateToAnomalies()
                        }
                    },
                    onOpenAnomalyLog = onNavigateToAnomalies
                )
            }

            // Domain Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL", "CELLULAR", "WIFI", "BLE", "THREATS").forEach { filterKey ->
                    val count = when (filterKey) {
                        "CELLULAR" -> observations.count { it.category == "CELLULAR" }
                        "WIFI" -> observations.count { it.category == "WIFI" }
                        "BLE" -> observations.count { it.category == "BLE" }
                        "THREATS" -> anomalousObservations.size
                        else -> observations.size
                    }
                    val chipAccent = when {
                        filterKey == "THREATS" && highestRadarRisk == CellAnomalyRiskLevel.CRITICAL_ANOMALY -> PhosphorRed
                        filterKey == "THREATS" && highestRadarRisk == CellAnomalyRiskLevel.HIGH_ANOMALY -> PhosphorOrange
                        else -> PhosphorPrimary
                    }
                    FilterChip(
                        selected = activeFilter == filterKey,
                        onClick = { onSetFilter(filterKey) },
                        label = {
                            Text(
                                text = "$filterKey ($count)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = PhosphorSurface,
                            labelColor = PhosphorTextSecondary,
                            selectedContainerColor = chipAccent.copy(alpha = 0.18f),
                            selectedLabelColor = chipAccent
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = activeFilter == filterKey,
                            borderColor = PhosphorBorder,
                            selectedBorderColor = chipAccent.copy(alpha = 0.65f)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("radar_filter_${filterKey.lowercase()}")
                    )
                }
            }

            // Interactive Circular Radar Scope
            RadarScopeCanvas(
                plottedTargets = plottedTargets,
                filteredCount = filteredObservations.size,
                activeFilter = activeFilter,
                highestRisk = highestRadarRisk,
                selectedObservation = selectedObservation,
                selectedCellEntity = selectedCellEntity,
                sweepAngle = sweepAngle,
                pulseAlpha = pulseAlpha,
                pulseScale = pulseScale,
                sonarWave = sonarWave,
                radarZoom = radarZoom,
                activeRotationOffset = activeRotationOffset,
                effectiveHeadingUp = effectiveHeadingUp,
                onZoomChange = { radarZoom = it },
                onRotationChange = { manualRotationDeg = it },
                onDotTapped = handleTargetTapped,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(radarScopeHeight)
            )

            // Compact Selected Target Lock Card (with Map & Sheet Inspector triggers)
            if (selectedCellEntity != null) {
                val geo = GeospatialEngine.distanceAndBearingToCell(state.gps, selectedCellEntity)
                val matchedObs = selectedObservation ?: observations.firstOrNull { it.cellEntityId == selectedCellEntity.id }
                val targetRisk = matchedObs?.anomalyRisk ?: CellAnomalyRiskLevel.NORMAL
                val targetRiskAccent = when (targetRisk) {
                    CellAnomalyRiskLevel.CRITICAL_ANOMALY -> PhosphorRed
                    CellAnomalyRiskLevel.HIGH_ANOMALY -> PhosphorOrange
                    CellAnomalyRiskLevel.ELEVATED_RISK -> PhosphorAmber
                    else -> null
                }
                TacticalCard(
                    title = "${selectedCellEntity.technology} · Cell ${selectedCellEntity.cellId ?: selectedCellEntity.pci ?: "N/A"}",
                    icon = if (targetRisk.severityOrder >= CellAnomalyRiskLevel.HIGH_ANOMALY.severityOrder) Icons.Default.Warning else Icons.Default.CellTower,
                    status = when {
                        targetRisk.severityOrder >= CellAnomalyRiskLevel.HIGH_ANOMALY.severityOrder -> EvidenceStatus.ERROR
                        selectedCellEntity.locationVerificationStatus == LocationVerificationStatus.VERIFIED_EXTERNAL -> EvidenceStatus.ACTIVE
                        else -> EvidenceStatus.ACTIVE_UNVERIFIED
                    },
                    action = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = { showDetailSheet = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .testTag("radar_open_sheet_button")
                            ) {
                                Text("GEO INFO", color = PhosphorPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            TextButton(
                                onClick = onNavigateToMap,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .testTag("radar_focus_map_button")
                            ) {
                                Text("MAP", color = PhosphorCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            TextButton(
                                onClick = {
                                    showDetailSheet = false
                                    onSelectCellEntity(null)
                                    onSelectObservation(null)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("CLOSE", color = PhosphorTextSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                ) {
                    if (targetRisk.severityOrder >= CellAnomalyRiskLevel.HIGH_ANOMALY.severityOrder && targetRiskAccent != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(targetRiskAccent.copy(alpha = 0.14f + (pulseAlpha * 0.05f)))
                                .border(0.9.dp, targetRiskAccent.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(targetRiskAccent.copy(alpha = pulseAlpha))
                            )
                            Text(
                                text = if (targetRisk == CellAnomalyRiskLevel.CRITICAL_ANOMALY) {
                                    "IMSI CRITICAL · ${selectedCellEntity.cipheringAlgorithm ?: "Suspicious Base Station"}"
                                } else {
                                    "HIGH IMSI RISK · ${matchedObs?.details ?: "Anomalous Tower Behavior"}"
                                },
                                fontSize = 10.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = targetRiskAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    TelemetryRow("MCC / MNC · TAC", "${selectedCellEntity.mcc ?: "--"} / ${selectedCellEntity.mnc ?: "--"} · ${selectedCellEntity.areaCode ?: "N/A"}")
                    TelemetryRow(
                        "Distance & Azimuth",
                        geo?.let { "${GeospatialEngine.formatDistanceMeters(it.first)} @ ${it.second.roundToInt()}° (${compassCardinal(it.second)})" }
                            ?: "UNLOCATED OBSERVATION",
                        accentColor = if (geo != null) PhosphorPrimary else PhosphorAmber
                    )
                    if (selectedCellEntity.coordinates != null) {
                        TelemetryRow(
                            "Tower Geo",
                            "%.5f, %.5f".format(selectedCellEntity.coordinates.latitude, selectedCellEntity.coordinates.longitude),
                            accentColor = PhosphorCyan
                        )
                    }
                }
            } else if (selectedObservation != null) {
                val obsRisk = selectedObservation.anomalyRisk ?: CellAnomalyRiskLevel.NORMAL
                val obsRiskAccent = when (obsRisk) {
                    CellAnomalyRiskLevel.CRITICAL_ANOMALY -> PhosphorRed
                    CellAnomalyRiskLevel.HIGH_ANOMALY -> PhosphorOrange
                    CellAnomalyRiskLevel.ELEVATED_RISK -> PhosphorAmber
                    else -> null
                }
                TacticalCard(
                    title = "Target Locked: ${selectedObservation.label}",
                    icon = if (obsRisk.severityOrder >= CellAnomalyRiskLevel.HIGH_ANOMALY.severityOrder) Icons.Default.Warning else Icons.Default.Adjust,
                    status = if (obsRisk.severityOrder >= CellAnomalyRiskLevel.HIGH_ANOMALY.severityOrder) EvidenceStatus.ERROR else EvidenceStatus.ACTIVE,
                    action = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = { showDetailSheet = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .testTag("radar_open_sheet_button")
                            ) {
                                Text("GEO INFO", color = PhosphorPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            TextButton(
                                onClick = {
                                    showDetailSheet = false
                                    onSelectObservation(null)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("CLOSE", color = PhosphorCyan, fontSize = 11.sp)
                            }
                        }
                    }
                ) {
                    if (obsRisk.severityOrder >= CellAnomalyRiskLevel.HIGH_ANOMALY.severityOrder && obsRiskAccent != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(obsRiskAccent.copy(alpha = 0.14f + (pulseAlpha * 0.05f)))
                                .border(0.9.dp, obsRiskAccent.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(obsRiskAccent.copy(alpha = pulseAlpha))
                            )
                            Text(
                                text = if (obsRisk == CellAnomalyRiskLevel.CRITICAL_ANOMALY) "IMSI CRITICAL INDICATOR" else "HIGH ANOMALY RISK",
                                fontSize = 10.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = obsRiskAccent
                            )
                        }
                    }
                    TelemetryRow("Signal", "${selectedObservation.signalDbm} dBm · ${selectedObservation.details}")
                    if (selectedObservation.captureLatitude != null && selectedObservation.captureLongitude != null) {
                        TelemetryRow(
                            "Capture GPS",
                            "%.5f, %.5f".format(selectedObservation.captureLatitude, selectedObservation.captureLongitude),
                            accentColor = PhosphorCyan
                        )
                    }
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
                val context = androidx.compose.ui.platform.LocalContext.current
                val scanReadiness = com.uzylabs.sentinelshield.prosec.ui.components.evaluateRfScanReadiness(context)
                val needsPermissions = activeFilter != "THREATS" &&
                    (!scanReadiness.hasLocationPermission || !scanReadiness.isLocationServicesEnabled) &&
                    onOpenPermissions != null
                Box(modifier = Modifier.weight(1f)) {
                    TacticalEmptyState(
                        title = when {
                            activeFilter == "THREATS" -> "No Threats Observed"
                            !scanReadiness.hasLocationPermission -> "Location Permission Required"
                            !scanReadiness.isLocationServicesEnabled -> "Location Services Disabled"
                            activeFilter == "ALL" -> "No RF Targets Observed"
                            else -> "No $activeFilter Targets Observed"
                        },
                        description = when {
                            activeFilter == "THREATS" ->
                                "No active IMSI-catcher or cellular anomaly signatures flagged in current RF captures."
                            !scanReadiness.hasLocationPermission ->
                                "Grant ACCESS_FINE_LOCATION in Command > Permissions to populate live cellular, Wi-Fi, and BLE radar targets."
                            !scanReadiness.isLocationServicesEnabled ->
                                "System Location Services are disabled. Open Command > Permissions or enable Location to scan RF targets."
                            else ->
                                "Ensure Location and Nearby Device permissions are enabled, or trigger a live hardware scan to populate radar blips."
                        },
                        icon = if (activeFilter == "THREATS") Icons.Default.Shield else Icons.Default.Radar,
                        accentColor = when {
                            activeFilter == "THREATS" -> PhosphorSecondaryGreen
                            needsPermissions -> PhosphorAmber
                            else -> PhosphorCyan
                        },
                        actionLabel = when {
                            needsPermissions -> "OPEN PERMISSIONS"
                            !state.isRefreshing && activeFilter != "THREATS" -> "SCAN RF"
                            else -> null
                        },
                        actionTestTag = if (needsPermissions) "radar_empty_permissions_button" else "radar_empty_scan_button",
                        onAction = if (needsPermissions) onOpenPermissions else onRefresh,
                        modifier = Modifier.testTag("radar_empty_state")
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredObservations, key = { it.id }) { obs ->
                        val isSelected = selectedObservation?.id == obs.id ||
                            (obs.cellEntityId != null && obs.cellEntityId == selectedCellEntity?.id)
                        RadarObservationFeedRow(
                            obs = obs,
                            isSelected = isSelected,
                            onClick = { handleTargetTapped(obs) }
                        )
                    }
                }
            }
        }
    }

    // Immersive Full-Screen Phosphor Radar Sweep Mode
    if (isImmersiveMode) {
        Dialog(
            onDismissRequest = { isImmersiveMode = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PhosphorBgPrimary)
                    .testTag("radar_immersive_dialog"),
                color = PhosphorBgPrimary
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Floating Immersive HUD Top Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(PhosphorSurface)
                            .border(1.dp, PhosphorBorder, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("radar_immersive_hud"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "IMMERSIVE AZIMUTH SWEEP",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = PhosphorPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("${plottedTargets.size} PLOTTED · ")
                                    if (validCompassHeading != null) {
                                        append("HDG ${validCompassHeading.roundToInt()}° ${compassCardinal(validCompassHeading)}")
                                    } else {
                                        append("NORTH-UP MODE")
                                    }
                                },
                                fontSize = 10.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = PhosphorCyan,
                                maxLines = 1
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { headingUpMode = !headingUpMode },
                                modifier = Modifier
                                    .size(48.dp)
                                    .minimumInteractiveComponentSize()
                                    .background(if (effectiveHeadingUp) PhosphorPrimary.copy(alpha = 0.2f) else PhosphorBgSecondary, CircleShape)
                            ) {
                                Icon(Icons.Default.Explore, contentDescription = "Toggle Compass Heading-Up", tint = if (effectiveHeadingUp) PhosphorPrimary else PhosphorCyan)
                            }
                            IconButton(
                                onClick = {
                                    radarZoom = 1.0f
                                    manualRotationDeg = 0f
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .minimumInteractiveComponentSize()
                                    .background(PhosphorBgSecondary, CircleShape)
                            ) {
                                Icon(Icons.Default.MyLocation, contentDescription = "Recenter Radar", tint = PhosphorCyan)
                            }
                            IconButton(
                                onClick = onRefresh,
                                modifier = Modifier
                                    .size(48.dp)
                                    .minimumInteractiveComponentSize()
                                    .background(PhosphorBgSecondary, CircleShape)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Refresh Sweep", tint = PhosphorPrimary)
                            }
                            IconButton(
                                onClick = { isImmersiveMode = false },
                                modifier = Modifier
                                    .size(48.dp)
                                    .minimumInteractiveComponentSize()
                                    .background(PhosphorRed.copy(alpha = 0.18f), CircleShape)
                                    .testTag("radar_immersive_exit_button")
                            ) {
                                Icon(Icons.Default.FullscreenExit, contentDescription = "Exit Immersive Radar", tint = PhosphorTextPrimary)
                            }
                        }
                    }

                    if (highestRadarRisk.severityOrder >= CellAnomalyRiskLevel.HIGH_ANOMALY.severityOrder) {
                        val primaryAnomalyTarget = anomalousObservations.maxByOrNull { it.anomalyRisk?.severityOrder ?: 0 }
                        RadarAnomalyAlertBanner(
                            riskLevel = highestRadarRisk,
                            finding = cellAnomalies.maxByOrNull { it.riskLevel.severityOrder },
                            anomalousCount = anomalousObservations.size,
                            hasUnlocatedAnomaly = anomalousObservations.any { !it.isLocationVerified },
                            pulseAlpha = pulseAlpha,
                            onInspectTarget = {
                                if (primaryAnomalyTarget != null) {
                                    handleTargetTapped(primaryAnomalyTarget)
                                } else {
                                    isImmersiveMode = false
                                    onNavigateToAnomalies()
                                }
                            },
                            onOpenAnomalyLog = {
                                isImmersiveMode = false
                                onNavigateToAnomalies()
                            }
                        )
                    }

                    // Full-Viewport Radar Scope
                    RadarScopeCanvas(
                        plottedTargets = plottedTargets,
                        filteredCount = filteredObservations.size,
                        activeFilter = activeFilter,
                        highestRisk = highestRadarRisk,
                        selectedObservation = selectedObservation,
                        selectedCellEntity = selectedCellEntity,
                        sweepAngle = sweepAngle,
                        pulseAlpha = pulseAlpha,
                        pulseScale = pulseScale,
                        sonarWave = sonarWave,
                        radarZoom = radarZoom,
                        activeRotationOffset = activeRotationOffset,
                        effectiveHeadingUp = effectiveHeadingUp,
                        onZoomChange = { radarZoom = it },
                        onRotationChange = { manualRotationDeg = it },
                        onDotTapped = handleTargetTapped,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )

                    // Bottom Azimuth Tracking Bar
                    val lockedEntity = selectedCellEntity
                    val lockedObs = selectedObservation
                    val lockedGeo = lockedEntity?.let { GeospatialEngine.distanceAndBearingToCell(state.gps, it) }
                    val lockedRisk = (lockedObs?.anomalyRisk
                        ?: observations.firstOrNull { it.cellEntityId == lockedEntity?.id }?.anomalyRisk)
                        ?: CellAnomalyRiskLevel.NORMAL
                    val lockedRiskAccent = when (lockedRisk) {
                        CellAnomalyRiskLevel.CRITICAL_ANOMALY -> PhosphorRed
                        CellAnomalyRiskLevel.HIGH_ANOMALY -> PhosphorOrange
                        else -> null
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(lockedRiskAccent?.copy(alpha = 0.1f) ?: PhosphorSurface)
                            .border(
                                width = if (lockedRiskAccent != null) 1.2.dp else 1.dp,
                                color = when {
                                    lockedRiskAccent != null -> lockedRiskAccent.copy(alpha = 0.55f + (pulseAlpha * 0.35f))
                                    lockedEntity != null || lockedObs != null -> PhosphorCyan
                                    else -> PhosphorBorder
                                },
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable(enabled = lockedEntity != null || lockedObs != null) { showDetailSheet = true }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (lockedRiskAccent != null) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(lockedRiskAccent.copy(alpha = 0.22f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (lockedRisk == CellAnomalyRiskLevel.CRITICAL_ANOMALY) "IMSI CRITICAL" else "HIGH RISK",
                                            fontSize = 9.sp,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Black,
                                            color = lockedRiskAccent
                                        )
                                    }
                                }
                                Text(
                                    text = when {
                                        lockedEntity != null -> "LOCKED: ${lockedEntity.technology} · CI ${lockedEntity.cellId ?: lockedEntity.pci ?: "N/A"}"
                                        lockedObs != null -> "LOCKED: ${lockedObs.label}"
                                        else -> "TAP ANY SCAN DOT TO INSPECT GEOLOCATION & SIGNAL"
                                    },
                                    fontSize = 11.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = lockedRiskAccent ?: if (lockedEntity != null || lockedObs != null) PhosphorPrimary else PhosphorTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = when {
                                    lockedGeo != null -> "AZIMUTH ${lockedGeo.second.roundToInt()}° (${compassCardinal(lockedGeo.second)}) · DIST ${GeospatialEngine.formatDistanceMeters(lockedGeo.first)}"
                                    lockedObs?.angleDegrees != null && lockedObs.distanceMeters != null ->
                                        "AZIMUTH ${lockedObs.angleDegrees.roundToInt()}° · DIST ${GeospatialEngine.formatDistanceMeters(lockedObs.distanceMeters)}"
                                    else -> "Pinch to zoom · Rotate to adjust azimuth offset"
                                },
                                fontSize = 10.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = PhosphorCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (lockedEntity != null || lockedObs != null) {
                            TextButton(
                                onClick = { showDetailSheet = true },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("GEO INFO", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = lockedRiskAccent ?: PhosphorPrimary)
                            }
                        }
                    }
                }
            }
        }
    }

    // Live Base Station / Signal Target Detail Sheet (Bottom Sheet)
    if (showDetailSheet && (selectedCellEntity != null || selectedObservation != null)) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val resolvedSheetObservation = selectedObservation
            ?: selectedCellEntity?.let { ce -> observations.firstOrNull { it.cellEntityId == ce.id } }
        ModalBottomSheet(
            onDismissRequest = { showDetailSheet = false },
            sheetState = sheetState,
            containerColor = PhosphorSurface,
            contentColor = PhosphorTextPrimary,
            modifier = Modifier.testTag("radar_detail_sheet")
        ) {
            RadarTargetDetailSheetContent(
                cellEntity = selectedCellEntity,
                observation = resolvedSheetObservation,
                gps = state.gps,
                compassHeading = validCompassHeading,
                pulseAlpha = pulseAlpha,
                onViewOnMap = {
                    showDetailSheet = false
                    isImmersiveMode = false
                    onNavigateToMap()
                },
                onViewAnomalies = {
                    showDetailSheet = false
                    isImmersiveMode = false
                    onNavigateToAnomalies()
                },
                onClose = { showDetailSheet = false }
            )
        }
    }
}

@Composable
private fun RadarAnomalyAlertBanner(
    riskLevel: CellAnomalyRiskLevel,
    finding: CellAnomalyFinding?,
    anomalousCount: Int,
    hasUnlocatedAnomaly: Boolean,
    pulseAlpha: Float,
    onInspectTarget: () -> Unit,
    onOpenAnomalyLog: () -> Unit
) {
    val isCritical = riskLevel == CellAnomalyRiskLevel.CRITICAL_ANOMALY
    val accentColor = if (isCritical) PhosphorRed else PhosphorOrange
    val badgeTitle = if (isCritical) {
        "IMSI CATCHER / CRITICAL CELL ANOMALY"
    } else {
        "HIGH CELLULAR ANOMALY RISK"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accentColor.copy(alpha = 0.14f + (pulseAlpha * 0.06f)),
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.2.dp, accentColor.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
            .testTag("radar_imsi_alert_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isCritical) Icons.Default.CrisisAlert else Icons.Default.Warning,
                        contentDescription = badgeTitle,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = badgeTitle,
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Black,
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(finding?.title ?: "$anomalousCount suspicious radio observation(s)")
                            if (hasUnlocatedAnomaly) append(" · UNLOCATED TARGET")
                        },
                        fontSize = 10.sp,
                        color = PhosphorTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onInspectTarget,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("radar_anomaly_inspect_button")
                ) {
                    Text("INSPECT", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accentColor)
                }
                TextButton(
                    onClick = onOpenAnomalyLog,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("radar_anomaly_log_button")
                ) {
                    Text("LOG", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PhosphorCyan)
                }
            }
        }
    }
}

@Composable
private fun RadarObservationFeedRow(
    obs: RadarObservation,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val risk = obs.anomalyRisk ?: CellAnomalyRiskLevel.NORMAL
    val riskColor = when (risk) {
        CellAnomalyRiskLevel.CRITICAL_ANOMALY -> PhosphorRed
        CellAnomalyRiskLevel.HIGH_ANOMALY -> PhosphorOrange
        CellAnomalyRiskLevel.ELEVATED_RISK -> PhosphorAmber
        else -> null
    }
    val borderColor = when {
        isSelected -> PhosphorPrimary
        riskColor != null -> riskColor.copy(alpha = 0.72f)
        else -> PhosphorBorder.copy(alpha = 0.75f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (riskColor != null) riskColor.copy(alpha = 0.08f) else PhosphorSurface)
            .border(
                width = if (isSelected || riskColor != null) 1.2.dp else 0.8.dp,
                color = borderColor,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("radar_feed_item_${obs.id}"),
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
                if (riskColor != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(riskColor.copy(alpha = 0.2f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (risk == CellAnomalyRiskLevel.CRITICAL_ANOMALY) "IMSI RISK" else "HIGH RISK",
                            fontSize = 8.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Black,
                            color = riskColor
                        )
                    }
                }
                Text(
                    text = obs.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = riskColor ?: PhosphorTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = buildString {
                    append(obs.details)
                    if (obs.distanceMeters != null && obs.angleDegrees != null) {
                        append(" · ${GeospatialEngine.formatDistanceMeters(obs.distanceMeters)} @ ${obs.angleDegrees.roundToInt()}°")
                    } else if (obs.captureLatitude != null && obs.captureLongitude != null) {
                        append(" · GPS ${"%.4f".format(obs.captureLatitude)}, ${"%.4f".format(obs.captureLongitude)}")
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
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "${obs.signalDbm} dBm",
                style = MaterialTheme.typography.bodySmall,
                color = riskColor ?: if (obs.category == "CELLULAR") PhosphorPrimary else PhosphorCyan,
                fontWeight = FontWeight.Bold
            )
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = riskColor ?: PhosphorTextSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun RadarScopeCanvas(
    plottedTargets: List<RadarObservation>,
    filteredCount: Int,
    activeFilter: String,
    highestRisk: CellAnomalyRiskLevel,
    selectedObservation: RadarObservation?,
    selectedCellEntity: CellEntity?,
    sweepAngle: Float,
    pulseAlpha: Float,
    pulseScale: Float,
    sonarWave: Float,
    radarZoom: Float,
    activeRotationOffset: Float,
    effectiveHeadingUp: Boolean,
    onZoomChange: (Float) -> Unit,
    onRotationChange: (Float) -> Unit,
    onDotTapped: (RadarObservation) -> Unit,
    modifier: Modifier = Modifier
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val latestOnDotTapped by rememberUpdatedState(onDotTapped)
    val density = LocalDensity.current
    val marginPx = with(density) { 20.dp.toPx() }
    val hitRadiusPx = maxOf(56f, with(density) { 28.dp.toPx() })

    val scopeBorderColor = when (highestRisk) {
        CellAnomalyRiskLevel.CRITICAL_ANOMALY -> PhosphorRed.copy(alpha = 0.55f + (pulseAlpha * 0.25f))
        CellAnomalyRiskLevel.HIGH_ANOMALY -> PhosphorOrange.copy(alpha = 0.55f + (pulseAlpha * 0.22f))
        else -> PhosphorBorder.copy(alpha = 0.85f)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        PhosphorSurfaceElevated.copy(alpha = 0.58f),
                        PhosphorBgSecondary,
                        PhosphorBgPrimary
                    )
                )
            )
            .border(1.1.dp, scopeBorderColor, RoundedCornerShape(18.dp))
            .semantics {
                contentDescription = "RF Radar Scope displaying $filteredCount observations for filter $activeFilter"
            }
            .onSizeChanged { canvasSize = it }
            .pointerInput(effectiveHeadingUp, radarZoom) {
                detectTransformGestures { _, _, zoom, rotation ->
                    val nextZoom = radarZoom * zoom
                    if (nextZoom.isFinite()) {
                        onZoomChange(nextZoom.coerceIn(0.6f, 2.5f))
                    }
                    if (!effectiveHeadingUp && rotation.isFinite()) {
                        onRotationChange((activeRotationOffset + rotation) % 360f)
                    }
                }
            }
            .pointerInput(plottedTargets, radarZoom, activeRotationOffset, canvasSize) {
                detectTapGestures { tapOffset ->
                    if (canvasSize.width <= 0 || canvasSize.height <= 0) return@detectTapGestures
                    val centerX = canvasSize.width / 2f
                    val centerY = canvasSize.height / 2f
                    val maxRadius = ((minOf(canvasSize.width, canvasSize.height) / 2f) - marginPx) * radarZoom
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
                        if (bx.isFinite() && by.isFinite() && hypot(tapOffset.x - bx, tapOffset.y - by) <= hitRadiusPx) {
                            latestOnDotTapped(hit)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val palette = LocalSentinelPalette.current
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("radar_canvas")
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = ((size.minDimension / 2f) - 20.dp.toPx()) * radarZoom
            if (!maxRadius.isFinite() || maxRadius <= 1f || !center.x.isFinite() || !center.y.isFinite()) {
                return@Canvas
            }

            // Expanding ambient sonar pulse wave from center
            if (sonarWave > 0.02f) {
                drawCircle(
                    color = palette.cyan.copy(alpha = (1f - sonarWave) * 0.22f),
                    radius = (maxRadius * sonarWave).coerceAtLeast(1f),
                    center = center,
                    style = Stroke(width = 1.4.dp.toPx())
                )
            }

            // Concentric range rings
            listOf(0.25f, 0.5f, 0.75f, 1.0f).forEach { fraction ->
                drawCircle(
                    color = palette.primary.copy(alpha = if (fraction == 1f) 0.36f else 0.14f),
                    radius = maxRadius * fraction,
                    center = center,
                    style = Stroke(width = if (fraction == 1f) 1.5.dp.toPx() else 1.dp.toPx())
                )
            }

            // Outer azimuth compass degree ticks every 15 deg (major ticks every 30 deg)
            for (deg in 0 until 360 step 15) {
                val rad = Math.toRadians((deg + activeRotationOffset - 90f).toDouble()).toFloat()
                val isMajor = deg % 30 == 0
                val innerR = maxRadius - if (isMajor) 8.dp.toPx() else 4.dp.toPx()
                drawLine(
                    color = palette.primary.copy(alpha = if (isMajor) 0.48f else 0.22f),
                    start = Offset(center.x + innerR * cos(rad), center.y + innerR * sin(rad)),
                    end = Offset(center.x + maxRadius * cos(rad), center.y + maxRadius * sin(rad)),
                    strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx()
                )
            }

            // Cardinal Crosshairs
            drawLine(
                color = palette.border,
                start = Offset(center.x, center.y - maxRadius),
                end = Offset(center.x, center.y + maxRadius),
                strokeWidth = 1f
            )
            drawLine(
                color = palette.border,
                start = Offset(center.x - maxRadius, center.y),
                end = Offset(center.x + maxRadius, center.y),
                strokeWidth = 1f
            )

            // Rotating Phosphor Sweep Sector Trail + Leading Beam (locked together via Canvas rotation)
            rotate(degrees = sweepAngle - 90f, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to Color.Transparent,
                        0.76f to Color.Transparent,
                        0.84f to palette.cyan.copy(alpha = 0.08f),
                        0.94f to palette.primary.copy(alpha = 0.22f),
                        1.0f to palette.primary.copy(alpha = 0.36f),
                        center = center
                    ),
                    startAngle = -78f,
                    sweepAngle = 78f,
                    useCenter = true,
                    topLeft = Offset(center.x - maxRadius, center.y - maxRadius),
                    size = Size(maxRadius * 2f, maxRadius * 2f)
                )

                val beamEnd = Offset(center.x + maxRadius, center.y)
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(palette.primary.copy(alpha = 0.32f), palette.cyan.copy(alpha = 0.14f)),
                        start = center,
                        end = beamEnd
                    ),
                    start = center,
                    end = beamEnd,
                    strokeWidth = 4.dp.toPx()
                )
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(palette.primary, palette.cyan.copy(alpha = 0.55f)),
                        start = center,
                        end = beamEnd
                    ),
                    start = center,
                    end = beamEnd,
                    strokeWidth = 1.8.dp.toPx()
                )
            }

            // Plot verified geolocated signal targets (Critical = Red, High = Orange, Elevated = Amber, NR = Primary, LTE = SecondaryGreen)
            plottedTargets.forEach { obs ->
                val obsAngle = obs.angleDegrees ?: return@forEach
                val obsDistNorm = obs.distanceNormalized ?: return@forEach
                val targetCompassScreenAngle = ((obsAngle + activeRotationOffset) % 360f + 360f) % 360f
                val angleDeg = targetCompassScreenAngle - 90f
                val angleRad = Math.toRadians(angleDeg.toDouble()).toFloat()
                val distPx = maxRadius * obsDistNorm
                val bx = center.x + (distPx * cos(angleRad))
                val by = center.y + (distPx * sin(angleRad))
                if (!bx.isFinite() || !by.isFinite()) return@forEach

                val risk = obs.anomalyRisk ?: CellAnomalyRiskLevel.NORMAL
                val blipColor = when {
                    risk == CellAnomalyRiskLevel.CRITICAL_ANOMALY -> PhosphorRed
                    risk == CellAnomalyRiskLevel.HIGH_ANOMALY -> PhosphorOrange
                    risk == CellAnomalyRiskLevel.ELEVATED_RISK -> PhosphorAmber
                    obs.technology == "NR" -> palette.primary
                    obs.technology == "LTE" -> palette.secondaryGreen
                    else -> PhosphorAmber
                }

                // Always-on pulsing anomaly halo for Orange (High) / Red (Critical) IMSI-catcher risks
                if (risk == CellAnomalyRiskLevel.CRITICAL_ANOMALY || risk == CellAnomalyRiskLevel.HIGH_ANOMALY) {
                    val baseHaloRadius = if (risk == CellAnomalyRiskLevel.CRITICAL_ANOMALY) 16.dp.toPx() else 13.dp.toPx()
                    drawCircle(
                        color = blipColor.copy(alpha = pulseAlpha * 0.38f),
                        radius = baseHaloRadius * pulseScale,
                        center = Offset(bx, by)
                    )
                    drawCircle(
                        color = blipColor.copy(alpha = 0.85f),
                        radius = 10.dp.toPx(),
                        center = Offset(bx, by),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }

                // Sweep-triggered phosphor echo ping when sweep passes this target's azimuth
                val sweepDelta = (((sweepAngle - targetCompassScreenAngle) % 360f) + 360f) % 360f
                if (sweepDelta in 0f..55f) {
                    val progress = sweepDelta / 55f
                    drawCircle(
                        color = blipColor.copy(alpha = (1f - progress) * 0.65f),
                        radius = (6.dp.toPx() + progress * 14.dp.toPx()),
                        center = Offset(bx, by),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }

                val isSelected = selectedObservation?.id == obs.id ||
                    (obs.cellEntityId != null && obs.cellEntityId == selectedCellEntity?.id)

                if (isSelected) {
                    drawLine(
                        color = palette.cyan.copy(alpha = 0.78f),
                        start = center,
                        end = Offset(bx, by),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                    drawCircle(
                        color = blipColor.copy(alpha = pulseAlpha * 0.45f),
                        radius = 15.dp.toPx() * pulseScale,
                        center = Offset(bx, by)
                    )
                    drawCircle(
                        color = palette.cyan,
                        radius = 12.dp.toPx(),
                        center = Offset(bx, by),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }

                if (obs.technology == "NR" || risk == CellAnomalyRiskLevel.CRITICAL_ANOMALY) {
                    val r = if (isSelected) 7.5.dp.toPx() else 5.5.dp.toPx()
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
                        radius = if (isSelected) 6.5.dp.toPx() else 4.5.dp.toPx(),
                        center = Offset(bx, by)
                    )
                }
            }

            // Device Center Marker with smooth pulsing halo
            drawCircle(color = palette.cyan.copy(alpha = pulseAlpha * 0.28f), radius = 10.dp.toPx() * pulseScale, center = center)
            drawCircle(color = palette.cyan, radius = 4.5.dp.toPx(), center = center)
            drawCircle(color = palette.textPrimary, radius = 2.dp.toPx(), center = center)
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
            text = "VERIFIED GEO (${plottedTargets.size})",
            fontSize = 8.sp,
            fontFamily = JetBrainsMonoFontFamily,
            color = TextMuted,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadarLegendDot("5G", PhosphorPrimary)
            RadarLegendDot("LTE", PhosphorSecondaryGreen)
            RadarLegendDot("RISK", PhosphorOrange)
            RadarLegendDot("IMSI", PhosphorRed)
        }
    }
}

@Composable
private fun RadarLegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontSize = 8.sp,
            fontFamily = JetBrainsMonoFontFamily,
            color = PhosphorTextSecondary
        )
    }
}

@Composable
private fun RadarTargetDetailSheetContent(
    cellEntity: CellEntity?,
    observation: RadarObservation?,
    gps: GpsEvidence,
    compassHeading: Float?,
    pulseAlpha: Float,
    onViewOnMap: () -> Unit,
    onViewAnomalies: () -> Unit,
    onClose: () -> Unit
) {
    val obsRisk = observation?.anomalyRisk ?: CellAnomalyRiskLevel.NORMAL
    val anomalyAccent = when (obsRisk) {
        CellAnomalyRiskLevel.CRITICAL_ANOMALY -> PhosphorRed
        CellAnomalyRiskLevel.HIGH_ANOMALY -> PhosphorOrange
        else -> PhosphorAmber
    }
    val statusDotColor = when {
        obsRisk == CellAnomalyRiskLevel.CRITICAL_ANOMALY -> PhosphorRed
        obsRisk == CellAnomalyRiskLevel.HIGH_ANOMALY -> PhosphorOrange
        cellEntity?.registered == true -> PhosphorPrimary
        else -> PhosphorCyan
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (obsRisk.severityOrder >= CellAnomalyRiskLevel.HIGH_ANOMALY.severityOrder) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(anomalyAccent.copy(alpha = 0.12f + (pulseAlpha * 0.05f)))
                    .border(1.1.dp, anomalyAccent.copy(alpha = 0.65f + (pulseAlpha * 0.25f)), RoundedCornerShape(14.dp))
                    .padding(14.dp)
                    .testTag("radar_sheet_anomaly_warning"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(anomalyAccent.copy(alpha = 0.45f + (pulseAlpha * 0.55f)))
                    )
                    Text(
                        text = if (obsRisk == CellAnomalyRiskLevel.CRITICAL_ANOMALY) {
                            "CRITICAL IMSI-CATCHER / CELL ANOMALY"
                        } else {
                            "HIGH RISK CELLULAR ANOMALY"
                        },
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Black,
                        color = anomalyAccent
                    )
                }
                val findingsText = observation?.anomalyFindings?.takeIf { it.isNotEmpty() }?.joinToString("\n• ", prefix = "• ")
                    ?: "Unencrypted air interface or anomalous tracking area signature."
                Text(
                    text = findingsText,
                    fontSize = 11.sp,
                    color = PhosphorTextPrimary
                )
            }
        }

        if (cellEntity != null) {
            val geo = GeospatialEngine.distanceAndBearingToCell(gps, cellEntity)
            val bearingDeg = geo?.second ?: observation?.angleDegrees
            val distanceMeters = geo?.first ?: observation?.distanceMeters

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusDotColor.copy(alpha = 0.45f + (pulseAlpha * 0.55f)))
                        )
                        Text(
                            text = "${cellEntity.technology} BASE STATION",
                            style = MaterialTheme.typography.labelSmall,
                            color = PhosphorCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Cell ID ${cellEntity.cellId ?: cellEntity.pci ?: "N/A"}",
                        style = MaterialTheme.typography.titleLarge,
                        color = PhosphorTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                StatusBadge(
                    status = if (cellEntity.locationVerificationStatus == LocationVerificationStatus.VERIFIED_EXTERNAL) {
                        EvidenceStatus.ACTIVE
                    } else {
                        EvidenceStatus.ACTIVE_UNVERIFIED
                    }
                )
            }

            // Azimuth & Range Banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                PhosphorSurfaceElevated,
                                PhosphorBgSecondary
                            )
                        )
                    )
                    .border(1.dp, PhosphorPrimary.copy(alpha = 0.34f), RoundedCornerShape(16.dp))
                    .padding(14.dp)
                    .testTag("radar_sheet_azimuth"),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("TRUE AZIMUTH", fontSize = 9.sp, fontFamily = JetBrainsMonoFontFamily, color = TextMuted)
                    Text(
                        text = bearingDeg?.let { "${it.roundToInt()}° ${compassCardinal(it)}" } ?: "UNLOCATED",
                        fontSize = 18.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (bearingDeg != null) PhosphorPrimary else PhosphorAmber
                    )
                    if (bearingDeg != null && compassHeading != null) {
                        val rel = relativeBearingDelta(bearingDeg, compassHeading)
                        Text(
                            text = "REL ${if (rel >= 0) "+${rel.roundToInt()}" else "${rel.roundToInt()}"}° FROM HDG",
                            fontSize = 10.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = PhosphorCyan
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("RANGE", fontSize = 9.sp, fontFamily = JetBrainsMonoFontFamily, color = TextMuted)
                    Text(
                        text = distanceMeters?.let { GeospatialEngine.formatDistanceMeters(it) } ?: "N/A",
                        fontSize = 18.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = PhosphorCyan
                    )
                    Text(
                        text = if (cellEntity.registered) "SERVING CELL" else "NEIGHBOR CELL",
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = PhosphorSecondaryGreen
                    )
                }
            }

            // Precision Geolocation Panel
            GeolocationDetailCard(
                targetCoords = cellEntity.coordinates,
                captureLat = observation?.captureLatitude ?: gps.latitude,
                captureLon = observation?.captureLongitude ?: gps.longitude,
                captureAccuracyMeters = observation?.captureAccuracyMeters ?: gps.accuracyMeters
            )

            // Grouped Radio Metrics Surface
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PhosphorSurfaceElevated.copy(alpha = 0.72f))
                    .border(1.dp, PhosphorBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                TelemetryRow("MCC / MNC", "${cellEntity.mcc ?: "--"} / ${cellEntity.mnc ?: "--"}")
                TelemetryRow("TAC / LAC · PCI", "${cellEntity.areaCode ?: "N/A"} · ${cellEntity.pci ?: "N/A"}")
                TelemetryRow("eNodeB / NCI", "${cellEntity.eNodeBId ?: cellEntity.cellId ?: "N/A"}")
                TelemetryRow("Band / Channel", getBandDescription(cellEntity.technology, cellEntity.channelNumber))
                TelemetryRow(
                    "RSRP / RSSI",
                    "${cellEntity.rsrp ?: "--"} dBm · ${(cellEntity.rssi ?: cellEntity.signalDbm) ?: "--"} dBm",
                    accentColor = PhosphorPrimary
                )
                TelemetryRow(
                    "RSRQ / SINR",
                    "${cellEntity.rsrq ?: "--"} dB · ${cellEntity.sinr ?: "--"} dB"
                )
                TelemetryRow(
                    "Air Ciphering",
                    observation?.cipheringStatus ?: if (cellEntity.isCipheringEncrypted) "ENCRYPTED (NAS/AS)" else "A5/0 UNENCRYPTED",
                    accentColor = if (!cellEntity.isCipheringEncrypted || cellEntity.technology == "GSM") PhosphorRed else PhosphorSecondaryGreen
                )
                TelemetryRow("Observed / Provenance", "${cellEntity.lastObservationTimestamp} · ${cellEntity.confidenceLabel}")
            }

            SignalHistorySparkline(samples = cellEntity.signalHistory)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onViewOnMap,
                    colors = ButtonDefaults.buttonColors(containerColor = PhosphorPrimary, contentColor = PhosphorBgPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("radar_sheet_map_button")
                ) {
                    Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("VIEW ON MAP", fontWeight = FontWeight.Bold)
                }
                if (obsRisk.severityOrder >= CellAnomalyRiskLevel.HIGH_ANOMALY.severityOrder) {
                    OutlinedButton(
                        onClick = onViewAnomalies,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("radar_sheet_anomalies_button")
                    ) {
                        Text("ANOMALIES", fontWeight = FontWeight.Bold, color = anomalyAccent)
                    }
                } else {
                    OutlinedButton(
                        onClick = onClose,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("radar_sheet_close_button")
                    ) {
                        Text("CLOSE", fontWeight = FontWeight.Bold, color = PhosphorCyan)
                    }
                }
            }
            if (obsRisk.severityOrder >= CellAnomalyRiskLevel.HIGH_ANOMALY.severityOrder) {
                OutlinedButton(
                    onClick = onClose,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("radar_sheet_close_button")
                ) {
                    Text("CLOSE", fontWeight = FontWeight.Bold, color = PhosphorCyan)
                }
            }
        } else if (observation != null) {
            Text(
                text = "${observation.category} TARGET",
                style = MaterialTheme.typography.labelSmall,
                color = PhosphorCyan,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = observation.label,
                style = MaterialTheme.typography.titleLarge,
                color = PhosphorTextPrimary,
                fontWeight = FontWeight.Bold
            )

            GeolocationDetailCard(
                targetCoords = null,
                captureLat = observation.captureLatitude ?: gps.latitude,
                captureLon = observation.captureLongitude ?: gps.longitude,
                captureAccuracyMeters = observation.captureAccuracyMeters ?: gps.accuracyMeters
            )

            TelemetryRow("Signal Strength", "${observation.signalDbm} dBm", accentColor = PhosphorPrimary)
            TelemetryRow("Security / Link", observation.cipheringStatus ?: "OBSERVED")
            TelemetryRow("Details", observation.details)
            TelemetryRow("Observed", observation.timestamp)

            OutlinedButton(
                onClick = onClose,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .testTag("radar_sheet_close_button")
            ) {
                Text("CLOSE", fontWeight = FontWeight.Bold, color = PhosphorCyan)
            }
        }
    }
}

@Composable
private fun GeolocationDetailCard(
    targetCoords: CellCoordinates?,
    captureLat: Double?,
    captureLon: Double?,
    captureAccuracyMeters: Float?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PhosphorSurfaceElevated)
            .border(1.dp, PhosphorCyan.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("radar_sheet_geolocation"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.MyLocation,
                contentDescription = null,
                tint = PhosphorCyan,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "GEOLOCATION TELEMETRY",
                fontSize = 10.sp,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = PhosphorCyan
            )
        }
        TelemetryRow(
            label = "Target Coordinates",
            value = targetCoords?.let {
                "%.5f, %.5f (${it.source})".format(it.latitude, it.longitude)
            } ?: "UNLOCATED (NO VERIFIED COORDS)",
            accentColor = if (targetCoords != null) PhosphorPrimary else PhosphorAmber
        )
        TelemetryRow(
            label = "Device Capture GPS",
            value = if (captureLat != null && captureLon != null && GeospatialEngine.isValidCoordinate(captureLat, captureLon)) {
                buildString {
                    append("%.5f, %.5f".format(captureLat, captureLon))
                    captureAccuracyMeters?.let { append(" (±${it.roundToInt()} m)") }
                }
            } else {
                "GPS FIX UNAVAILABLE"
            },
            accentColor = if (captureLat != null && captureLon != null) PhosphorSecondaryGreen else TextMuted
        )
    }
}

private fun compassCardinal(degrees: Float): String {
    val norm = ((degrees % 360f) + 360f) % 360f
    return when {
        norm < 22.5f || norm >= 337.5f -> "N"
        norm < 67.5f -> "NE"
        norm < 112.5f -> "E"
        norm < 157.5f -> "SE"
        norm < 202.5f -> "S"
        norm < 247.5f -> "SW"
        norm < 292.5f -> "W"
        else -> "NW"
    }
}

private fun relativeBearingDelta(targetBearing: Float, heading: Float): Float {
    var delta = (targetBearing - heading) % 360f
    if (delta > 180f) delta -= 360f
    if (delta < -180f) delta += 360f
    return delta
}
