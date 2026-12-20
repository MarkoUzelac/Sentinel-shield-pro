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
import com.uzylabs.sentinelshield.prosec.model.CellEntity
import com.uzylabs.sentinelshield.prosec.model.CellEvidence
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.SentinelSystemState
import com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyFinding
import com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyRiskLevel
import com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyType
import com.uzylabs.sentinelshield.prosec.telemetry.evaluateSignalQuality
import com.uzylabs.sentinelshield.prosec.telemetry.getBandDescription
import com.uzylabs.sentinelshield.prosec.ui.components.*
import com.uzylabs.sentinelshield.prosec.ui.theme.*
import java.util.Locale

private val TOWER_TEST_IMSI_MCCS = setOf("001", "000", "999")
private val TOWER_UNENCRYPTED_CIPHERS = setOf("A5/0", "NULL", "NONE", "UNENCRYPTED")

private data class TowerImsiAssessment(
    val riskLevel: CellAnomalyRiskLevel,
    val accentColor: Color?,
    val badgeLabel: String?,
    val findings: List<String>,
    val cipherLabel: String
)

private fun assessTowerImsiRisk(
    cell: CellEvidence,
    entity: CellEntity?,
    anomalies: List<CellAnomalyFinding>
): TowerImsiAssessment {
    val cipherUpper = entity?.cipheringAlgorithm?.trim()?.uppercase(Locale.US)
    val isUnencrypted = entity?.let {
        !it.isCipheringEncrypted || (cipherUpper != null && TOWER_UNENCRYPTED_CIPHERS.contains(cipherUpper))
    } ?: false
    val isTestMcc = cell.mcc?.trim() in TOWER_TEST_IMSI_MCCS
    val isLegacy2g = cell.registered && (cell.technology == "GSM" || cell.technology == "CDMA")

    val cellIdStr = cell.cellId?.toString()
    val correlated = anomalies.filter { finding ->
        val ev = finding.technicalEvidence
        val matchesCell = cellIdStr != null && ev.contains(cellIdStr)
        val matchesServing = cell.registered && when (finding.type) {
            CellAnomalyType.RESERVED_TEST_MCC_MNC -> cell.mcc != null && ev.contains("MCC: ${cell.mcc}")
            CellAnomalyType.UNENCRYPTED_OR_NULL_CIPHER -> isUnencrypted || cell.technology == "GSM"
            CellAnomalyType.FORCED_2G_DOWNGRADE -> cell.technology == "GSM" || cell.technology == "CDMA"
            CellAnomalyType.ANOMALOUS_TAC_SHIFT,
            CellAnomalyType.UNEXPECTED_COUNTRY_SHIFT,
            CellAnomalyType.RAPID_HANDOVER_THRASHING -> true
            else -> matchesCell
        }
        matchesCell || matchesServing
    }

    val intrinsicRisk = when {
        isUnencrypted || isTestMcc -> CellAnomalyRiskLevel.CRITICAL_ANOMALY
        isLegacy2g -> CellAnomalyRiskLevel.HIGH_ANOMALY
        else -> CellAnomalyRiskLevel.NORMAL
    }
    val heuristicRisk = correlated.maxByOrNull { it.riskLevel.severityOrder }?.riskLevel ?: CellAnomalyRiskLevel.NORMAL
    val finalRisk = if (intrinsicRisk.severityOrder >= heuristicRisk.severityOrder) intrinsicRisk else heuristicRisk

    val notes = buildList {
        if (isUnencrypted) add("Unencrypted air-interface (${entity?.cipheringAlgorithm ?: "A5/0 Null Cipher"})")
        if (isTestMcc) add("Reserved / Test MCC broadcast (${cell.mcc})")
        if (isLegacy2g && !isUnencrypted) add("Legacy 2G ${cell.technology} downgrade / weak ciphering")
        correlated.forEach { add("${it.title} [${it.riskLevel.displayName}]") }
    }.distinct()

    val accent = when (finalRisk) {
        CellAnomalyRiskLevel.CRITICAL_ANOMALY -> PhosphorRed
        CellAnomalyRiskLevel.HIGH_ANOMALY -> PhosphorOrange
        CellAnomalyRiskLevel.ELEVATED_RISK -> PhosphorAmber
        CellAnomalyRiskLevel.LOW_RISK, CellAnomalyRiskLevel.NORMAL -> null
    }
    val badge = when (finalRisk) {
        CellAnomalyRiskLevel.CRITICAL_ANOMALY -> "IMSI CRITICAL"
        CellAnomalyRiskLevel.HIGH_ANOMALY -> "HIGH IMSI RISK"
        CellAnomalyRiskLevel.ELEVATED_RISK -> "ELEVATED"
        CellAnomalyRiskLevel.LOW_RISK, CellAnomalyRiskLevel.NORMAL -> null
    }
    val cipherLabel = entity?.cipheringAlgorithm?.takeIf { it.isNotBlank() }
        ?: if (entity?.isCipheringEncrypted != false && !isLegacy2g) "ENCRYPTED (NAS/AS)" else "A5/0 / LEGACY 2G"

    return TowerImsiAssessment(
        riskLevel = finalRisk,
        accentColor = accent,
        badgeLabel = badge,
        findings = notes,
        cipherLabel = cipherLabel
    )
}

