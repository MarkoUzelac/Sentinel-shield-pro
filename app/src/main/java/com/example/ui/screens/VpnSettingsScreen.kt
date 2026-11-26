package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EvidenceStatus
import com.example.model.OpenCellIdConfig
import com.example.model.PermissionDashboardState
import com.example.model.SentinelSystemState
import com.example.ui.components.TacticalCard
import com.example.ui.components.TelemetryRow
import com.example.ui.theme.*

@Composable
fun VpnSettingsScreen(
    state: SentinelSystemState,
    persistedRecordCount: Int = 0,
    openCellIdConfig: OpenCellIdConfig,
    customSatelliteUrl: String,
    permissionState: PermissionDashboardState,
    onSaveOpenCellIdKey: (String) -> Unit,
    onClearTowerCache: () -> Unit,
    onSaveSatelliteUrl: (String) -> Unit,
    onSetRefreshInterval: (Int) -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onToggleWorkManager: (Boolean) -> Unit,
    onClearHistory: () -> Unit = {},
    onOpenPermissionWizard: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenEvidenceArchive: () -> Unit,
    onOpenVpnCenter: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    var apiKeyInput by remember { mutableStateOf("") }
    var satUrlInput by remember(customSatelliteUrl) { mutableStateOf(customSatelliteUrl) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "SYSTEM & SETTINGS",
                    style = MaterialTheme.typography.titleLarge,
                    color = PhosphorTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "OPENCELLID · FGS · VPN · PERMISSIONS · ALERTS",
                    style = MaterialTheme.typography.bodySmall,
                    color = PhosphorPrimary
                )
            }

            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("vpn_settings_refresh_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = PhosphorPrimary)
            }
        }

        // Quick Module Shortcuts
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onOpenVpnCenter,
                colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorPrimary),
                modifier = Modifier.weight(1f).testTag("settings_open_vpn_center_button")
            ) {
                Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("VPN CENTER", fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onOpenNotifications,
                colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorCyan),
                modifier = Modifier.weight(1f).testTag("settings_open_notifications_button")
            ) {
                Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("ALERTS", fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onOpenEvidenceArchive,
                colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorSecondaryGreen),
                modifier = Modifier.weight(1f).testTag("settings_open_evidence_button")
            ) {
                Icon(Icons.Default.FolderShared, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("EVIDENCE & EXPORT", fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onOpenPermissionWizard,
                colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorAmber),
                modifier = Modifier.weight(1f).testTag("settings_open_permissions_button")
            ) {
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("PERMISSIONS (${permissionState.items.count { it.isGrantedOrEnabled }}/${permissionState.items.size})", fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        // OpenCellID Real Database Key & Cache Management
        TacticalCard(
            title = "OpenCellID Tower Registry API",
            icon = Icons.Default.CellTower,
            status = if (openCellIdConfig.apiKeyConfigured) EvidenceStatus.ACTIVE else EvidenceStatus.UNAVAILABLE
        ) {
            TelemetryRow("API Key Status", if (openCellIdConfig.apiKeyConfigured) "CONFIGURED (LOCAL DATASTORE)" else "NOT CONFIGURED", accentColor = if (openCellIdConfig.apiKeyConfigured) PhosphorSecondaryGreen else PhosphorAmber)
            TelemetryRow("Cached Cell Towers", "${openCellIdConfig.cachedTowerCount} towers cached")
            TelemetryRow("Last Lookup Status", openCellIdConfig.lastSyncStatus)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = { apiKeyInput = it },
                label = { Text("OpenCellID API Key (stored locally)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("settings_opencellid_key_input")
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onSaveOpenCellIdKey(apiKeyInput)
                        apiKeyInput = ""
                    },
                    enabled = apiKeyInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = PhosphorPrimary, contentColor = PhosphorBgPrimary),
                    modifier = Modifier.weight(1f).testTag("settings_save_opencellid_button")
                ) {
                    Text("SAVE KEY", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onClearTowerCache,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("CLEAR TOWER CACHE", fontSize = 10.sp)
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = openCellIdConfig.attribution, fontSize = 9.sp, color = TextMuted)
        }

        // Configurable Satellite Map Tile Endpoint (MapLibre EOX Sentinel-2 active by default)
        TacticalCard(
            title = "MapLibre Satellite Tile Provider",
            icon = Icons.Default.Map
        ) {
            Text(
                text = "Satellite mode defaults to MapLibre's public EOX Sentinel-2 Cloudless raster layer (no API key required). You may override it below with Esri World Imagery or a custom HTTPS XYZ URL.",
                style = MaterialTheme.typography.bodySmall,
                color = PhosphorTextSecondary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        satUrlInput = ""
                        onSaveSatelliteUrl("")
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("EOX SENTINEL-2 (DEFAULT)", fontSize = 9.sp)
                }
                OutlinedButton(
                    onClick = {
                        val esri = com.example.repositories.OpenStreetMapProvider.ESRI_WORLD_IMAGERY_TILE_URL
                        satUrlInput = esri
                        onSaveSatelliteUrl(esri)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("ESRI IMAGERY", fontSize = 9.sp)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = satUrlInput,
                onValueChange = { satUrlInput = it },
                label = { Text("Custom Satellite Tile URL (https://.../{z}/{x}/{y})") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = { onSaveSatelliteUrl(satUrlInput) },
                colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorCyan)
            ) {
                Text("SAVE TILE TEMPLATE", fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Foreground CellTelemetryService & Battery Efficiency Card
        TacticalCard(
            title = "CellTelemetryService & Power Management",
            icon = Icons.Default.BatteryChargingFull,
            status = if (state.serviceState.isForegroundRunning) EvidenceStatus.ACTIVE else EvidenceStatus.UNAVAILABLE
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Continuous Foreground Monitor",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = PhosphorTextPrimary
                    )
                    Text(
                        text = "Uses TelephonyCallback + adaptive intervals; throttles in Battery Saver.",
                        style = MaterialTheme.typography.labelSmall,
                        color = PhosphorTextSecondary
                    )
                }
                Switch(
                    checked = state.serviceState.isForegroundRunning,
                    onCheckedChange = { enabled ->
                        if (enabled) onStartService() else onStopService()
                    },
                    modifier = Modifier.testTag("settings_fgs_switch")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "WorkManager Periodic Snapshot (15m)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = PhosphorTextPrimary
                    )
                    Text(
                        text = "Deferred low-battery-safe background verification without wake locks.",
                        style = MaterialTheme.typography.labelSmall,
                        color = PhosphorTextSecondary
                    )
                }
                Switch(
                    checked = state.serviceState.workManagerScheduled,
                    onCheckedChange = onToggleWorkManager,
                    modifier = Modifier.testTag("settings_workmanager_switch")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            TelemetryRow("Battery Mode", state.serviceState.batteryMode, accentColor = PhosphorCyan)
            TelemetryRow(
                "Device Battery",
                state.battery.levelPercent?.let {
                    "$it%${if (state.battery.isCharging) " (Charging)" else ""}${if (state.battery.isPowerSaveMode) " · Power Saver" else ""}"
                } ?: "UNAVAILABLE"
            )
            TelemetryRow("Callbacks Captured", state.serviceState.callbackCount.toString())
            TelemetryRow("Room Cell Rows", "$persistedRecordCount stored", accentColor = PhosphorPrimary)
            if (persistedRecordCount > 0) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onClearHistory,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PhosphorAmber),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("settings_clear_room_history_button")
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("CLEAR LOCAL CELL LOGS", fontSize = 10.sp)
                }
            }
        }

        // UI Polling Interval
        TacticalCard(
            title = "UI Polling Interval",
            icon = Icons.Default.Timer
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(3, 5, 10, 0).forEach { sec ->
                    val label = if (sec == 0) "MANUAL" else "${sec}s"
                    val isSelected = state.autoRefreshIntervalSec == sec
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSetRefreshInterval(sec) },
                        label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PhosphorPrimary.copy(alpha = 0.22f),
                            selectedLabelColor = PhosphorPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
