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
import androidx.compose.ui.text.style.TextOverflow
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
    onSaveOpenCellIdKey: (String) -> Unit = {},
    onSetExternalLookupsEnabled: (Boolean) -> Unit = {},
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
    var openCellIdApiKey by remember { mutableStateOf("") }
    var showOpenCellIdConsent by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                        text = "SYSTEM & SETTINGS",
                        style = MaterialTheme.typography.titleLarge,
                        color = PhosphorTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "OPENCELLID · FGS · VPN · PERMISSIONS · ALERTS",
                        style = MaterialTheme.typography.bodySmall,
                        color = PhosphorPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("vpn_settings_refresh_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh System Settings", tint = PhosphorPrimary)
                }
            }

            // Quick Module Shortcuts
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onOpenVpnCenter,
                    colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("settings_open_vpn_center_button")
                ) {
                    Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("VPN CENTER", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = onOpenNotifications,
                    colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorCyan),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("settings_open_notifications_button")
                ) {
                    Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ALERTS", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onOpenEvidenceArchive,
                    colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorSecondaryGreen),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("settings_open_evidence_button")
                ) {
                    Icon(Icons.Default.FolderShared, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("EVIDENCE & EXPORT", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = onOpenPermissionWizard,
                    colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorAmber),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("settings_open_permissions_button")
                ) {
                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "PERMS (${permissionState.items.count { it.isGrantedOrEnabled }}/${permissionState.items.size})",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // OpenCellID requires a personal key and explicit disclosure before identifiers leave the device.
            TacticalCard(
                title = "OpenCellID Tower Registry API",
                icon = Icons.Default.CellTower,
                status = if (openCellIdConfig.apiKeyConfigured && openCellIdConfig.externalLookupsEnabled) {
                    EvidenceStatus.ACTIVE
                } else {
                    EvidenceStatus.UNAVAILABLE
                }
            ) {
                TelemetryRow(
                    "API Key Status",
                    if (openCellIdConfig.apiKeyConfigured) "PERSONAL KEY STORED ENCRYPTED" else "PERSONAL KEY REQUIRED",
                    accentColor = if (openCellIdConfig.apiKeyConfigured) PhosphorSecondaryGreen else PhosphorAmber
                )
                TelemetryRow("External Lookups", if (openCellIdConfig.externalLookupsEnabled) "ENABLED BY USER" else "DISABLED")
                TelemetryRow("Cached Cell Towers", "${openCellIdConfig.cachedTowerCount} towers cached")
                TelemetryRow("Last Lookup Status", openCellIdConfig.lastSyncStatus)
                OutlinedTextField(
                    value = openCellIdApiKey,
                    onValueChange = { openCellIdApiKey = it },
                    label = { Text("Personal OpenCellID API key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("opencellid_api_key_input")
                )
                Text(
                    "The key is stored in encrypted Android Keystore-backed preferences. Do not use a shared service key embedded in the APK.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PhosphorTextSecondary
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onSaveOpenCellIdKey(openCellIdApiKey)
                            openCellIdApiKey = ""
                        },
                        enabled = openCellIdApiKey.isNotBlank(),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().heightIn(min = 48.dp)
                            .testTag("opencellid_save_key_button")
                    ) { Text("SAVE KEY", fontSize = 10.sp) }
                    OutlinedButton(
                        onClick = {
                            onSaveOpenCellIdKey("")
                            openCellIdApiKey = ""
                        },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().heightIn(min = 48.dp)
                            .testTag("opencellid_clear_key_button")
                    ) { Text("CLEAR KEY", fontSize = 10.sp) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Allow external tower lookups", color = PhosphorTextPrimary, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Sends MCC, MNC, TAC/LAC, Cell ID and radio technology to OpenCellID when a local cache entry is missing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PhosphorTextSecondary
                        )
                    }
                    Switch(
                        checked = openCellIdConfig.externalLookupsEnabled,
                        enabled = openCellIdConfig.apiKeyConfigured,
                        onCheckedChange = { enabled ->
                            if (enabled) showOpenCellIdConsent = true else onSetExternalLookupsEnabled(false)
                        },
                        modifier = Modifier.testTag("opencellid_external_lookup_switch")
                    )
                }
                if (showOpenCellIdConsent) {
                    AlertDialog(
                        onDismissRequest = { showOpenCellIdConsent = false },
                        title = { Text("Allow cellular identifier lookup?") },
                        text = {
                            Text(
                                "When enabled, Sentinel Shield sends MCC, MNC, TAC/LAC, Cell ID and radio technology to OpenCellID to look up tower coordinates. OpenCellID also receives standard connection metadata such as your IP address and request time. This may reveal coarse network/location context. No lookup is sent until you confirm; you can disable it at any time."
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                onSetExternalLookupsEnabled(true)
                                showOpenCellIdConsent = false
                            }) { Text("ALLOW LOOKUPS") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showOpenCellIdConsent = false }) { Text("CANCEL") }
                        }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onClearTowerCache,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("settings_clear_tower_cache_button")
                ) {
                    Text("CLEAR TOWER CACHE", fontSize = 10.sp)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = openCellIdConfig.attribution, fontSize = 9.sp, color = TextMuted)
            }

            // MapLibre Built-In Satellite Imagery Presets (zero manual URL entry)
            TacticalCard(
                title = "MapLibre Satellite Tile Provider",
                icon = Icons.Default.Map,
                status = EvidenceStatus.ACTIVE
            ) {
                val esriUrl = com.example.repositories.OpenStreetMapProvider.ESRI_WORLD_IMAGERY_TILE_URL
                val isEsriSelected = customSatelliteUrl == esriUrl
                TelemetryRow(
                    "Active Satellite Feed",
                    if (isEsriSelected) "Esri World Imagery" else "EOX Sentinel-2 Cloudless (MapLibre)",
                    accentColor = PhosphorCyan
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isEsriSelected,
                        onClick = { onSaveSatelliteUrl("") },
                        label = { Text("EOX SENTINEL-2", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PhosphorPrimary.copy(alpha = 0.22f),
                            selectedLabelColor = PhosphorPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("settings_sat_eox_chip")
                    )
                    FilterChip(
                        selected = isEsriSelected,
                        onClick = { onSaveSatelliteUrl(esriUrl) },
                        label = { Text("ESRI IMAGERY", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PhosphorCyan.copy(alpha = 0.22f),
                            selectedLabelColor = PhosphorCyan
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("settings_sat_esri_chip")
                    )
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
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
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
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_fgs_switch")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "WorkManager Idle Sync (15m)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = PhosphorTextPrimary
                        )
                        Text(
                            text = "Minimal battery impact: syncs cellular telemetry only during device idle, battery not low, and network connected.",
                            style = MaterialTheme.typography.labelSmall,
                            color = PhosphorTextSecondary
                        )
                    }
                    Switch(
                        checked = state.serviceState.workManagerScheduled,
                        onCheckedChange = onToggleWorkManager,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_workmanager_switch")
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
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("settings_clear_room_history_button")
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
                            label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PhosphorPrimary.copy(alpha = 0.22f),
                                selectedLabelColor = PhosphorPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("settings_poll_${label.lowercase()}")
                        )
                    }
                }
            }
        }
    }
}
