package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.EvidenceStatus
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.viewmodel.SentinelViewModel

enum class SentinelTab(
    val title: String,
    val icon: ImageVector,
    val testTag: String
) {
    DASHBOARD("Dashboard", Icons.Default.Dashboard, "nav_dashboard"),
    RADAR("Radar", Icons.Default.Radar, "nav_radar"),
    MAP("Map", Icons.Default.Map, "nav_map"),
    INTELLIGENCE("Intel", Icons.Default.CellTower, "nav_intelligence"),
    SETTINGS("Settings", Icons.Default.Settings, "nav_settings")
}

enum class IntelligenceSubTab(val label: String) {
    TOWERS("TOWERS"),
    SIGNAL("SIGNAL"),
    NETWORK("NETWORK"),
    SECURITY("SECURITY")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                SentinelMainApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SentinelMainApp(
    viewModel: SentinelViewModel = viewModel()
) {
    val state by viewModel.systemState.collectAsStateWithLifecycle()
    val selectedCell by viewModel.selectedCell.collectAsStateWithLifecycle()
    val selectedCellEntity by viewModel.selectedCellEntity.collectAsStateWithLifecycle()
    val selectedObservation by viewModel.selectedRadarObservation.collectAsStateWithLifecycle()
    val radarFilter by viewModel.radarFilter.collectAsStateWithLifecycle()
    val mapLayers by viewModel.mapLayers.collectAsStateWithLifecycle()
    val persistedRecordCount by viewModel.persistedRecordCount.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(SentinelTab.DASHBOARD) }
    var intelSubTab by remember { mutableStateOf(IntelligenceSubTab.TOWERS) }

    // Lifecycle-aware Smart Compass: run only when Radar or Map is active to conserve battery
    DisposableEffect(currentTab) {
        val needsCompass = currentTab == SentinelTab.RADAR || currentTab == SentinelTab.MAP
        if (needsCompass) {
            viewModel.startCompass()
        }
        onDispose {
            if (needsCompass) {
                viewModel.stopCompass()
            }
        }
    }

    BackHandler(enabled = currentTab != SentinelTab.DASHBOARD) {
        currentTab = SentinelTab.DASHBOARD
    }