@Composable
fun CellTowersScreen(
    state: SentinelSystemState,
    selectedCell: CellEvidence?,
    onSelectCell: (CellEvidence?) -> Unit,
    onRefresh: () -> Unit,
    onStartRfBandScan: () -> Unit = {},
    onStopRfBandScan: () -> Unit = {},
    cellAnomalies: List<CellAnomalyFinding> = emptyList(),
    cellAnomalyRisk: CellAnomalyRiskLevel = CellAnomalyRiskLevel.NORMAL,
    onNavigateToAnomalies: () -> Unit = {},
    onOpenPermissions: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val servingCell = state.cellular.servingCell
    val neighborCells = state.cellular.neighborCells
    val servingAssessment = servingCell?.let { cell ->
        val matchedEntity = state.cellEntities.firstOrNull {
            (cell.cellId != null && it.cellId == cell.cellId) || (it.registered && it.technology == cell.technology)
        }
        assessTowerImsiRisk(cell, matchedEntity, cellAnomalies)
    }
    val neighborAssessments = neighborCells.map { cell ->
        val matchedEntity = state.cellEntities.firstOrNull {
            cell.cellId != null && it.cellId == cell.cellId && it.technology == cell.technology
        }
        assessTowerImsiRisk(cell, matchedEntity, cellAnomalies)
    }
    val highestTowerRisk = listOfNotNull(
        cellAnomalyRisk,
        servingAssessment?.riskLevel,
        neighborAssessments.maxByOrNull { it.riskLevel.severityOrder }?.riskLevel
    ).maxByOrNull { it.severityOrder } ?: CellAnomalyRiskLevel.NORMAL

    val reducedMotion = LocalReducedMotion.current
    val pulseAlpha: Float
    val pulseScale: Float
    if (reducedMotion) {
        pulseAlpha = 0.65f
        pulseScale = 1.0f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "CellTowerPulse")
        val animatedAlpha by infiniteTransition.animateFloat(
            initialValue = 0.28f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "TowerPulseAlpha"
        )
        val animatedScale by infiniteTransition.animateFloat(
            initialValue = 0.88f,
            targetValue = 1.32f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "TowerPulseScale"
        )
        pulseAlpha = animatedAlpha
        pulseScale = animatedScale
    }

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
                            if (servingCell != null || highestTowerRisk.severityOrder >= CellAnomalyRiskLevel.HIGH_ANOMALY.severityOrder) {
                                val headerBeaconColor = when (highestTowerRisk) {
                                    CellAnomalyRiskLevel.CRITICAL_ANOMALY -> PhosphorRed
                                    CellAnomalyRiskLevel.HIGH_ANOMALY -> PhosphorOrange
                                    else -> PhosphorPrimary
                                }
                                PulsingBeaconDot(
                                    color = headerBeaconColor,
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

            if (highestTowerRisk.severityOrder >= CellAnomalyRiskLevel.HIGH_ANOMALY.severityOrder) {
                item {
                    val isCritical = highestTowerRisk == CellAnomalyRiskLevel.CRITICAL_ANOMALY
                    val alertAccent = if (isCritical) PhosphorRed else PhosphorOrange
                    val primaryHeadline = cellAnomalies.maxByOrNull { it.riskLevel.severityOrder }?.title
                        ?: servingAssessment?.findings?.firstOrNull()
                        ?: "Suspicious cell broadcast or legacy downgrade detected"
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = alertAccent.copy(alpha = 0.12f + (pulseAlpha * 0.06f)),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.2.dp, alertAccent.copy(alpha = 0.62f + (pulseAlpha * 0.28f)), RoundedCornerShape(16.dp))
                            .testTag("towers_imsi_alert_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(alertAccent.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isCritical) Icons.Default.CrisisAlert else Icons.Default.Warning,
                                        contentDescription = if (isCritical) "Critical IMSI-Catcher Indicator" else "High Risk Cell Anomaly Indicator",
                                        tint = alertAccent,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isCritical) "CRITICAL IMSI-CATCHER INDICATOR" else "HIGH CELLULAR ANOMALY RISK",
                                        fontSize = 11.sp,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Black,
                                        color = alertAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = primaryHeadline,
                                        fontSize = 11.sp,
                                        color = PhosphorTextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            TextButton(
                                onClick = onNavigateToAnomalies,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .testTag("towers_imsi_inspect_button")
                            ) {
                                Text(
                                    text = "ANOMALIES",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = alertAccent
                                )
                            }
                        }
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
                                            .padding(end = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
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
                                        SubscriptionMetadataChips(subscription = sub)
                                    }
                                    if (sub.isNetworkRoaming) {
                                        StatusBadge(status = EvidenceStatus.STALE, labelOverride = "ROAMING")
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
                    val servingRiskAccent = servingAssessment?.accentColor
                    val servingHeroAccent = servingRiskAccent ?: PhosphorPrimary
                    TacticalCard(
                        title = "Primary Serving Cell",
                        subtitle = if (servingRiskAccent != null) "Suspicious Radio Posture Flagged" else "Registered Base Station Telemetry",
                        icon = if (servingRiskAccent != null) Icons.Default.Warning else Icons.Default.CellTower,
                        status = if (servingRiskAccent != null) EvidenceStatus.ERROR else EvidenceStatus.ACTIVE,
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
                        // Highlighted Hero Banner with Pulsing Link / Threat Indicator
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            servingHeroAccent.copy(alpha = 0.14f),
                                            PhosphorSurfaceElevated
                                        )
                                    )
                                )
                                .border(
                                    width = if (servingRiskAccent != null) 1.2.dp else 1.dp,
                                    color = servingHeroAccent.copy(alpha = 0.36f + (pulseAlpha * 0.32f)),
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
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PulsingBeaconDot(
                                        color = servingHeroAccent,
                                        pulseAlpha = pulseAlpha,
                                        pulseScale = pulseScale
                                    )
                                    Text(
                                        text = "${servingCell.technology} · MCC ${servingCell.mcc ?: "---"} / MNC ${servingCell.mnc ?: "--"}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = servingHeroAccent,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (servingAssessment?.badgeLabel != null && servingRiskAccent != null) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(servingRiskAccent.copy(alpha = 0.2f))
                                            .border(0.8.dp, servingRiskAccent.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = servingAssessment.badgeLabel,
                                            fontSize = 9.sp,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Black,
                                            color = servingRiskAccent
                                        )
                                    }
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
                                    color = servingHeroAccent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (servingAssessment != null && servingAssessment.findings.isNotEmpty() && servingRiskAccent != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(servingRiskAccent.copy(alpha = 0.12f))
                                    .border(0.9.dp, servingRiskAccent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = servingAssessment.findings.joinToString("\n• ", prefix = "• "),
                                    fontSize = 11.sp,
                                    color = PhosphorTextPrimary
                                )
                                TextButton(
                                    onClick = onNavigateToAnomalies,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 48.dp)
                                ) {
                                    Text(
                                        text = "INSPECT ANOMALIES →",
                                        fontSize = 10.sp,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = servingRiskAccent
                                    )
                                }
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
                            servingAssessment?.let { assessment ->
                                TelemetryRow(
                                    "Air Ciphering",
                                    assessment.cipherLabel,
                                    accentColor = assessment.accentColor ?: PhosphorSecondaryGreen
                                )
                            }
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
                    val scanReadiness = com.uzylabs.sentinelshield.prosec.ui.components.evaluateRfScanReadiness(context)
                    val needsPermissions = (!scanReadiness.hasLocationPermission || !scanReadiness.isLocationServicesEnabled) && onOpenPermissions != null
                    TacticalEmptyState(
                        title = when {
                            !scanReadiness.hasLocationPermission -> "Location Permission Required"
                            !scanReadiness.isLocationServicesEnabled -> "Location Services Disabled"
                            state.cellular.status == EvidenceStatus.UNAVAILABLE -> "Cellular Access Unavailable"
                            else -> "No Serving Cell Detected"
                        },
                        description = if (state.cellular.status == EvidenceStatus.UNAVAILABLE) {
                            when (state.cellular.provenance) {
                                "telephony_hardware_unsupported" -> "This device does not declare supported cellular radio hardware."
                                "runtime_permission_missing_location" -> "Grant ACCESS_FINE_LOCATION in Command > Permissions to inspect live cellular tower identities."
                                "location_services_disabled" -> "System Location Services are turned OFF. Open Command > Permissions or enable Location in Android Settings."
                                "no_cells_in_range" -> "No cellular towers reported by the modem (no SIM/signal or airplane mode)."
                                "cell_info_update_timeout" -> "Modem CellInfo update timed out. Retry scanning when radio signal stabilizes."
                                "cell_info_update_modem_error" -> "Device modem reported an error while querying CellInfo."
                                else -> "Ensure ACCESS_FINE_LOCATION is granted and Location Services are enabled to query live towers."
                            }
                        } else {
                            "No registered serving cell currently detected by the radio subsystem."
                        },
                        icon = Icons.Default.CellTower,
                        accentColor = if (state.cellular.status == EvidenceStatus.UNAVAILABLE || needsPermissions) PhosphorAmber else PhosphorCyan,
                        actionLabel = when {
                            needsPermissions -> "OPEN PERMISSIONS"
                            !state.isRefreshing -> "SCAN TOWERS"
                            else -> null
                        },
                        actionTestTag = if (needsPermissions) "towers_empty_permissions_button" else "towers_empty_scan_button",
                        onAction = if (needsPermissions) onOpenPermissions else onRefresh,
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
                    val assessment = neighborAssessments.getOrNull(index)
                    val riskAccent = assessment?.accentColor
                    val isRiskFlagged = assessment != null &&
                        assessment.riskLevel.severityOrder >= CellAnomalyRiskLevel.HIGH_ANOMALY.severityOrder &&
                        riskAccent != null

                    val animatedContainerColor by animateColorAsState(
                        targetValue = when {
                            isRiskFlagged -> riskAccent!!.copy(alpha = 0.1f)
                            isSelected -> PhosphorSurfaceElevated
                            else -> PhosphorSurface
                        },
                        animationSpec = tween(durationMillis = 240),
                        label = "NeighborContainer"
                    )
                    val animatedBorderColor by animateColorAsState(
                        targetValue = when {
                            isRiskFlagged -> riskAccent!!.copy(alpha = 0.58f + (pulseAlpha * 0.34f))
                            isSelected -> PhosphorCyan.copy(alpha = 0.55f + (pulseAlpha * 0.35f))
                            else -> PhosphorBorder.copy(alpha = 0.72f)
                        },
                        animationSpec = tween(durationMillis = 240),
                        label = "NeighborBorder"
                    )

                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .border(
                                width = if (isSelected || isRiskFlagged) 1.3.dp else 0.9.dp,
                                color = animatedBorderColor,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClickLabel = "Inspect neighbor tower #${index + 1}") {
                                onSelectCell(if (isSelected) null else cell)
                            }
                            .testTag("towers_neighbor_card_$index"),
                        colors = CardDefaults.elevatedCardColors(containerColor = animatedContainerColor),
                        elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (isSelected || isRiskFlagged) 6.dp else 3.dp),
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
                                    if (isRiskFlagged || isSelected) {
                                        PulsingBeaconDot(
                                            color = if (isRiskFlagged) riskAccent!! else PhosphorCyan,
                                            pulseAlpha = pulseAlpha,
                                            pulseScale = pulseScale
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background((riskAccent ?: PhosphorCyan).copy(alpha = 0.14f))
                                            .border(0.7.dp, (riskAccent ?: PhosphorCyan).copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = if (isRiskFlagged && assessment?.badgeLabel != null) assessment.badgeLabel else "#${index + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = riskAccent ?: PhosphorCyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = "${cell.technology} (MCC ${cell.mcc ?: "---"} / MNC ${cell.mnc ?: "--"})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = riskAccent ?: PhosphorTextPrimary,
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
                                        color = riskAccent ?: PhosphorCyan,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Icon(
                                        imageVector = if (isSelected) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = if (isSelected) "Collapse tower details" else "Expand tower details",
                                        tint = riskAccent ?: if (isSelected) PhosphorCyan else PhosphorTextSecondary,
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
                                        .background(PhosphorBgSecondary.copy(alpha = 0.85f))
                                        .border(0.9.dp, (riskAccent ?: PhosphorCyan).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (isRiskFlagged && assessment != null && assessment.findings.isNotEmpty()) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 6.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(riskAccent!!.copy(alpha = 0.14f))
                                                .border(0.8.dp, riskAccent.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                                .padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = assessment.badgeLabel ?: "ANOMALY INDICATOR",
                                                fontSize = 10.sp,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Black,
                                                color = riskAccent
                                            )
                                            Text(
                                                text = assessment.findings.joinToString("\n• ", prefix = "• "),
                                                fontSize = 10.sp,
                                                color = PhosphorTextPrimary
                                            )
                                            TextButton(
                                                onClick = onNavigateToAnomalies,
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .heightIn(min = 48.dp)
                                            ) {
                                                Text(
                                                    text = "INSPECT ANOMALIES →",
                                                    fontSize = 10.sp,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    color = riskAccent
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
                                            text = "TOWER RF DETAILS",
                                            fontSize = 10.sp,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = riskAccent ?: PhosphorCyan
                                        )
                                        SignalStrengthBar(
                                            signalDbm = cell.signalDbm,
                                            signalLevel = cell.signalLevel
                                        )
                                    }
                                    HorizontalDivider(color = PhosphorBorderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                                    TelemetryRow("Band / Channel", getBandDescription(cell.technology, cell.channelNumber))
                                    TelemetryRow("TAC / LAC", cell.areaCode?.toString() ?: "UNAVAILABLE")
                                    assessment?.let {
                                        TelemetryRow(
                                            "Air Ciphering",
                                            it.cipherLabel,
                                            accentColor = it.accentColor ?: PhosphorSecondaryGreen
                                        )
                                    }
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
                                        border = androidx.compose.foundation.BorderStroke(1.dp, (riskAccent ?: PhosphorCyan).copy(alpha = 0.55f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = null,
                                            tint = riskAccent ?: PhosphorCyan,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "COPY TOWER TELEMETRY",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = riskAccent ?: PhosphorCyan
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
                    onStopScan = onStopRfBandScan,
                    onOpenPermissions = onOpenPermissions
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

