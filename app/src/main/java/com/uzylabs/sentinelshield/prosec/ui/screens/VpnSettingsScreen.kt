package com.uzylabs.sentinelshield.prosec.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uzylabs.sentinelshield.prosec.BuildConfig
import com.uzylabs.sentinelshield.prosec.model.DnsBlockerConfig
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.IocCategory
import com.uzylabs.sentinelshield.prosec.model.OpenCellIdConfig
import com.uzylabs.sentinelshield.prosec.model.PermissionDashboardState
import com.uzylabs.sentinelshield.prosec.model.SentinelSystemState
import com.uzylabs.sentinelshield.prosec.model.VpnTunnelState
import com.uzylabs.sentinelshield.prosec.ui.components.TacticalCard
import com.uzylabs.sentinelshield.prosec.ui.components.TelemetryRow
import com.uzylabs.sentinelshield.prosec.ui.theme.*

@Composable
fun VpnSettingsScreen(
    state: SentinelSystemState,
    vpnState: VpnTunnelState,
    persistedRecordCount: Int = 0,
    openCellIdConfig: OpenCellIdConfig,
    customSatelliteUrl: String,
    permissionState: PermissionDashboardState,
    onSaveOpenCellIdKey: (String) -> Unit = {},
    onSetOpenCellIdLookupConsent: (Boolean) -> Unit = {},
    onClearTowerCache: () -> Unit,
    onSaveSatelliteUrl: (String) -> Unit,
    onSetRefreshInterval: (Int) -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onToggleWorkManager: (Boolean) -> Unit,
    onClearHistory: () -> Unit = {},
    onToggleDnsCategory: (IocCategory, Boolean) -> Unit,
    onUpdateDnsBlockerConfig: (DnsBlockerConfig) -> Unit,
    onOpenPermissionWizard: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenEvidenceArchive: () -> Unit,
    onOpenVpnCenter: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val powerManager = remember(context) { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    val isBatteryUnrestricted = remember(context, state.serviceState.isForegroundRunning) {
        powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
    }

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

            // External cell-tower enrichment is opt-in. The default is disabled.
            TacticalCard(
                title = "OpenCellID · External Tower Lookup",
                icon = Icons.Default.CellTower,
                status = when {
                    !openCellIdConfig.lookupConsentGranted -> EvidenceStatus.UNAVAILABLE
                    openCellIdConfig.apiKeyConfigured -> EvidenceStatus.ACTIVE
                    else -> EvidenceStatus.ACTIVE_UNVERIFIED
                }
            ) {
                TelemetryRow(
                    "External Lookup",
                    if (openCellIdConfig.lookupConsentGranted) "OPTED IN · ${openCellIdConfig.lastSyncStatus}" else "DISABLED · CONSENT REQUIRED",
                    accentColor = if (openCellIdConfig.lookupConsentGranted) PhosphorSecondaryGreen else PhosphorAmber
                )
                TelemetryRow(
                    "Local API Key",
                    if (openCellIdConfig.apiKeyConfigured) "CONFIGURED ON THIS DEVICE" else "NOT CONFIGURED · WORKER MAY BE USED"
                )
                TelemetryRow("Cached Cell Towers", "${openCellIdConfig.cachedTowerCount} locally cached")
                Text(
                    text = "Optional external lookup. When enabled, MCC, MNC, TAC/LAC, Cell ID and radio technology are sent to the Sentinel Shield App Check-protected Worker and OpenCellID to obtain estimated tower coordinates. Device GPS coordinates and SIM/subscriber identifiers are not included in this lookup request. Without consent, cellular evidence stays on the device and existing local cache remains available. You can turn this off at any time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PhosphorTextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Allow external tower lookup", fontWeight = FontWeight.Bold, color = PhosphorTextPrimary)
                    Switch(
                        checked = openCellIdConfig.lookupConsentGranted,
                        onCheckedChange = onSetOpenCellIdLookupConsent,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_opencellid_consent_switch")
                    )
                }
                TelemetryRow("Last Lookup Status", openCellIdConfig.lastSyncStatus)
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

            // Local DNS Blocker & IOC Feed Categories Card
            TacticalCard(
                title = "Local DNS Blocker & IOC Categories",
                icon = Icons.Default.Security,
                status = EvidenceStatus.ACTIVE
            ) {
                Text(
                    text = "Selectively toggle threat intelligence and IOC feed categories for the local DNS privacy firewall.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PhosphorTextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))

                val blockerConfig = vpnState.dnsBlockerConfig

                // Spyware C2 Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(text = "Spyware C2", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = PhosphorTextPrimary)
                        Text(text = "Citizen Lab & Amnesty Tech IOCs (Verified)", style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)
                    }
                    Switch(
                        checked = blockerConfig.spywareC2Enabled,
                        onCheckedChange = { onToggleDnsCategory(IocCategory.SPYWARE_C2, it) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("dns_toggle_spyware_c2")
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Malware Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(text = "Malware", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = PhosphorTextPrimary)
                        Text(text = "URLhaus & ThreatFox Feed IOCs", style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)
                    }
                    Switch(
                        checked = blockerConfig.malwareEnabled,
                        onCheckedChange = { onToggleDnsCategory(IocCategory.MALWARE, it) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("dns_toggle_malware")
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Trackers Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(text = "Trackers", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = PhosphorTextPrimary)
                        Text(text = "Ad-tech & telemetry analytics domains", style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)
                    }
                    Switch(
                        checked = blockerConfig.trackersEnabled,
                        onCheckedChange = { onToggleDnsCategory(IocCategory.TRACKERS, it) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("dns_toggle_trackers")
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Include Unverified Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(text = "Include Unverified Feeds", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = PhosphorTextPrimary)
                        Text(text = "Opt-in to unverified automated feeds", style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)
                    }
                    Switch(
                        checked = blockerConfig.includeUnverified,
                        onCheckedChange = { onUpdateDnsBlockerConfig(blockerConfig.copy(includeUnverified = it)) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("dns_toggle_unverified")
                    )
                }
            }

            // Local DNS Blocker & IOC Feed Categories Card
            TacticalCard(
                title = "Local DNS Blocker & IOC Categories",
                icon = Icons.Default.Security,
                status = EvidenceStatus.ACTIVE
            ) {
                Text(
                    text = "Selectively toggle threat intelligence and IOC feed categories for the local DNS privacy firewall.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PhosphorTextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))

                val blockerConfig = vpnState.dnsBlockerConfig

                // Spyware C2 Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(text = "Spyware C2", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = PhosphorTextPrimary)
                        Text(text = "Citizen Lab & Amnesty Tech IOCs (Verified)", style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)
                    }
                    Switch(
                        checked = blockerConfig.spywareC2Enabled,
                        onCheckedChange = { onToggleDnsCategory(IocCategory.SPYWARE_C2, it) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("dns_toggle_spyware_c2")
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Malware Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(text = "Malware", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = PhosphorTextPrimary)
                        Text(text = "URLhaus & ThreatFox Feed IOCs", style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)
                    }
                    Switch(
                        checked = blockerConfig.malwareEnabled,
                        onCheckedChange = { onToggleDnsCategory(IocCategory.MALWARE, it) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("dns_toggle_malware")
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Trackers Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(text = "Trackers", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = PhosphorTextPrimary)
                        Text(text = "Ad-tech & telemetry analytics domains", style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)
                    }
                    Switch(
                        checked = blockerConfig.trackersEnabled,
                        onCheckedChange = { onToggleDnsCategory(IocCategory.TRACKERS, it) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("dns_toggle_trackers")
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Include Unverified Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(text = "Include Unverified Feeds", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = PhosphorTextPrimary)
                        Text(text = "Opt-in to unverified automated feeds", style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)
                    }
                    Switch(
                        checked = blockerConfig.includeUnverified,
                        onCheckedChange = { onUpdateDnsBlockerConfig(blockerConfig.copy(includeUnverified = it)) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("dns_toggle_unverified")
                    )
                }
            }

            // MapLibre Built-In Satellite Imagery Presets (zero manual URL entry)
            TacticalCard(
                title = "MapLibre Satellite Tile Provider",
                icon = Icons.Default.Map,
                status = EvidenceStatus.ACTIVE
            ) {
                val esriUrl = com.uzylabs.sentinelshield.prosec.repositories.OpenStreetMapProvider.ESRI_WORLD_IMAGERY_TILE_URL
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

            // Battery Management Guide Card
            TacticalCard(
                title = "Battery Management Guide",
                icon = Icons.Default.BatterySaver,
                status = if (isBatteryUnrestricted) EvidenceStatus.ACTIVE else EvidenceStatus.ACTIVE_UNVERIFIED
            ) {
                TelemetryRow(
                    "Android Optimization Status",
                    if (isBatteryUnrestricted) "UNRESTRICTED (EXEMPTED)" else "OPTIMIZED (SYSTEM MANAGED)",
                    accentColor = if (isBatteryUnrestricted) PhosphorSecondaryGreen else PhosphorAmber
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "To prevent Android Doze or OEM battery savers from pausing the background cellular telemetry listener during long field sessions:",
                    style = MaterialTheme.typography.bodySmall,
                    color = PhosphorTextSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "1. Open Settings > Apps > Sentinel Shield > Battery.\n2. Select \"Unrestricted\" (or Disable Battery Optimization).\n3. Keep the foreground notification active while monitoring.",
                    style = MaterialTheme.typography.labelSmall,
                    color = PhosphorTextPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        val optIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(optIntent) }
                            .onFailure { runCatching { context.startActivity(fallbackIntent) } }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("settings_battery_optimization_button")
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("CONFIGURE BATTERY OPTIMIZATION", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            // About / Legal — compact AI Studio-inspired information panel.
            TacticalCard(
                title = "About Sentinel Shield PRO",
                icon = Icons.Default.Info,
                status = EvidenceStatus.ACTIVE_UNVERIFIED
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = PhosphorSurfaceElevated,
                        border = androidx.compose.foundation.BorderStroke(1.dp, PhosphorBorder)
                    ) {
                        Icon(
                            Icons.Default.Shield,
                            contentDescription = "Sentinel Shield PRO",
                            tint = PhosphorPrimary,
                            modifier = Modifier.padding(14.dp).size(28.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "SENTINEL SHIELD PRO",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PhosphorTextPrimary
                        )
                        Text(
                            "Android security awareness & wireless diagnostics",
                            style = MaterialTheme.typography.bodySmall,
                            color = PhosphorTextSecondary
                        )
                        Text(
                            "VERSION ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelSmall,
                            color = PhosphorPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                TelemetryRow("Application ID", context.packageName)
                TelemetryRow("Android API", "SDK ${android.os.Build.VERSION.SDK_INT}")
                TelemetryRow("Minimum Android", "Android 7.0 · API 24")
                TelemetryRow("UI & platform", "Kotlin · Jetpack Compose · Material 3")
                TelemetryRow("Data status", "Device and permission dependent", accentColor = PhosphorAmber)

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "CAPABILITIES",
                    style = MaterialTheme.typography.labelMedium,
                    color = PhosphorPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Cellular signal and cell observations · Wi-Fi and BLE diagnostics · GNSS status · network checks · WireGuard VPN · local evidence history.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PhosphorTextSecondary
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "PRIVACY & PERMISSIONS",
                    style = MaterialTheme.typography.labelMedium,
                    color = PhosphorPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Location, phone-state, Bluetooth and notification access are used only for corresponding features and remain subject to Android permission controls. This app does not request READ_PHONE_NUMBERS. Denied or unavailable access must be shown as unavailable, not bypassed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PhosphorTextSecondary
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "SECURITY LIMITATIONS",
                    style = MaterialTheme.typography.labelMedium,
                    color = PhosphorAmber,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "This app provides diagnostic observations and heuristic indicators. It cannot guarantee detection of all malware, spyware, rogue base stations or advanced network attacks. An anomaly is not proof of malicious activity. VPN use does not make a user anonymous.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PhosphorTextSecondary
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "RELEASE VERIFICATION",
                    style = MaterialTheme.typography.labelMedium,
                    color = PhosphorPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Production release status: verification pending. Use only a signed, checksum-verified official release. Debug builds are for testing and are not production downloads.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PhosphorTextSecondary
                )
                Text(
                    "Sentinel Shield PRO · Privacy-first diagnostics",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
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
