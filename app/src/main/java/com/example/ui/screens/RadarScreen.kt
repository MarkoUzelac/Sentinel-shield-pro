package com.example.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EvidenceStatus
import com.example.model.SentinelSystemState
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.RadarObservation
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun RadarScreen(
    state: SentinelSystemState,
    selectedObservation: RadarObservation?,
    activeFilter: String,
    onSelectObservation: (RadarObservation?) -> Unit,
    onSetFilter: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Generate real radar observations from state
    val observations = remember(state) {
        val list = mutableListOf<RadarObservation>()

        // 1. Cellular Towers (mapped around north-east quadrant)
        state.cellular.cells.forEachIndexed { idx, cell ->
            val angle = 30f + (idx * 45f)
            val dbm = cell.signalDbm ?: -100
            val normalizedDist = (( -dbm - 40f) / 80f).coerceIn(0.15f, 0.95f)
            list += RadarObservation(
                id = "cell_${cell.cellId ?: idx}",
                label = "${cell.technology} Cell ${cell.cellId ?: "ID Unspecified"}",
                category = "CELLULAR",
                signalDbm = dbm,
                angleDegrees = angle,
                distanceNormalized = normalizedDist,
                details = "MCC: ${cell.mcc ?: "--"}, MNC: ${cell.mnc ?: "--"}, TAC: ${cell.areaCode ?: "--"}, PCI: ${cell.pci ?: "--"}",
                timestamp = state.cellular.capturedAt,
                rawPayload = cell
            )
        }

        // 2. Wi-Fi Access Points (mapped around north-west quadrant)
        state.wifi.nearbyScans.forEachIndexed { idx, wifi ->
            val angle = 180f + (idx * 30f)
            val dbm = wifi.rssi
            val normalizedDist = ((-dbm - 30f) / 70f).coerceIn(0.2f, 0.9f)
            list += RadarObservation(
                id = "wifi_${wifi.bssid}",
                label = wifi.ssid,
                category = "WIFI",
                signalDbm = dbm,
                angleDegrees = angle,
                distanceNormalized = normalizedDist,
                details = "BSSID: ${wifi.bssid}, Freq: ${wifi.frequencyMhz}MHz, Security: ${wifi.capabilities}",
                timestamp = state.wifi.capturedAt,
                rawPayload = wifi
            )
        }

        // 3. Bluetooth / BLE Devices (mapped around south-east quadrant)
        state.ble.devices.forEachIndexed { idx, ble ->
            val angle = 90f + (idx * 25f)
            val dbm = ble.rssi
            val normalizedDist = ((-dbm - 40f) / 60f).coerceIn(0.15f, 0.85f)
            list += RadarObservation(
                id = "ble_${ble.address}",
                label = ble.name ?: "BLE ${ble.address.takeLast(5)}",
                category = "BLE",
                signalDbm = dbm,
                angleDegrees = angle,
                distanceNormalized = normalizedDist,
                details = "MAC: ${ble.address}, Type: ${ble.type}, Bond: ${ble.bondState}",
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

    // Continuous 360-degree rotating sweep animation
    val infiniteTransition = rememberInfiniteTransition(label = "RadarSweep")
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "SweepAngle"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "TACTICAL RADAR",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${filteredObservations.size} ACTIVE SIGNALS DETECTED",
                    style = MaterialTheme.typography.bodySmall,
                    color = NeonCyan
                )
            }

            IconButton(
                onClick = onRefresh,
                modifier = Modifier
                    .size(36.dp)
                    .background(TacticalDarkSurfaceVariant, CircleShape)
                    .testTag("radar_refresh_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = NeonGreen, modifier = Modifier.size(18.dp))
            }
        }

        // Filter Bar (ALL, CELLULAR, WI-FI, BLUETOOTH)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("ALL", "CELLULAR", "WIFI", "BLE").forEach { filterKey ->
                FilterChip(
                    selected = activeFilter == filterKey,
                    onClick = { onSetFilter(filterKey) },
                    label = { Text(filterKey, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NeonCyan.copy(alpha = 0.2f),
                        selectedLabelColor = NeonCyan
                    )
                )
            }
        }

        // 360 Radar Canvas Scope
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(TacticalDarkCard)
                .border(1.dp, TacticalDarkCardBorder, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxRadius = (size.minDimension / 2f) - 16.dp.toPx()

                // Radar Crosshairs
                drawLine(
                    color = TacticalDarkCardBorder,
                    start = Offset(center.x, center.y - maxRadius),
                    end = Offset(center.x, center.y + maxRadius),
                    strokeWidth = 1f
                )
                drawLine(
                    color = TacticalDarkCardBorder,
                    start = Offset(center.x - maxRadius, center.y),
                    end = Offset(center.x + maxRadius, center.y),
                    strokeWidth = 1f
                )

                // Concentric distance rings
                listOf(0.25f, 0.5f, 0.75f, 1.0f).forEach { fraction ->
                    drawCircle(
                        color = NeonCyan.copy(alpha = 0.15f),
                        radius = maxRadius * fraction,
                        center = center,
                        style = Stroke(width = 1f)
                    )
                }

                // Rotating radar sweep line with angular sector glow
                val sweepRad = Math.toRadians(sweepAngle.toDouble()).toFloat()
                val sweepEndX = center.x + (maxRadius * cos(sweepRad))
                val sweepEndY = center.y + (maxRadius * sin(sweepRad))

                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(NeonGreen.copy(alpha = 0.8f), NeonGreen.copy(alpha = 0.1f)),
                        start = center,
                        end = Offset(sweepEndX, sweepEndY)
                    ),
                    start = center,
                    end = Offset(sweepEndX, sweepEndY),
                    strokeWidth = 2.dp.toPx()
                )

                // Plot real observation blips
                filteredObservations.forEach { obs ->
                    val angleRad = Math.toRadians(obs.angleDegrees.toDouble()).toFloat()
                    val distPx = maxRadius * obs.distanceNormalized
                    val bx = center.x + (distPx * cos(angleRad))
                    val by = center.y + (distPx * sin(angleRad))

                    val blipColor = when (obs.category) {
                        "CELLULAR" -> NeonGreen
                        "WIFI" -> NeonCyan
                        else -> StatusStale
                    }

                    val isSelected = selectedObservation?.id == obs.id

                    // Halo if selected
                    if (isSelected) {
                        drawCircle(
                            color = blipColor.copy(alpha = 0.35f),
                            radius = 12.dp.toPx(),
                            center = Offset(bx, by)
                        )
                    }

                    // Core Blip
                    drawCircle(
                        color = blipColor,
                        radius = if (isSelected) 6.dp.toPx() else 4.dp.toPx(),
                        center = Offset(bx, by)
                    )
                }

                // Radar Center Cross
                drawCircle(color = TextTerminalCyan, radius = 3.dp.toPx(), center = center)
            }

            // Degree labels
            Text("0° N", modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text("90° E", modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp), style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text("180° S", modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp), style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text("270° W", modifier = Modifier.align(Alignment.CenterStart).padding(start = 4.dp), style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }

        // Selected Target Detail Card
        if (selectedObservation != null) {
            TacticalCard(
                title = "Target Inspector: ${selectedObservation.label}",
                icon = Icons.Default.Adjust,
                action = {
                    TextButton(onClick = { onSelectObservation(null) }) {
                        Text("CLOSE", color = NeonCyan, fontSize = 10.sp)
                    }
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "DOMAIN: ${selectedObservation.category}",
                        style = MaterialTheme.typography.bodySmall,
                        color = when (selectedObservation.category) {
                            "CELLULAR" -> NeonGreen
                            "WIFI" -> NeonCyan
                            else -> StatusStale
                        },
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${selectedObservation.signalDbm} dBm",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextTerminalGreen,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = selectedObservation.details,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Live Observation Feed
        Text(
            text = "LIVE TELEMETRY FEED (${filteredObservations.size})",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            modifier = Modifier.padding(top = 4.dp)
        )

        if (filteredObservations.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No real signals currently observed in this spectrum domain.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filteredObservations) { obs ->
                    val isSelected = selectedObservation?.id == obs.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(TacticalDarkCard)
                            .border(
                                width = if (isSelected) 1.5.dp else 0.5.dp,
                                color = if (isSelected) NeonCyan else TacticalDarkCardBorder,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .clickable { onSelectObservation(if (isSelected) null else obs) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = obs.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = "${obs.category} · ${obs.details}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                                maxLines = 1
                            )
                        }

                        Text(
                            text = "${obs.signalDbm} dBm",
                            style = MaterialTheme.typography.bodySmall,
                            color = when (obs.category) {
                                "CELLULAR" -> TextTerminalGreen
                                "WIFI" -> TextTerminalCyan
                                else -> StatusStale
                            },
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
