package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BleDeviceItem
import com.example.model.BleEvidence
import com.example.ui.components.EvidenceProvenanceFooter
import com.example.ui.components.StatusBadge
import com.example.ui.theme.*

@Composable
fun BleDiscoveryScreen(
    ble: BleEvidence,
    onStartOrRefreshScan: () -> Unit,
    onStopScan: () -> Unit,
    onClearDiscovered: () -> Unit,
    modifier: Modifier = Modifier
) {
    var filterMode by remember { mutableStateOf("ALL") } // ALL, ACTIVE_RF, NAMED, RANDOMIZED
    var selectedMac by remember { mutableStateOf<String?>(null) }

    val filteredDevices = remember(ble.devices, filterMode) {
        when (filterMode) {
            "ACTIVE_RF" -> ble.devices.filter { it.rssi != null }
            "NAMED" -> ble.devices.filter { !it.name.isNullOrBlank() }
            "RANDOMIZED" -> ble.devices.filter { it.isRandomizedAddress }
            else -> ble.devices
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "BLUETOOTH LE DISCOVERY",
                        style = MaterialTheme.typography.titleLarge,
                        color = PhosphorTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${ble.devices.count { it.rssi != null }} LIVE RF · ${ble.devices.size} TOTAL · SCAN=${if (ble.isScanning) "ACTIVE" else "IDLE"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = PhosphorCyan
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onClearDiscovered, modifier = Modifier.testTag("ble_clear_button")) {
                        Icon(Icons.Default.ClearAll, contentDescription = "Clear BLE Cache", tint = PhosphorAmber)
                    }
                    IconButton(onClick = onStartOrRefreshScan, modifier = Modifier.testTag("ble_refresh_button")) {
                        Icon(Icons.Default.Refresh, contentDescription = "Start/Refresh BLE Scan", tint = PhosphorPrimary)
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusBadge(status = ble.status)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (ble.isScanning) {
                        OutlinedButton(onClick = onStopScan) {
                            Text("PAUSE SCAN", fontSize = 10.sp)
                        }
                    } else {
                        Button(
                            onClick = onStartOrRefreshScan,
                            colors = ButtonDefaults.buttonColors(containerColor = PhosphorPrimary, contentColor = PhosphorBgPrimary)
                        ) {
                            Icon(Icons.Default.BluetoothSearching, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("SCAN BLE", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "NOTE: RSSI reflects raw advertisement signal power (dBm), not exact physical distance. Bonded-only devices show N/A until an RF frame is received.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("ALL" to "All", "ACTIVE_RF" to "Live RF", "NAMED" to "Named", "RANDOMIZED" to "Randomized MAC").forEach { (key, label) ->
                    FilterChip(
                        selected = filterMode == key,
                        onClick = { filterMode = key },
                        label = { Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PhosphorCyan.copy(alpha = 0.22f),
                            selectedLabelColor = PhosphorCyan
                        )
                    )
                }
            }
        }

        if (filteredDevices.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(PhosphorSurface)
                        .border(0.6.dp, PhosphorBorder, RoundedCornerShape(8.dp))
                        .padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Bluetooth, contentDescription = null, tint = PhosphorCyan, modifier = Modifier.size(28.dp))
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "No matching BLE advertisements (${ble.provenance})",
                            style = MaterialTheme.typography.bodySmall,
                            color = PhosphorTextSecondary
                        )
                    }
                }
            }
        } else {
            items(filteredDevices, key = { it.address }) { dev ->
                val isExpanded = selectedMac == dev.address
                BleDeviceCard(
                    device = dev,
                    isExpanded = isExpanded,
                    onClick = { selectedMac = if (isExpanded) null else dev.address }
                )
            }
        }

        item {
            EvidenceProvenanceFooter(
                source = ble.source,
                capturedAt = ble.capturedAt,
                provenance = ble.provenance,
                freshnessMs = ble.freshnessMs
            )
        }
    }
}

@Composable
private fun BleDeviceCard(
    device: BleDeviceItem,
    isExpanded: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(PhosphorSurface)
            .border(if (isExpanded) 1.dp else 0.6.dp, if (isExpanded) PhosphorCyan else PhosphorBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.name ?: "Unnamed BLE Transmitter",
                    style = MaterialTheme.typography.titleSmall,
                    color = PhosphorTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${device.address} · ${device.type} · ${device.deviceCategory}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = PhosphorTextSecondary
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = device.rssi?.let { "$it dBm" } ?: "RSSI N/A",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = when {
                        device.rssi == null -> TextMuted
                        device.rssi >= -65 -> PhosphorPrimary
                        device.rssi >= -82 -> PhosphorCyan
                        else -> PhosphorAmber
                    }
                )
                if (device.isRandomizedAddress) {
                    Text(
                        text = "RANDOMIZED MAC",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 8.sp,
                        color = PhosphorAmber
                    )
                }
            }
        }

        if (isExpanded) {
            HorizontalDivider(color = PhosphorBorder)
            Text(
                text = "Bond: ${device.bondState} · Mfg IDs: ${device.manufacturerIds.takeIf { it.isNotEmpty() }?.joinToString { "0x${it.toString(16).uppercase()}" } ?: "None"}",
                fontSize = 10.sp,
                fontFamily = JetBrainsMonoFontFamily,
                color = PhosphorTextSecondary
            )
            if (device.serviceUuids.isNotEmpty()) {
                Text(
                    text = "UUIDs: ${device.serviceUuids.joinToString(", ")}",
                    fontSize = 10.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = PhosphorCyan
                )
            }
            if (device.signalHistory.size >= 2) {
                BleSignalSparkline(device.signalHistory)
            }
        }
    }
}

@Composable
private fun BleSignalSparkline(history: List<Pair<Long, Int>>) {
    val values = history.map { it.second }
    val minRssi = (values.minOrNull() ?: -100).coerceAtMost(-100)
    val maxRssi = (values.maxOrNull() ?: -40).coerceAtLeast(-40)
    val span = (maxRssi - minRssi).coerceAtLeast(10)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(PhosphorBgPrimary)
            .border(0.5.dp, PhosphorBorder, RoundedCornerShape(4.dp))
            .padding(6.dp)
    ) {
        val stepX = size.width / (values.size - 1).coerceAtLeast(1)
        val path = Path()
        values.forEachIndexed { idx, rssi ->
            val x = idx * stepX
            val norm = ((rssi - minRssi).toFloat() / span.toFloat()).coerceIn(0f, 1f)
            val y = size.height - (norm * size.height)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            drawCircle(color = PhosphorCyan, radius = 2.dp.toPx(), center = Offset(x, y))
        }
        drawPath(path = path, color = PhosphorPrimary, style = Stroke(width = 1.6.dp.toPx()))
    }
}
