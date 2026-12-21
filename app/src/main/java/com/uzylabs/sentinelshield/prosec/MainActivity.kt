package com.uzylabs.sentinelshield.prosec

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.uzylabs.sentinelshield.prosec.ai.configureAppCheck
import com.uzylabs.sentinelshield.prosec.audio.*
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.repositories.NotificationRepository
import com.uzylabs.sentinelshield.prosec.ui.screens.*
import com.uzylabs.sentinelshield.prosec.ui.theme.*
import com.uzylabs.sentinelshield.prosec.viewmodel.SentinelViewModel

enum class SentinelTab(
    val title: String,
    val icon: ImageVector,
    val iconRes: Int,
    val testTag: String
) {
    DASHBOARD("Dashboard", Icons.Default.Dashboard, R.drawable.ic_feature_dashboard, "nav_dashboard"),
    RADAR("Radar", Icons.Default.Radar, R.drawable.ic_feature_rf_band_scan, "nav_radar"),
    MAP("Map", Icons.Default.Map, R.drawable.ic_feature_location_privacy, "nav_map"),
    INTELLIGENCE("Intel", Icons.Default.CellTower, R.drawable.ic_feature_sim_guard, "nav_intelligence"),
    SETTINGS("Command", Icons.Default.Shield, R.drawable.ic_feature_privacy_shield, "nav_settings")
}

enum class IntelligenceSubTab(val label: String) {
    TOWERS("TOWERS"),
    STREAM("STREAM"),
    ANOMALIES("ANOMALIES"),
    GNSS("GNSS"),
    BLE("BLE"),
    WIFI("WI-FI"),
    SIGNAL("SIGNAL"),
    NETWORK("NET"),
    THREATS("SECURITY")
}

enum class CommandSubTab(val label: String) {
    SETTINGS("SYSTEM"),
    VPN("VPN"),
    EVIDENCE("EVIDENCE"),
    ALERTS("ALERTS"),
    AUDIO("AUDIO"),
    PERMISSIONS("PERMS")
}