    val servingTech = state.cellular.servingCell?.technology ?: "NO CELL"
    val batteryPct = state.battery.levelPercent

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(PhosphorBgPrimary),
        containerColor = PhosphorBgPrimary,
        contentColor = PhosphorTextPrimary,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        state.serviceState.isForegroundRunning -> PhosphorPrimary
                                        state.cellular.status == EvidenceStatus.ACTIVE -> PhosphorSecondaryGreen
                                        else -> PhosphorAmber
                                    }
                                )
                        )
                        Column {
                            Text(
                                text = "SENTINEL SHIELD PRO",
                                fontSize = 15.sp,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = PhosphorTextPrimary,
                                letterSpacing = 0.4.sp
                            )
                            Text(
                                text = buildString {
                                    append(if (state.serviceState.isForegroundRunning) "FGS LIVE" else "STANDBY")
                                    append(" · ")
                                    append(servingTech)
                                },
                                fontSize = 10.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = PhosphorPrimary
                            )
                        }
                    }
                },
                actions = {
                    // Real Battery % Indicator
                    if (batteryPct != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(PhosphorSurface)
                                .border(0.5.dp, PhosphorBorder, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = if (state.battery.isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
                                contentDescription = "Battery Level",
                                tint = if (batteryPct <= 20 && !state.battery.isCharging) PhosphorAmber else PhosphorSecondaryGreen,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "$batteryPct%",
                                fontSize = 10.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = PhosphorTextPrimary
                            )
                        }
                    }

                    IconButton(
                        onClick = { viewModel.refreshAllTelemetry() },
                        enabled = !state.isRefreshing,
                        modifier = Modifier.testTag("appbar_refresh_action")
                    ) {
                        if (state.isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = PhosphorPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh Telemetry",
                                tint = PhosphorPrimary
                            )
                        }
                    }

                    IconButton(
                        onClick = { currentTab = SentinelTab.SETTINGS },
                        modifier = Modifier.testTag("appbar_settings_shortcut")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings Shortcut",
                            tint = PhosphorCyan
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = PhosphorBgSecondary,
                    titleContentColor = PhosphorTextPrimary
                ),
                modifier = Modifier.border(
                    width = 0.5.dp,
                    color = PhosphorBorder,
                    shape = RectangleShape
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = PhosphorBgSecondary,
                contentColor = PhosphorTextSecondary,
                tonalElevation = 0.dp,
                windowInsets = WindowInsets.navigationBars,
                modifier = Modifier.border(
                    width = 0.5.dp,
                    color = PhosphorBorder,
                    shape = RectangleShape
                )
            ) {
                SentinelTab.entries.forEach { tab ->
                    val isSelected = currentTab == tab
                    NavigationBarItem(
                        selected = isSelected,
                        onClick = { currentTab = tab },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.title,
                                modifier = Modifier.size(21.dp)
                            )
                        },
                        label = {
                            Text(
                                text = tab.title,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = PhosphorPrimary,
                            selectedTextColor = PhosphorPrimary,
                            unselectedIconColor = TextMuted,
                            unselectedTextColor = TextMuted,
                            indicatorColor = PhosphorSurfaceElevated
                        ),
                        modifier = Modifier.testTag(tab.testTag)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                SentinelTab.DASHBOARD -> DashboardScreen(
                    state = state,
                    onRefresh = { viewModel.refreshAllTelemetry() },
                    onStartService = { viewModel.startTelemetryService() },
                    onStopService = { viewModel.stopTelemetryService() },
                    onNavigateToTowers = {
                        intelSubTab = IntelligenceSubTab.TOWERS
                        currentTab = SentinelTab.INTELLIGENCE
                    },
                    onNavigateToRadar = { currentTab = SentinelTab.RADAR },
                    onNavigateToMap = { currentTab = SentinelTab.MAP },
                    onNavigateToNetwork = {
                        intelSubTab = IntelligenceSubTab.NETWORK
                        currentTab = SentinelTab.INTELLIGENCE
                    },
                    onNavigateToSecurity = {
                        intelSubTab = IntelligenceSubTab.SECURITY
                        currentTab = SentinelTab.INTELLIGENCE
                    }
                )
                SentinelTab.RADAR -> RadarScreen(
                    state = state,
                    selectedCellEntity = selectedCellEntity,
                    selectedObservation = selectedObservation,
                    activeFilter = radarFilter,
                    onSelectCellEntity = { viewModel.selectCellEntity(it) },
                    onSelectObservation = { viewModel.selectRadarObservation(it) },
                    onSetFilter = { viewModel.setRadarFilter(it) },
                    onNavigateToMap = { currentTab = SentinelTab.MAP },
                    onRefresh = { viewModel.refreshAllTelemetry() }
                )
                SentinelTab.MAP -> TacticalMapScreen(
                    state = state,
                    mapLayers = mapLayers,
                    selectedCellEntity = selectedCellEntity,
                    onSelectCellEntity = { viewModel.selectCellEntity(it) },
                    onToggleLayer = { viewModel.toggleMapLayer(it) },
                    onNavigateToRadar = { currentTab = SentinelTab.RADAR },
                    onRefresh = { viewModel.refreshAllTelemetry() }
                )
                SentinelTab.INTELLIGENCE -> Column(modifier = Modifier.fillMaxSize()) {
                    TabRow(
                        selectedTabIndex = intelSubTab.ordinal,
                        containerColor = PhosphorBgSecondary,
                        contentColor = PhosphorPrimary
                    ) {
                        IntelligenceSubTab.entries.forEach { sub ->
                            Tab(
                                selected = intelSubTab == sub,
                                onClick = { intelSubTab = sub },
                                text = {
                                    Text(
                                        text = sub.label,
                                        fontSize = 11.sp,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                modifier = Modifier.testTag("intel_subtab_${sub.name.lowercase()}")
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        when (intelSubTab) {
                            IntelligenceSubTab.TOWERS -> CellTowersScreen(
                                state = state,
                                selectedCell = selectedCell,
                                onSelectCell = { viewModel.selectCell(it) },
                                onRefresh = { viewModel.refreshAllTelemetry() }
                            )
                            IntelligenceSubTab.SIGNAL -> SignalIntelScreen(
                                state = state,
                                onRefresh = { viewModel.refreshAllTelemetry() }
                            )
                            IntelligenceSubTab.NETWORK -> NetworkAuditScreen(
                                state = state,
                                onRunProbe = { viewModel.runConnectivityProbe() },
                                onRunSpeedTest = { viewModel.runSpeedTest() },
                                onRefresh = { viewModel.refreshAllTelemetry() }
                            )
                            IntelligenceSubTab.SECURITY -> SecurityCenterScreen(
                                state = state,
                                onRefresh = { viewModel.refreshAllTelemetry() }
                            )
                        }
                    }
                }
                SentinelTab.SETTINGS -> VpnSettingsScreen(
                    state = state,
                    persistedRecordCount = persistedRecordCount,
                    onSetRefreshInterval = { viewModel.setRefreshInterval(it) },
                    onStartService = { viewModel.startTelemetryService() },
                    onStopService = { viewModel.stopTelemetryService() },
                    onToggleWorkManager = { viewModel.setBackgroundWorkerEnabled(it) },
                    onClearHistory = { viewModel.clearPersistedHistory() },
                    onRefresh = { viewModel.refreshAllTelemetry() }
                )
            }
        }
    }
}
