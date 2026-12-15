package com.uzylabs.sentinelshield.prosec.ui.components

import android.Manifest
import android.content.Context
import android.location.LocationManager
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.RfBandScanSummary
import com.uzylabs.sentinelshield.prosec.model.RfFrequencyBandSummary
import com.uzylabs.sentinelshield.prosec.ui.theme.JetBrainsMonoFontFamily
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorAmber
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorBgPrimary
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorBgSecondary
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorBorder
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorCyan
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorPrimary
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorSecondaryGreen
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorSurfaceElevated
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorTextPrimary
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorTextSecondary
import com.uzylabs.sentinelshield.prosec.ui.theme.SpaceGroteskFontFamily
import com.uzylabs.sentinelshield.prosec.ui.theme.StatusCritical
import com.uzylabs.sentinelshield.prosec.ui.theme.TextMuted

private enum class RfBandDomainFilter(val key: String, val label: String) {
    ALL("ALL", "ALL"),
    CELLULAR("CELLULAR", "CELL"),
    WIFI("WIFI", "WI-FI"),
    BLE("BLE", "BLE")
}

internal fun canStartRfBandScan(hasFineLocationPermission: Boolean, locationServicesEnabled: Boolean): Boolean =
    hasFineLocationPermission && locationServicesEnabled

/**
 * Displays detected cell tower count and local RF frequency bands scanned by
 * RfBandScannerService and RfBandSpectrumAnalyzer.
 */