class MainActivity : ComponentActivity() {
    private val deepLinkTarget = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        deepLinkTarget.value = intent?.getStringExtra(NotificationRepository.EXTRA_TARGET_SCREEN)
        setContent {
            SentinelMainApp(
                deepLinkScreen = deepLinkTarget.value,
                onConsumeDeepLink = { deepLinkTarget.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        deepLinkTarget.value = intent.getStringExtra(NotificationRepository.EXTRA_TARGET_SCREEN)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SentinelMainApp(
    deepLinkScreen: String? = null,
    onConsumeDeepLink: () -> Unit = {},
    viewModel: SentinelViewModel = viewModel()
) {
    val state by viewModel.systemState.collectAsStateWithLifecycle()
    val gnssEvidence by viewModel.gnssEvidence.collectAsStateWithLifecycle()
    val permissionState by viewModel.permissionState.collectAsStateWithLifecycle()
    val initSteps by viewModel.initSteps.collectAsStateWithLifecycle()
    val initCompleted by viewModel.initCompleted.collectAsStateWithLifecycle()
    val showWizard by viewModel.showPermissionWizard.collectAsStateWithLifecycle()

    val selectedCell by viewModel.selectedCell.collectAsStateWithLifecycle()
    val selectedCellEntity by viewModel.selectedCellEntity.collectAsStateWithLifecycle()
    val selectedObservation by viewModel.selectedRadarObservation.collectAsStateWithLifecycle()
    val radarFilter by viewModel.radarFilter.collectAsStateWithLifecycle()
    val mapLayers by viewModel.mapLayers.collectAsStateWithLifecycle()
    val mapStyleMode by viewModel.mapStyleMode.collectAsStateWithLifecycle()
    val customSatelliteUrl by viewModel.customSatelliteUrl.collectAsStateWithLifecycle()
    val openCellIdConfig by viewModel.openCellIdConfig.collectAsStateWithLifecycle()
    val verifiedTowers by viewModel.verifiedTowers.collectAsStateWithLifecycle()

    val securityEvents by viewModel.securityEvents.collectAsStateWithLifecycle()
    val deviceSecurity by viewModel.deviceSecurity.collectAsStateWithLifecycle()
    val lastLinkInspection by viewModel.lastLinkInspection.collectAsStateWithLifecycle()
    val geminiAnalysisState by viewModel.geminiAnalysisState.collectAsStateWithLifecycle()
    val notificationPrefs by viewModel.notificationPrefs.collectAsStateWithLifecycle()
    val notificationHistory by viewModel.notificationHistory.collectAsStateWithLifecycle()
    val unreadNotificationCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()
    val vpnState by viewModel.vpnState.collectAsStateWithLifecycle()

    val evidenceLogs by viewModel.evidenceLogs.collectAsStateWithLifecycle()
    val evidenceDomain by viewModel.evidenceDomainFilter.collectAsStateWithLifecycle()
    val evidenceQuery by viewModel.evidenceSearchQuery.collectAsStateWithLifecycle()
    val persistedRecordCount by viewModel.persistedRecordCount.collectAsStateWithLifecycle()
    val audioPrefs by viewModel.audioPrefs.collectAsStateWithLifecycle()
    val themePrefs by viewModel.themePrefs.collectAsStateWithLifecycle()
    val forensicExportState by viewModel.forensicExportState.collectAsStateWithLifecycle()
    val cellAnomalyRisk by viewModel.cellAnomalyRisk.collectAsStateWithLifecycle()
    val cellAnomalies by viewModel.cellAnomalies.collectAsStateWithLifecycle()
    val cloudAuthState by viewModel.cloudAuthState.collectAsStateWithLifecycle()
    val cloudSyncSummary by viewModel.cloudSyncSummary.collectAsStateWithLifecycle()
    val bridgeMetrics by viewModel.telephonyBridgeMetrics.collectAsStateWithLifecycle()
    val latestEnvelope by viewModel.latestTelephonyEnvelope.collectAsStateWithLifecycle()
    val isBridgeScanning by viewModel.isBridgeScanning.collectAsStateWithLifecycle()

    MyApplicationTheme(
        skin = themePrefs.skin,
        reducedMotion = themePrefs.reducedMotion
    ) {

    val appContext = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.attemptSilentCloudSignIn(appContext)
    }

    var showStartupSplash by remember { mutableStateOf(true) }
    var currentTab by remember { mutableStateOf(SentinelTab.DASHBOARD) }
    var intelSubTab by remember { mutableStateOf(IntelligenceSubTab.TOWERS) }
    var commandSubTab by remember { mutableStateOf(CommandSubTab.SETTINGS) }

    // Handle deep links from Security Notifications
    LaunchedEffect(deepLinkScreen) {
        if (deepLinkScreen != null) {
            showStartupSplash = false
            viewModel.dismissPermissionWizard()
            when (deepLinkScreen) {
                "THREAT_CENTER", "DEVICE_PROTECTION" -> {
                    currentTab = SentinelTab.INTELLIGENCE
                    intelSubTab = IntelligenceSubTab.THREATS
                }
                "CELL_ANOMALY", "ANOMALIES" -> {
                    currentTab = SentinelTab.INTELLIGENCE
                    intelSubTab = IntelligenceSubTab.ANOMALIES
                }
                "AUDIO", "AUDIO_SETTINGS" -> {
                    currentTab = SentinelTab.SETTINGS
                    commandSubTab = CommandSubTab.AUDIO
                }
                "SIGNAL" -> {
                    currentTab = SentinelTab.INTELLIGENCE
                    intelSubTab = IntelligenceSubTab.SIGNAL
                }
                "BLE_DISCOVERY" -> {
                    currentTab = SentinelTab.INTELLIGENCE
                    intelSubTab = IntelligenceSubTab.BLE
                }
                "VPN_CENTER" -> {
                    currentTab = SentinelTab.SETTINGS
                    commandSubTab = CommandSubTab.VPN
                }
                "PERMISSIONS" -> {
                    currentTab = SentinelTab.SETTINGS
                    commandSubTab = CommandSubTab.PERMISSIONS
                }
            }
            onConsumeDeepLink()
        }
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var isAppInForeground by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> {
                    isAppInForeground = true
                    viewModel.onAppForegrounded()
                }
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                    isAppInForeground = false
                    viewModel.onAppBackgrounded()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Lifecycle-aware Smart Compass tracking
    DisposableEffect(currentTab, showStartupSplash, isAppInForeground) {
        val needsCompass = isAppInForeground && !showStartupSplash &&
            (currentTab == SentinelTab.RADAR || currentTab == SentinelTab.MAP)
        if (needsCompass) viewModel.startCompass()
        onDispose { if (needsCompass) viewModel.stopCompass() }
    }

    if (showStartupSplash) {
        InitializationScreen(
            steps = initSteps,
            initCompleted = initCompleted,
            hasMissingCriticalPermissions = permissionState.hasCriticalMissing,
            onContinueToDashboard = {
                viewModel.dismissPermissionWizard()
                showStartupSplash = false
            },
            onOpenPermissionWizard = {
                showStartupSplash = false
            }
        )
        return@MyApplicationTheme
    }

    if (showWizard) {
        PermissionSetupWizard(
            permissionState = permissionState,
            vpnConsentIntent = viewModel.getVpnConsentIntent(),
            onPermissionsUpdated = { viewModel.refreshPermissions() },
            onContinue = { viewModel.dismissPermissionWizard() },
            isWizardModal = true
        )
        return@MyApplicationTheme
    }

    BackHandler(enabled = currentTab != SentinelTab.DASHBOARD) {
        currentTab = SentinelTab.DASHBOARD
    }

    val servingTech = state.cellular.servingCell?.technology ?: "NO CELL"
    val batteryPct = state.battery.levelPercent


    val vibrator = remember(appContext) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val manager = appContext.getSystemService(android.content.Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator
        }
    }
    var isVibrationMuted by remember { mutableStateOf(false) }
    LaunchedEffect(cellAnomalyRisk) {
        if ((cellAnomalyRisk == com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyRiskLevel.CRITICAL_ANOMALY ||
             cellAnomalyRisk == com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyRiskLevel.HIGH_ANOMALY) && !isVibrationMuted) {
            vibrator?.let { v ->
                if (v.hasVibrator()) {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        v.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 250, 150, 250, 150, 450), -1))
                    } else {
                        @Suppress("DEPRECATION")
                        v.vibrate(longArrayOf(0, 250, 150, 250, 150, 450), -1)
                    }
                }
            }
        }
    }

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
                                letterSpacing = 0.4.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(if (state.serviceState.isForegroundRunning) "FGS LIVE" else "STANDBY")
                                    append(" · ")
                                    append(servingTech)
                                    if (vpnState.connectionStatus == com.uzylabs.sentinelshield.prosec.model.VpnConnectionStatus.CONNECTED) {
                                        append(" · WG VPN")
                                    }
                                },
                                fontSize = 10.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = PhosphorPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    if (batteryPct != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(PhosphorSurface)
                                .border(0.8.dp, PhosphorBorder, RoundedCornerShape(999.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                                fontWeight = FontWeight.SemiBold,
                                color = PhosphorTextPrimary
                            )
                        }
                    }

                    IconButton(
                        onClick = { viewModel.startManualScan() },
                        enabled = !state.isRefreshing,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("appbar_refresh_action")
                    ) {
                        if (state.isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = PhosphorPrimary, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh Telemetry", tint = PhosphorPrimary)
                        }
                    }

                    Box(modifier = Modifier.wrapContentSize()) {
                        IconButton(
                            onClick = {
                                commandSubTab = CommandSubTab.ALERTS
                                currentTab = SentinelTab.SETTINGS
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("appbar_notification_bell")
                        ) {
                            Icon(Icons.Default.Notifications, contentDescription = "Notification Center", tint = PhosphorPrimary)
                        }
                        if (unreadNotificationCount > 0) {
                            Badge(
                                containerColor = PhosphorRed,
                                contentColor = Color.White,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-4).dp, y = 4.dp)
                            ) {
                                Text(
                                    text = if (unreadNotificationCount > 99) "99+" else unreadNotificationCount.toString(),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            commandSubTab = CommandSubTab.SETTINGS
                            currentTab = SentinelTab.SETTINGS
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("appbar_settings_shortcut")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings Shortcut", tint = PhosphorCyan)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = PhosphorBgSecondary,
                    titleContentColor = PhosphorTextPrimary
                ),
                modifier = Modifier.border(0.5.dp, PhosphorBorderSubtle, RectangleShape)
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = PhosphorBgSecondary,
                contentColor = PhosphorTextSecondary,
                tonalElevation = 4.dp,
                windowInsets = WindowInsets.navigationBars,
                modifier = Modifier.border(0.5.dp, PhosphorBorderSubtle, RectangleShape)
            ) {
                SentinelTab.entries.forEach { tab ->
                    val isSelected = currentTab == tab
                    NavigationBarItem(
                        selected = isSelected,
                        onClick = { currentTab = tab },
                        icon = {
                            Icon(
                                painter = painterResource(tab.iconRes),
                                contentDescription = tab.title,
                                modifier = Modifier.size(21.dp),
                                tint = Color.Unspecified
                            )
                        },
                        label = {
                            Text(
                                text = tab.title,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if ((cellAnomalyRisk == com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyRiskLevel.CRITICAL_ANOMALY ||
                 cellAnomalyRisk == com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyRiskLevel.HIGH_ANOMALY)) {
                Surface(
                    color = if (cellAnomalyRisk == com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyRiskLevel.CRITICAL_ANOMALY) PhosphorRed.copy(alpha = 0.94f) else PhosphorOrange.copy(alpha = 0.94f),
                    contentColor = Color.Black,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("global_anomaly_warning_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(20.dp))
                            Column {
                                Text(
                                    text = if (cellAnomalyRisk == com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyRiskLevel.CRITICAL_ANOMALY) "CRITICAL CELLULAR ANOMALY DETECTED" else "HIGH CELLULAR RISK DETECTED",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = cellAnomalies.firstOrNull()?.title ?: "Unencrypted base station or TAC mutation detected.",
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = { isVibrationMuted = true },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("MUTE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                            }
                            Button(
                                onClick = {
                                    currentTab = SentinelTab.INTELLIGENCE
                                    intelSubTab = IntelligenceSubTab.ANOMALIES
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Black, contentColor = Color.White),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("global_banner_inspect_button")
                            ) {
                                Text("INSPECT", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
            ) {
            when (currentTab) {
                SentinelTab.DASHBOARD -> DashboardScreen(
                    state = state,
                    onRefresh = { viewModel.startManualScan() },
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
                        intelSubTab = IntelligenceSubTab.THREATS
                        currentTab = SentinelTab.INTELLIGENCE
                    },
                    onStartRfBandScan = { viewModel.startRfBandScan() },
                    onStopRfBandScan = { viewModel.stopRfBandScan() },
                    onOpenPermissions = {
                        commandSubTab = CommandSubTab.PERMISSIONS
                        currentTab = SentinelTab.SETTINGS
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
                    onRefresh = { viewModel.startManualScan() },
                    cellAnomalies = cellAnomalies,
                    cellAnomalyRisk = cellAnomalyRisk,
                    onNavigateToAnomalies = {
                        intelSubTab = IntelligenceSubTab.ANOMALIES
                        currentTab = SentinelTab.INTELLIGENCE
                    },
                    onOpenPermissions = {
                        commandSubTab = CommandSubTab.PERMISSIONS
                        currentTab = SentinelTab.SETTINGS
                    }
                )
                SentinelTab.MAP -> TacticalMapScreen(
                    state = state,
                    gnss = gnssEvidence,
                    mapLayers = mapLayers,
                    mapStyleMode = mapStyleMode,
                    styleJson = remember(mapStyleMode, customSatelliteUrl) { viewModel.getCurrentMapStyleJson() },
                    openCellIdConfig = openCellIdConfig,
                    verifiedTowers = verifiedTowers,
                    selectedCellEntity = selectedCellEntity,
                    onSelectCellEntity = { viewModel.selectCellEntity(it) },
                    onToggleLayer = { viewModel.toggleMapLayer(it) },
                    onSelectMapStyle = { viewModel.setMapStyleMode(it) },
                    onNavigateToRadar = { currentTab = SentinelTab.RADAR },
                    onRefresh = { viewModel.startManualScan() }
                )
                SentinelTab.INTELLIGENCE -> Column(modifier = Modifier.fillMaxSize()) {
                    ScrollableTabRow(
                        selectedTabIndex = intelSubTab.ordinal,
                        containerColor = PhosphorBgSecondary,
                        contentColor = PhosphorPrimary,
                        edgePadding = 8.dp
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
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("intel_subtab_${sub.name.lowercase()}")
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        when (intelSubTab) {
                            IntelligenceSubTab.TOWERS -> CellTowersScreen(
                                state = state,
                                selectedCell = selectedCell,
                                onSelectCell = { viewModel.selectCell(it) },
                                onRefresh = { viewModel.startManualScan() },
                                onStartRfBandScan = { viewModel.startRfBandScan() },
                                onStopRfBandScan = { viewModel.stopRfBandScan() },
                                cellAnomalies = cellAnomalies,
                                cellAnomalyRisk = cellAnomalyRisk,
                                onNavigateToAnomalies = {
                                    intelSubTab = IntelligenceSubTab.ANOMALIES
                                },
                                onOpenPermissions = {
                                    commandSubTab = CommandSubTab.PERMISSIONS
                                    currentTab = SentinelTab.SETTINGS
                                }
                            )
                            IntelligenceSubTab.STREAM -> CellTelemetryScreen()
                            IntelligenceSubTab.GNSS -> GnssMonitorScreen(
                                gps = state.gps,
                                gnss = gnssEvidence,
                                isRefreshing = state.isRefreshing,
                                onRefresh = {
                                    viewModel.startLocationAndGnss()
                                    viewModel.startManualScan()
                                }
                            )
                            IntelligenceSubTab.BLE -> BleDiscoveryScreen(
                                ble = state.ble,
                                isRefreshing = state.isRefreshing,
                                onStartOrRefreshScan = { viewModel.bluetoothRepository.startOrRefreshScan() },
                                onStopScan = { viewModel.bluetoothRepository.stopScan() },
                                onClearDiscovered = { viewModel.bluetoothRepository.clearHistory() }
                            )
                            IntelligenceSubTab.WIFI -> WifiAnalysisScreen(
                                wifi = state.wifi,
                                isRefreshing = state.isRefreshing,
                                onRefresh = { viewModel.startManualScan() }
                            )
                            IntelligenceSubTab.SIGNAL -> SignalIntelScreen(
                                state = state,
                                onRefresh = { viewModel.startManualScan() },
                                onStartRfBandScan = { viewModel.startRfBandScan() },
                                onStopRfBandScan = { viewModel.stopRfBandScan() },
                                bridgeMetrics = bridgeMetrics,
                                latestEnvelope = latestEnvelope,
                                isBridgeScanning = isBridgeScanning,
                                onTriggerActiveScan = { viewModel.triggerActiveModemScan() }
                            )
                            IntelligenceSubTab.NETWORK -> NetworkAuditScreen(
                                state = state,
                                onRunProbe = { viewModel.runConnectivityProbe() },
                                onRunSpeedTest = { viewModel.runSpeedTest() },
                                onRefresh = { viewModel.startManualScan() }
                            )
                            IntelligenceSubTab.THREATS -> ThreatCenterScreen(
                                securityEvents = securityEvents,
                                deviceSecurity = deviceSecurity,
                                lastLinkInspection = lastLinkInspection,
                                onInspectUrl = { viewModel.inspectUrl(it) },
                                onRefresh = {
                                    viewModel.refreshDeviceSecurity()
                                    viewModel.startManualScan()
                                },
                                isRefreshing = state.isRefreshing,
                                geminiAnalysisState = geminiAnalysisState,
                                onAnalyzeWithGemini = { viewModel.analyzeSecurityWithGemini() }
                            )
                            IntelligenceSubTab.ANOMALIES -> CellAnomalyScreen(
                                currentRisk = cellAnomalyRisk,
                                findings = cellAnomalies,
                                totalPersistedCount = persistedRecordCount,
                                onRunAudit = { viewModel.cellAnomalyDetector.audit(viewModel.persistedCellTelemetry.value) }
                            )
                        }
                    }
                }
                SentinelTab.SETTINGS -> Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PhosphorBgSecondary)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CommandSubTab.entries.forEach { sub ->
                            FilterChip(
                                selected = commandSubTab == sub,
                                onClick = { commandSubTab = sub },
                                label = { Text(sub.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PhosphorPrimary.copy(alpha = 0.22f),
                                    selectedLabelColor = PhosphorPrimary
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .testTag("cmd_subtab_${sub.name.lowercase()}")
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        when (commandSubTab) {
                            CommandSubTab.SETTINGS -> VpnSettingsScreen(
                                state = state,
                                vpnState = vpnState,
                                persistedRecordCount = persistedRecordCount,
                                openCellIdConfig = openCellIdConfig,
                                customSatelliteUrl = customSatelliteUrl,
                                permissionState = permissionState,
                                onToggleOpenCellIdConsent = { viewModel.setOpenCellIdExternalLookupConsent(it) },
                                onSaveOpenCellIdKey = { viewModel.saveOpenCellIdKey(it) },
                                onSaveDualOpenCellIdKeys = { primary, secondary -> viewModel.saveDualOpenCellIdKeys(primary, secondary) },
                                 onSetPreferredKeyTier = { viewModel.setPreferredKeyTier(it) },
                                onClearOpenCellIdOverrides = { viewModel.clearOpenCellIdOverrides() },
                                onClearTowerCache = { viewModel.clearTowerCache() },
                                onSaveSatelliteUrl = { viewModel.setSatelliteTileUrl(it) },
                                onSetRefreshInterval = { viewModel.setRefreshInterval(it) },
                                onStartService = { viewModel.startTelemetryService() },
                                onStopService = { viewModel.stopTelemetryService() },
                                onToggleWorkManager = { viewModel.setBackgroundWorkerEnabled(it) },
                                onClearHistory = { viewModel.clearPersistedHistory() },
                                onToggleDnsCategory = { cat, enabled -> viewModel.toggleDnsCategory(cat, enabled) },
                                onUpdateDnsBlockerConfig = { cfg -> viewModel.updateDnsBlockerConfig(cfg) },
                                onOpenPermissionWizard = { commandSubTab = CommandSubTab.PERMISSIONS },
                                onOpenNotifications = { commandSubTab = CommandSubTab.ALERTS },
                                onOpenEvidenceArchive = { commandSubTab = CommandSubTab.EVIDENCE },
                                onOpenVpnCenter = { commandSubTab = CommandSubTab.VPN },
                                onRefresh = { viewModel.startManualScan() },
                                cloudAuthState = cloudAuthState,
                                cloudSyncSummary = cloudSyncSummary,
                                onGoogleSignIn = { viewModel.signInWithGoogle(appContext) },
                                onGoogleSignOut = { viewModel.signOutFromCloud(appContext) },
                                onCloudSyncNow = { viewModel.syncNowToCloud() },
                                onDismissCloudError = { viewModel.dismissCloudAuthError() },
                                themePrefs = themePrefs,
                                onSelectSkin = { viewModel.setAppSkin(it) },
                                onToggleReducedMotion = { viewModel.setReducedMotion(it) },
                                bridgeMetrics = bridgeMetrics,
                                latestEnvelope = latestEnvelope,
                                isBridgeScanning = isBridgeScanning,
                                onTriggerActiveScan = { viewModel.triggerActiveModemScan() }
                            )
                            CommandSubTab.VPN -> VpnCenterScreen(
                                vpnState = vpnState,
                                getConsentIntent = { viewModel.getVpnConsentIntent() },
                                onSelectProtocol = { viewModel.selectVpnProtocol(it) },
                                onSaveWireGuardConfig = { viewModel.saveWireGuardConfig(it) },
                                onProvisionFreeWireGuard = { viewModel.provisionFreeWireGuard(autoConnect = false) },
                                onClearConfig = { viewModel.clearWireGuardConfig() },
                                onConnect = { viewModel.connectVpn() },
                                onDisconnect = { viewModel.disconnectVpn() },
                                onRefreshPermissionAndDns = { viewModel.refreshVpnPermissionAndDns() },
                                onRunIpLeakCheck = { viewModel.runIpLeakCheck() },
                                onFetchFreeOpenVpnServers = { viewModel.fetchFreeOpenVpnDirectory() },
                                onSelectOpenVpnServer = { viewModel.selectOpenVpnServer(it) },
                                onExportSelectedOvpn = { cb -> viewModel.exportSelectedOpenVpnProfile(cb) }
                            )
                            CommandSubTab.EVIDENCE -> EvidenceReportsScreen(
                                logs = evidenceLogs,
                                activeDomain = evidenceDomain,
                                searchQuery = evidenceQuery,
                                onFilterChanged = { dom, q -> viewModel.setEvidenceFilter(dom, q) },
                                onDeleteLog = { viewModel.deleteEvidenceEntry(it) },
                                onClearAll = { viewModel.clearAllEvidence() },
                                onExportCsv = { cb -> viewModel.exportEvidenceCsv(cb) },
                                onExportPdf = { cb -> viewModel.exportEvidencePdf(cb) },
                                onExportForensics = { format, cb -> viewModel.exportForensics(format, cb) },
                                cloudSyncSummary = cloudSyncSummary,
                                forensicExportState = forensicExportState,
                                onDismissForensicState = { viewModel.dismissForensicExportState() }
                            )
                            CommandSubTab.ALERTS -> NotificationCenterScreen(
                                notifications = notificationHistory,
                                onMarkAsRead = { viewModel.markNotificationAsRead(it) },
                                onMarkAllAsRead = { viewModel.markAllNotificationsAsRead() },
                                onDeleteNotification = { viewModel.deleteNotification(it) },
                                onClearHistory = { viewModel.clearNotificationHistory() },
                                onNavigateToTarget = { target ->
                                    when (target) {
                                        "THREAT_CENTER", "DEVICE_PROTECTION" -> {
                                            currentTab = SentinelTab.INTELLIGENCE
                                            intelSubTab = IntelligenceSubTab.THREATS
                                        }
                                        "SIGNAL" -> {
                                            currentTab = SentinelTab.INTELLIGENCE
                                            intelSubTab = IntelligenceSubTab.SIGNAL
                                        }
                                        "BLE_DISCOVERY" -> {
                                            currentTab = SentinelTab.INTELLIGENCE
                                            intelSubTab = IntelligenceSubTab.BLE
                                        }
                                        "VPN_CENTER" -> {
                                            currentTab = SentinelTab.SETTINGS
                                            commandSubTab = CommandSubTab.VPN
                                        }
                                        else -> {
                                            currentTab = SentinelTab.DASHBOARD
                                        }
                                    }
                                }
                            )
                            CommandSubTab.AUDIO -> AudioSettingsScreen(
                                prefs = audioPrefs,
                                onUpdatePrefs = { viewModel.updateAudioPrefs(it) },
                                onTestSound = { viewModel.playSound(it) },
                                onResetDefaults = { viewModel.resetAudioPrefs() }
                            )
                            CommandSubTab.PERMISSIONS -> PermissionSetupWizard(
                                permissionState = permissionState,
                                vpnConsentIntent = viewModel.getVpnConsentIntent(),
                                onPermissionsUpdated = { viewModel.refreshPermissions() },
                                onContinue = { commandSubTab = CommandSubTab.SETTINGS },
                                isWizardModal = false
                            )
                        }
                    }
                }
            }
        }
      }
    }
    }
}
