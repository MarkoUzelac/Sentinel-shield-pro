package com.uzylabs.sentinelshield.prosec.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.GnssEvidence
import com.uzylabs.sentinelshield.prosec.model.GpsEvidence
import com.uzylabs.sentinelshield.prosec.ui.components.*
import com.uzylabs.sentinelshield.prosec.ui.theme.*
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun GnssMonitorScreen(
    gps: GpsEvidence,
    gnss: GnssEvidence,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    isRefreshing: Boolean = false
) {
    val context = LocalContext.current
    val hasFineLocation = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefresh()
    }

    val scrollState = rememberScrollState()
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                            text = "GNSS & POSITIONING ENGINE",
                            style = MaterialTheme.typography.titleLarge,
                            color = PhosphorTextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "SATELLITE CONSTELLATIONS · CN0 SNR · LIVE FIX TELEMETRY",
                            style = MaterialTheme.typography.labelSmall,
                            color = PhosphorPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("gnss_location_settings_button")
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = "Open Location Settings", tint = PhosphorCyan)
                        }
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("gnss_refresh_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh GNSS", tint = PhosphorPrimary)
                        }
                    }
                }

            if (!hasFineLocation) {
                    TacticalCard(
                        title = "Location Permission Required",
                        icon = Icons.Default.LocationOn,
                        status = EvidenceStatus.UNAVAILABLE
                    ) {
                        Text(
                            text = "Grant Precise Location access so Android reads live GNSS/Fused coordinates from your device instead of staying unavailable.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PhosphorTextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PhosphorPrimary, contentColor = PhosphorBgPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("gnss_grant_location_button")
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("GRANT LOCATION PERMISSION", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
            }

            if (isRefreshing && gnss.satellites.isEmpty()) {
                    TacticalLoadingBanner(
                        message = "Acquiring GNSS satellite ephemeris & position fix...",
                        modifier = Modifier.testTag("gnss_loading_state")
                    )
            }

            // Real GPS Position Summary Card
                TacticalCard(
                    title = "Active GNSS / Fused Fix",
                    icon = Icons.Default.MyLocation,
                    status = gps.status
                ) {
                    TelemetryRow(
                        "Coordinates",
                        if (gps.latitude != null && gps.longitude != null) {
                            "%.6f, %.6f".format(gps.latitude, gps.longitude)
                        } else "UNAVAILABLE (${gps.provenance})",
                        accentColor = if (gps.latitude != null) PhosphorPrimary else PhosphorAmber
                    )
                    TelemetryRow("Provider", gps.provider ?: "N/A")
                    TelemetryRow("Horizontal Accuracy", gps.accuracyMeters?.let { "±%.1f m".format(it) } ?: "N/A")
                    TelemetryRow("Altitude", gps.altitudeMeters?.let { "%.1f m".format(it) } ?: "N/A")
                    TelemetryRow("Speed / Bearing", "${gps.speedMps?.let { "%.1f m/s".format(it) } ?: "--"} · ${gps.bearingDeg?.let { "%.0f°".format(it) } ?: "--"}")
                    TelemetryRow("Satellites In View / Used", "${gnss.satellitesInView} in view · ${gnss.satellitesUsedInFix} used in fix", accentColor = PhosphorCyan)
                    TelemetryRow("Mean CN0 / TTFF", "${gnss.averageCn0DbHz?.let { "%.1f dB-Hz".format(it) } ?: "--"} · ${gnss.firstFixMillis?.let { "${it}ms" } ?: "Awaiting TTFF"}")
                    EvidenceProvenanceFooter(
                        source = gps.source,
                        capturedAt = gps.capturedAt,
                        provenance = gps.provenance,
                        freshnessMs = gps.freshnessMs
                    )
                }

            // Polar Sky-Plot Canvas
                TacticalCard(
                    title = "Constellation Sky-Plot (Azimuth / Elevation)",
                    icon = Icons.Default.SatelliteAlt,
                    status = gnss.status
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(PhosphorBgSecondary)
                            .border(0.8.dp, PhosphorBorder, RoundedCornerShape(12.dp))
                            .semantics {
                                contentDescription = "GNSS constellation sky-plot tracking ${gnss.satellitesInView} satellites with ${gnss.satellitesUsedInFix} used in fix"
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val palette = LocalSentinelPalette.current
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val radius = (size.minDimension / 2f) - 18.dp.toPx()

                            // 0°, 30°, 60° elevation rings
                            listOf(1.0f, 0.66f, 0.33f).forEach { f ->
                                drawCircle(
                                    color = palette.primary.copy(alpha = if (f == 1f) 0.3f else 0.14f),
                                    radius = radius * f,
                                    center = center,
                                    style = Stroke(width = 1.dp.toPx())
                                )
                            }
                            drawLine(palette.border, Offset(center.x, center.y - radius), Offset(center.x, center.y + radius), 1f)
                            drawLine(palette.border, Offset(center.x - radius, center.y), Offset(center.x + radius, center.y), 1f)

                            gnss.satellites.forEach { sat ->
                                val az = sat.azimuthDeg ?: return@forEach
                                val el = sat.elevationDeg ?: return@forEach
                                val distFrac = ((90f - el.coerceIn(0f, 90f)) / 90f)
                                val rad = Math.toRadians((az - 90f).toDouble()).toFloat()
                                val sx = center.x + (radius * distFrac * cos(rad))
                                val sy = center.y + (radius * distFrac * sin(rad))
                                val color = constellationColor(sat.constellation, palette)
                                if (sat.usedInFix) {
                                    drawCircle(color = color, radius = 5.dp.toPx(), center = Offset(sx, sy))
                                } else {
                                    drawCircle(color = color, radius = 4.5.dp.toPx(), center = Offset(sx, sy), style = Stroke(width = 1.6.dp.toPx()))
                                }
                            }
                        }
                        Text("N", modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, color = PhosphorPrimary)
                        Text("S", modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp), style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)
                        Text("E", modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp), style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)
                        Text("W", modifier = Modifier.align(Alignment.CenterStart).padding(start = 6.dp), style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)

                        if (gnss.satellites.isEmpty()) {
                            Text(
                                text = if (gnss.isGnssEnabled) "LISTENING FOR SATELLITES..." else "GNSS UNAVAILABLE (${gnss.provenance})",
                                style = MaterialTheme.typography.labelSmall,
                                color = PhosphorAmber
                            )
                        }
                    }

                    if (gnss.constellationCounts.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val chipPalette = LocalSentinelPalette.current
                            gnss.constellationCounts.entries.take(4).forEach { (constellation, count) ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(PhosphorSurfaceElevated)
                                        .border(0.5.dp, constellationColor(constellation, chipPalette).copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                        .padding(6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$constellation: $count",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = constellationColor(constellation, chipPalette),
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

            if (gnss.satellites.isEmpty()) {
                    TacticalEmptyState(
                        title = if (gnss.isGnssEnabled) "Awaiting Satellite Measurements" else "GNSS Hardware Unavailable",
                        description = if (gnss.isGnssEnabled) {
                            "Move near a clear sky view and verify Precise Location permission is granted to observe GPS, Galileo, GLONASS, and BeiDou SVs."
                        } else {
                            "Enable Android Location Services and Precise Location permission to monitor live satellite CN0 measurements."
                        },
                        icon = Icons.Default.SatelliteAlt,
                        accentColor = if (gnss.isGnssEnabled) PhosphorCyan else PhosphorAmber,
                        actionLabel = if (!isRefreshing) "REFRESH GNSS" else null,
                        actionTestTag = "gnss_empty_refresh_button",
                        onAction = onRefresh,
                        modifier = Modifier.testTag("gnss_empty_state")
                    )
            } else {
                // Individual Satellites List with CN0 SNR bars
                val listPalette = LocalSentinelPalette.current
                gnss.satellites.take(30).forEach { sat ->
                    val color = constellationColor(sat.constellation, listPalette)
                    val cn0 = sat.cn0DbHz ?: 0f
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PhosphorSurface)
                            .border(0.8.dp, PhosphorBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = "${sat.constellation} SV-${sat.svid} ${if (sat.usedInFix) "· USED IN FIX" else "· TRACKED"}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = if (sat.usedInFix) color else PhosphorTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "AZ ${sat.azimuthDeg?.let { "%.0f°".format(it) } ?: "--"} · EL ${sat.elevationDeg?.let { "%.0f°".format(it) } ?: "--"} · Ephemeris=${sat.hasEphemeris}",
                                fontSize = 10.sp,
                                color = PhosphorTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(86.dp)) {
                            Text(
                                text = sat.cn0DbHz?.let { "%.1f dB-Hz".format(it) } ?: "--",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (cn0 >= 30f) PhosphorSecondaryGreen else if (cn0 >= 18f) PhosphorAmber else TextMuted
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            LinearProgressIndicator(
                                progress = { (cn0 / 50f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                color = color,
                                trackColor = PhosphorSurfaceElevated
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun constellationColor(name: String, palette: SentinelSkinPalette): Color = when (name) {
    "GPS" -> palette.primary
    "GALILEO" -> palette.cyan
    "GLONASS" -> palette.secondaryGreen
    "BEIDOU" -> PhosphorAmber
    else -> palette.textSecondary
}