@Composable
fun RfBandScannerCard(
    summary: RfBandScanSummary,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeDomain by remember { mutableStateOf(RfBandDomainFilter.ALL) }
    var permissionDiagnostic by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val fineGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val locationEnabled = locationManager != null && LocationManagerCompat.isLocationEnabled(locationManager)

        if (canStartRfBandScan(fineGranted, locationEnabled)) {
            permissionDiagnostic = null
            onStartScan()
        } else {
            permissionDiagnostic = if (!fineGranted) {
                "Precise location permission was denied. RF Band Scanner did not start."
            } else {
                "Android Location Services are disabled. Enable Location before starting RF Band Scanner."
            }
        }
    }

    val filteredBands = remember(summary.bands, activeDomain) {
        when (activeDomain) {
            RfBandDomainFilter.ALL -> summary.bands
            RfBandDomainFilter.CELLULAR -> summary.bands.filter { it.domain == "CELLULAR" }
            RfBandDomainFilter.WIFI -> summary.bands.filter { it.domain == "WIFI" }
            RfBandDomainFilter.BLE -> summary.bands.filter { it.domain == "BLE" }
        }
    }

    TacticalCard(
        title = "RF Band & Tower Scanner",
        icon = Icons.Default.Sensors,
        status = summary.status,
        modifier = modifier.testTag("rf_band_scanner_card"),
        action = {
            Button(
                onClick = {
                    if (summary.isScanning) {
                        onStopScan()
                    } else {
                        val fineGranted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                        val locationEnabled = locationManager != null && LocationManagerCompat.isLocationEnabled(locationManager)

                        when {
                            !fineGranted -> {
                                permissionDiagnostic = "Precise location permission is required. RF Band Scanner did not start."
                                permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION))
                            }
                            !canStartRfBandScan(fineGranted, locationEnabled) -> {
                                permissionDiagnostic = "Android Location Services are disabled. Enable Location before starting RF Band Scanner."
                            }
                            else -> {
                                permissionDiagnostic = null
                                onStartScan()
                            }
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (summary.isScanning) StatusCritical.copy(alpha = 0.2f) else PhosphorPrimary.copy(alpha = 0.2f),
                    contentColor = if (summary.isScanning) StatusCritical else PhosphorPrimary
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("rf_band_scan_button")
            ) {
                if (summary.isScanning) {
                    Icon(Icons.Default.Stop, contentDescription = "Stop RF Band Scan", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("STOP", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                } else {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Scan RF Frequency Bands", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("SCAN BANDS", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    ) {
        permissionDiagnostic?.let { diagnostic ->
            Text(
                text = diagnostic,
                color = StatusCritical,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            )
        }

        // Prominent KPI Readout: Detected Tower Count + Active RF Bands
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RfKpiTile(
                label = "DETECTED TOWERS",
                value = summary.detectedTowerCount.toString(),
                subtitle = "${summary.totalObservedCells} cells · ${summary.cumulativeObservedTowers} session",
                accentColor = if (summary.detectedTowerCount > 0) PhosphorPrimary else TextMuted,
                modifier = Modifier
                    .weight(1f)
                    .testTag("rf_detected_tower_count")
            )
            RfKpiTile(
                label = "ACTIVE RF BANDS",
                value = summary.activeBandCount.toString(),
                subtitle = summary.servingBandLabel ?: "No serving band",
                accentColor = if (summary.activeBandCount > 0) PhosphorCyan else TextMuted,
                modifier = Modifier
                    .weight(1f)
                    .testTag("rf_active_band_count")
            )
        }

        if (summary.isScanning) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(PhosphorSurfaceElevated)
                    .border(0.6.dp, PhosphorCyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("rf_band_loading_state"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = PhosphorCyan
                )
                Text(
                    text = "Scanning local Cellular & Wi-Fi RF frequency bands via RfBandScannerService...",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = PhosphorCyan,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Domain Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RfBandDomainFilter.entries.forEach { domain ->
                val accent = when (domain) {
                    RfBandDomainFilter.ALL, RfBandDomainFilter.CELLULAR -> PhosphorPrimary
                    RfBandDomainFilter.WIFI -> PhosphorCyan
                    RfBandDomainFilter.BLE -> PhosphorAmber
                }
                FilterChip(
                    selected = activeDomain == domain,
                    onClick = { activeDomain = domain },
                    label = {
                        Text(
                            text = domain.label,
                            fontSize = 11.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.22f),
                        selectedLabelColor = accent
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("rf_band_filter_${domain.key.lowercase()}")
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (filteredBands.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(PhosphorBgPrimary.copy(alpha = 0.72f))
                    .border(0.6.dp, PhosphorBorder, RoundedCornerShape(8.dp))
                    .padding(14.dp)
                    .testTag("rf_band_empty_state"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CellTower,
                        contentDescription = "No RF frequency bands detected yet",
                        tint = if (summary.status == EvidenceStatus.UNAVAILABLE) PhosphorAmber else PhosphorCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = if (summary.status == EvidenceStatus.UNAVAILABLE) {
                            "RF BAND SCAN UNAVAILABLE"
                        } else {
                            "NO RF BANDS OBSERVED IN ${activeDomain.label}"
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = PhosphorTextPrimary
                    )
                    Text(
                        text = summary.diagnosticNote
                            ?: "Tap SCAN BANDS to invoke RfBandScannerService and enumerate active cellular and Wi-Fi RF channels.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                filteredBands.forEach { band ->
                    RfFrequencyBandRow(band = band)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        EvidenceProvenanceFooter(
            source = "${summary.source} (scans: ${summary.scanCount})",
            capturedAt = summary.lastScanAt ?: "UNAVAILABLE",
            provenance = summary.provenance,
            freshnessMs = null
        )
    }
}

@Composable
private fun RfKpiTile(
    label: String,
    value: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(PhosphorBgSecondary)
            .border(0.6.dp, PhosphorBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.sp,
            color = PhosphorTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontFamily = SpaceGroteskFontFamily,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            maxLines = 1
        )
        Text(
            text = subtitle,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.sp,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RfFrequencyBandRow(band: RfFrequencyBandSummary) {
    val accent = when {
        band.hasServingCell -> PhosphorPrimary
        band.domain == "CELLULAR" -> PhosphorSecondaryGreen
        band.domain == "WIFI" -> PhosphorCyan
        else -> PhosphorAmber
    }
    val unitLabel = when (band.domain) {
        "CELLULAR" -> if (band.detectedCount == 1) "TOWER" else "TOWERS"
        "WIFI" -> if (band.detectedCount == 1) "AP" else "APs"
        else -> if (band.detectedCount == 1) "NODE" else "NODES"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(PhosphorBgSecondary)
            .border(
                width = if (band.hasServingCell) 1.dp else 0.5.dp,
                color = if (band.hasServingCell) accent.copy(alpha = 0.65f) else PhosphorBorder,
                shape = RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("rf_band_row_${band.bandId}"),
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
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(accent.copy(alpha = 0.16f))
                        .border(0.6.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = band.technology,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
                if (band.hasServingCell) {
                    Text(
                        text = "SERVING",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = PhosphorPrimary
                    )
                }
                Text(
                    text = band.bandName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = PhosphorTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val detailLine = buildString {
                append(band.frequencyLabel)
                band.channelNumber?.let { append(" · CH $it") }
                band.bandwidthKhz?.let { append(" · ${it / 1000} MHz") }
            }
            Text(
                text = detailLine,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = PhosphorTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "${band.detectedCount} $unitLabel",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = band.peakSignalDbm?.let { "$it dBm" } ?: "-- dBm",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = PhosphorTextSecondary
            )
        }
    }
}
