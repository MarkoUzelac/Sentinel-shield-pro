package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.model.EvidenceStatus
import com.example.model.SentinelSystemState
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun VpnSettingsScreen(
    state: SentinelSystemState,
    persistedRecordCount: Int = 0,
    onSetRefreshInterval: (Int) -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onToggleWorkManager: (Boolean) -> Unit,
    onClearHistory: () -> Unit = {},
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    var hasFineLocation by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
    }
    var hasPhoneState by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED)
    }
    var hasNotifications by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }
    var hasBleScan by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasFineLocation = results[Manifest.permission.ACCESS_FINE_LOCATION] ?: hasFineLocation
        hasPhoneState = results[Manifest.permission.READ_PHONE_STATE] ?: hasPhoneState
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasNotifications = results[Manifest.permission.POST_NOTIFICATIONS] ?: hasNotifications
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasBleScan = results[Manifest.permission.BLUETOOTH_SCAN] ?: hasBleScan
        }
        onRefresh()
    }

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
            Column {
                Text(
                    text = "SYSTEM & SETTINGS",
                    style = MaterialTheme.typography.titleLarge,
                    color = PhosphorTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "FOREGROUND SERVICE · BATTERY · VPN · PERMISSIONS",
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
            TelemetryRow("Room Archive Rows", "$persistedRecordCount stored", accentColor = PhosphorPrimary)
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

        // VPN Tunnel Telemetry Card
        TacticalCard(
            title = "Virtual Private Network (VPN)",
            icon = Icons.Default.VpnKey,
            status = state.vpn.status
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (state.vpn.isVpnActive) "VPN TUNNEL ACTIVE" else "NO VPN ROUTE DETECTED",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (state.vpn.isVpnActive) PhosphorSecondaryGreen else PhosphorAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = state.vpn.transportInfo ?: "Operating on standard gateway",
                        style = MaterialTheme.typography.bodySmall,
                        color = PhosphorTextSecondary
                    )
                }

                StatusBadge(status = if (state.vpn.isVpnActive) EvidenceStatus.ACTIVE else EvidenceStatus.ACTIVE_UNVERIFIED)
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = PhosphorBorder)
            Spacer(modifier = Modifier.height(8.dp))

            TelemetryRow("Tunnel Status", state.vpn.verifiedState)
            TelemetryRow("Virtual Interface", state.vpn.vpnInterface ?: "UNAVAILABLE")
            TelemetryRow("Data Source", state.vpn.source)
            TelemetryRow("Provenance", state.vpn.provenance)

            EvidenceProvenanceFooter(
                source = state.vpn.source,
                capturedAt = state.vpn.capturedAt,
                provenance = state.vpn.provenance,
                freshnessMs = state.vpn.freshnessMs
            )
        }

        // Runtime Permissions Dashboard
        TacticalCard(
            title = "Hardware Permissions Dashboard",
            icon = Icons.Default.AdminPanelSettings,
            action = {
                Button(
                    onClick = {
                        val toRequest = mutableListOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.READ_PHONE_STATE
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            toRequest += Manifest.permission.POST_NOTIFICATIONS
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            toRequest += Manifest.permission.BLUETOOTH_SCAN
                            toRequest += Manifest.permission.BLUETOOTH_CONNECT
                        }
                        permissionLauncher.launch(toRequest.toTypedArray())
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorPrimary),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("grant_permissions_button")
                ) {
                    Text("GRANT ALL", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        ) {
            PermissionStatusRow(
                title = "Fine Location (GNSS & Cell Towers)",
                isGranted = hasFineLocation,
                onRequest = { permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
            )
            PermissionStatusRow(
                title = "Phone State (Telephony / Subscriptions)",
                isGranted = hasPhoneState,
                onRequest = { permissionLauncher.launch(arrayOf(Manifest.permission.READ_PHONE_STATE)) }
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionStatusRow(
                    title = "Notifications (Foreground Monitor)",
                    isGranted = hasNotifications,
                    onRequest = { permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) }
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PermissionStatusRow(
                    title = "Nearby Devices (Bluetooth / BLE)",
                    isGranted = hasBleScan,
                    onRequest = { permissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)) }
                )
            }
        }

        // Telemetry Refresh Rate Settings
        TacticalCard(
            title = "UI Polling Interval",
            icon = Icons.Default.Timer
        ) {
            Text(
                text = "Controls foreground UI refresh cadence across radio and network subsystems.",
                style = MaterialTheme.typography.bodySmall,
                color = PhosphorTextSecondary
            )

            Spacer(modifier = Modifier.height(10.dp))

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

        // Architecture Info
        TacticalCard(
            title = "Sentinel Architecture & Identity",
            icon = Icons.Default.Info
        ) {
            TelemetryRow("Application Name", "Sentinel Shield PRO")
            TelemetryRow("Visual System", "PHOSPHOR MATRIX OLED")
            TelemetryRow("Core Doctrine", "Evidence-First (Zero Mock Telemetry)")
            TelemetryRow("Service Class", "CellTelemetryService (FGS + WorkManager)")
            TelemetryRow("Freshness Standard", "5-Minute Strict Monotonic TTL")
        }
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    isGranted: Boolean,
    onRequest: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = PhosphorTextPrimary)
            Text(
                text = if (isGranted) "Permission granted" else "Permission denied · Telemetry unavailable",
                style = MaterialTheme.typography.labelSmall,
                color = if (isGranted) PhosphorSecondaryGreen else PhosphorAmber
            )
        }

        if (!isGranted) {
            Button(
                onClick = onRequest,
                colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorTextPrimary),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text("ALLOW", fontSize = 10.sp)
            }
        } else {
            Icon(Icons.Default.Check, contentDescription = "Granted", tint = PhosphorSecondaryGreen, modifier = Modifier.size(20.dp))
        }
    }
}
