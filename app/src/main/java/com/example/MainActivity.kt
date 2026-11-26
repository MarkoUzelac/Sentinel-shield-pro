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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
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
    TACTICAL_MAP("Map", Icons.Default.Map, "nav_map"),
    CELL_TOWERS("Towers", Icons.Default.CellTower, "nav_towers"),
    RADAR("Radar", Icons.Default.Radar, "nav_radar"),
    SIGNAL_INTEL("Signal", Icons.Default.SignalCellularAlt, "nav_signal"),
    NETWORK_AUDIT("Network", Icons.Default.Speed, "nav_network"),
    SECURITY_CENTER("Security", Icons.Default.Shield, "nav_security"),
    VPN_SETTINGS("Settings", Icons.Default.Settings, "nav_settings")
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
    val selectedObservation by viewModel.selectedRadarObservation.collectAsStateWithLifecycle()
    val radarFilter by viewModel.radarFilter.collectAsStateWithLifecycle()
    val mapLayers by viewModel.mapLayers.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(SentinelTab.DASHBOARD) }

    BackHandler(enabled = currentTab != SentinelTab.DASHBOARD) {
        currentTab = SentinelTab.DASHBOARD
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(TacticalDarkBackground),
        containerColor = TacticalDarkBackground,
        contentColor = TextPrimary,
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
                                .background(if (state.cellular.status == EvidenceStatus.ACTIVE) NeonGreen else StatusStale)
                        )
                        Column {
                            Text(
                                text = "SENTINEL SHIELD PRO",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                text = currentTab.title.uppercase(),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = NeonCyan
                            )
                        }
                    }
                },
                actions = {
                    // Quick Scan / Refresh Button in App Bar
                    IconButton(
                        onClick = { viewModel.refreshAllTelemetry() },
                        enabled = !state.isRefreshing,
                        modifier = Modifier.testTag("appbar_refresh_action")
                    ) {
                        if (state.isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = NeonCyan,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh Telemetry",
                                tint = NeonCyan
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TacticalDarkSurface,
                    titleContentColor = TextPrimary
                ),
                modifier = Modifier.border(
                    width = 0.5.dp,
                    color = TacticalDarkCardBorder,
                    shape = androidx.compose.ui.graphics.RectangleShape
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = TacticalDarkSurface,
                contentColor = TextSecondary,
                tonalElevation = 0.dp,
                windowInsets = WindowInsets.navigationBars,
                modifier = Modifier.border(
                    width = 0.5.dp,
                    color = TacticalDarkCardBorder,
                    shape = androidx.compose.ui.graphics.RectangleShape
                )
            ) {
                // Show primary navigation destinations
                SentinelTab.values().forEach { tab ->
                    val isSelected = currentTab == tab
                    NavigationBarItem(
                        selected = isSelected,
                        onClick = { currentTab = tab },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.title,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        label = {
                            Text(
                                text = tab.title,
                                fontSize = 9.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = NeonCyan,
                            selectedTextColor = NeonCyan,
                            unselectedIconColor = TextMuted,
                            unselectedTextColor = TextMuted,
                            indicatorColor = TacticalDarkSurfaceVariant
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
                    onNavigateToTowers = { currentTab = SentinelTab.CELL_TOWERS },
                    onNavigateToRadar = { currentTab = SentinelTab.RADAR },
                    onNavigateToNetwork = { currentTab = SentinelTab.NETWORK_AUDIT },
                    onNavigateToSecurity = { currentTab = SentinelTab.SECURITY_CENTER }
                )
                SentinelTab.TACTICAL_MAP -> TacticalMapScreen(
                    state = state,
                    mapLayers = mapLayers,
                    selectedCell = selectedCell,
                    onSelectCell = { viewModel.selectCell(it) },
                    onToggleLayer = { viewModel.toggleMapLayer(it) },
                    onRefresh = { viewModel.refreshAllTelemetry() }
                )
                SentinelTab.CELL_TOWERS -> CellTowersScreen(
                    state = state,
                    selectedCell = selectedCell,
                    onSelectCell = { viewModel.selectCell(it) },
                    onRefresh = { viewModel.refreshAllTelemetry() }
                )
                SentinelTab.RADAR -> RadarScreen(
                    state = state,
                    selectedObservation = selectedObservation,
                    activeFilter = radarFilter,
                    onSelectObservation = { viewModel.selectRadarObservation(it) },
                    onSetFilter = { viewModel.setRadarFilter(it) },
                    onRefresh = { viewModel.refreshAllTelemetry() }
                )
                SentinelTab.SIGNAL_INTEL -> SignalIntelScreen(
                    state = state,
                    onRefresh = { viewModel.refreshAllTelemetry() }
                )
                SentinelTab.NETWORK_AUDIT -> NetworkAuditScreen(
                    state = state,
                    onRunProbe = { viewModel.runConnectivityProbe() },
                    onRunSpeedTest = { viewModel.runSpeedTest() },
                    onRefresh = { viewModel.refreshAllTelemetry() }
                )
                SentinelTab.SECURITY_CENTER -> SecurityCenterScreen(
                    state = state,
                    onRefresh = { viewModel.refreshAllTelemetry() }
                )
                SentinelTab.VPN_SETTINGS -> VpnSettingsScreen(
                    state = state,
                    onSetRefreshInterval = { viewModel.setRefreshInterval(it) },
                    onRefresh = { viewModel.refreshAllTelemetry() }
                )
            }
        }
    }
}
