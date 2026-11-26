package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.PermissionDashboardState
import com.example.ui.theme.*
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.PermissionStatus
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.google.accompanist.permissions.rememberPermissionState
import com.google.accompanist.permissions.shouldShowRationale

private enum class PermissionFeedbackState {
    GRANTED,
    NOT_REQUESTED,
    RATIONALE_NEEDED,
    PERMANENTLY_DENIED
}

/**
 * Staged PermissionSetupWizard built with Accompanist Permissions.
 * Gracefully explains and requests Location, Phone State, Notifications (Android 13+),
 * and optional BLE/System controls while handling Rationale, Permanently Denied,
 * and Limited Mode feedback without background nags.
 */
@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun PermissionSetupWizard(
    permissionState: PermissionDashboardState,
    vpnConsentIntent: Intent?,
    onPermissionsUpdated: () -> Unit,
    onContinue: () -> Unit,
    isWizardModal: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasRequestedLocation by rememberSaveable { mutableStateOf(false) }
    var hasRequestedPhone by rememberSaveable { mutableStateOf(false) }
    var hasRequestedNotifications by rememberSaveable { mutableStateOf(false) }
    var hasRequestedBle by rememberSaveable { mutableStateOf(false) }
    var feedbackBanner by rememberSaveable { mutableStateOf<String?>(null) }

    // Sync permission repository whenever user returns from Android System Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onPermissionsUpdated()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 1. Accompanist MultiplePermissionsState for Location (Fine + Coarse)
    val locationPermissionsState = rememberMultiplePermissionsState(
        permissions = listOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ),
        onPermissionsResult = { resultMap ->
            hasRequestedLocation = true
            val fineGranted = resultMap[Manifest.permission.ACCESS_FINE_LOCATION] == true
            val coarseGranted = resultMap[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            feedbackBanner = when {
                fineGranted -> "Precise GPS & RF location permission granted."
                coarseGranted -> "Coarse location granted only; precise GNSS & tower triangulation remain limited."
                else -> "Location access denied. GPS coordinates, GNSS sky-plot, and tower distance remain in limited mode."
            }
            onPermissionsUpdated()
        }
    )

    // 2. Accompanist MultiplePermissionsState for Telephony (READ_PHONE_STATE + READ_PHONE_NUMBERS on API 26+)
    val phonePermissionsList = remember {
        buildList {
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(Manifest.permission.READ_PHONE_NUMBERS)
            }
        }
    }
    val phonePermissionsState = rememberMultiplePermissionsState(
        permissions = phonePermissionsList,
        onPermissionsResult = { resultMap ->
            hasRequestedPhone = true
            val stateGranted = resultMap[Manifest.permission.READ_PHONE_STATE] == true
            val numbersGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                resultMap[Manifest.permission.READ_PHONE_NUMBERS] == true
            } else {
                stateGranted
            }
            feedbackBanner = when {
                stateGranted && numbersGranted -> "Cellular Phone State & SIM Subscription permissions granted."
                stateGranted -> "Phone State granted; SIM line number access remains limited."
                else -> "Phone State denied. Carrier subscription details and cellular radio downgrade alerts are restricted."
            }
            onPermissionsUpdated()
        }
    )

    // 3. Accompanist PermissionState for Notifications (API 33+)
    val notificationsPermissionState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        rememberPermissionState(
            permission = Manifest.permission.POST_NOTIFICATIONS,
            onPermissionResult = { granted ->
                hasRequestedNotifications = true
                feedbackBanner = if (granted) {
                    "Security & Foreground Monitor notifications enabled."
                } else {
                    "Notifications denied. Security alerts will still log locally to Room Evidence, without status-bar popups."
                }
                onPermissionsUpdated()
            }
        )
    } else null

    // 4. Optional Nearby BLE Permissions (API 31+) via Accompanist
    val blePermissionsList = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            emptyList()
        }
    }
    val blePermissionsState = if (blePermissionsList.isNotEmpty()) {
        rememberMultiplePermissionsState(
            permissions = blePermissionsList,
            onPermissionsResult = { resultMap ->
                hasRequestedBle = true
                val allOk = resultMap.values.all { it }
                feedbackBanner = if (allOk) {
                    "Bluetooth LE Scan & Connect granted."
                } else {
                    "Bluetooth LE permissions denied. Active BLE device discovery will stay paused."
                }
                onPermissionsUpdated()
            }
        )
    } else null

    // Combined Accompanist state for all core runtime permissions (Location + Phone State/Numbers + Notifications)
    val corePermissionsList = remember {
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(Manifest.permission.READ_PHONE_NUMBERS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    val coreBatchState = rememberMultiplePermissionsState(
        permissions = corePermissionsList,
        onPermissionsResult = { results ->
            hasRequestedLocation = true
            hasRequestedPhone = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                hasRequestedNotifications = true
            }
            val deniedCount = results.values.count { !it }
            feedbackBanner = if (deniedCount == 0) {
                "All core runtime permissions granted. Full telemetry operational."
            } else {
                "$deniedCount permission(s) declined. Review individual cards below to retry or open Android Settings."
            }
            onPermissionsUpdated()
        }
    )

    val vpnLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onPermissionsUpdated()
    }

    val openAppSettings = {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        )
    }

    val openLocationSettings = {
        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    }

    // Derive individual feedback states accurately
    val locationFeedback = when {
        locationPermissionsState.allPermissionsGranted -> PermissionFeedbackState.GRANTED
        locationPermissionsState.shouldShowRationale -> PermissionFeedbackState.RATIONALE_NEEDED
        hasRequestedLocation -> PermissionFeedbackState.PERMANENTLY_DENIED
        else -> PermissionFeedbackState.NOT_REQUESTED
    }

    val phoneFeedback = when {
        phonePermissionsState.allPermissionsGranted -> PermissionFeedbackState.GRANTED
        phonePermissionsState.shouldShowRationale -> PermissionFeedbackState.RATIONALE_NEEDED
        hasRequestedPhone -> PermissionFeedbackState.PERMANENTLY_DENIED
        else -> PermissionFeedbackState.NOT_REQUESTED
    }

    val notificationsFeedback = if (notificationsPermissionState == null) {
        PermissionFeedbackState.GRANTED
    } else {
        classifySinglePermission(notificationsPermissionState.status, hasRequestedNotifications)
    }

    val coreGrantedCount = listOf(locationFeedback, phoneFeedback, notificationsFeedback)
        .count { it == PermissionFeedbackState.GRANTED }

    val locationServicesEnabled = permissionState.items
        .firstOrNull { it.key == "location_services" }?.isGrantedOrEnabled ?: true
    val vpnAuthorized = permissionState.items
        .firstOrNull { it.key == "vpn_auth" }?.isGrantedOrEnabled ?: false

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PhosphorBgPrimary)
            .let { if (isWizardModal) it.statusBarsPadding().navigationBarsPadding() else it },
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "PERMISSION SETUP WIZARD",
                    style = MaterialTheme.typography.titleLarge,
                    color = PhosphorTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "ACCOMPANIST RUNTIME ACCESS · $coreGrantedCount/3 CORE GROUPS GRANTED",
                    style = MaterialTheme.typography.labelSmall,
                    color = PhosphorPrimary
                )
            }
            IconButton(
                onClick = openAppSettings,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("wizard_app_settings_button")
            ) {
                Icon(Icons.Default.Settings, contentDescription = "Open App Settings", tint = PhosphorCyan)
            }
        }

        // Core Progress Bar
        LinearProgressIndicator(
            progress = { coreGrantedCount / 3f },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = if (coreGrantedCount == 3) PhosphorSecondaryGreen else PhosphorPrimary,
            trackColor = PhosphorSurfaceElevated
        )

        // Feedback Banner when user grants/denies a prompt
        if (feedbackBanner != null) {
            val isWarning = feedbackBanner!!.contains("denied", ignoreCase = true) ||
                feedbackBanner!!.contains("declined", ignoreCase = true) ||
                feedbackBanner!!.contains("limited", ignoreCase = true)
            val bannerColor = if (isWarning) PhosphorAmber else PhosphorSecondaryGreen
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(bannerColor.copy(alpha = 0.14f))
                    .border(0.8.dp, bannerColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
                    .testTag("wizard_feedback_banner"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isWarning) Icons.Default.Info else Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = bannerColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = feedbackBanner!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = PhosphorTextPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Batch Staged Grant Card (for ungranted core permissions)
        if (!coreBatchState.allPermissionsGranted) {
            Card(
                colors = CardDefaults.cardColors(containerColor = PhosphorSurface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, PhosphorPrimary.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Approve Core Telemetry Permissions",
                            style = MaterialTheme.typography.titleSmall,
                            color = PhosphorTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Requests Location, Phone State, and Notifications in one staged Android flow.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PhosphorTextSecondary
                        )
                    }
                    Button(
                        onClick = { coreBatchState.launchMultiplePermissionRequest() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PhosphorPrimary,
                            contentColor = PhosphorBgPrimary
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("wizard_grant_staged_button")
                    ) {
                        Text("ALLOW CORE", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Permission Cards
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Location Card (Fine + Coarse)
            item(key = "loc_card") {
                AccompanistPermissionCard(
                    title = "Precise & Coarse Location",
                    icon = Icons.Default.MyLocation,
                    feedbackState = locationFeedback,
                    explanation = "Used by Android to read live GNSS satellite fixes, nearby cell tower IDs, and Wi-Fi scan data. Observations are stored locally by default. OpenCellID identifiers are sent externally only after you configure a personal key and explicitly enable the lookup; AI analysis has a separate confirmation before a redacted summary is sent to Firebase AI Logic.",
                    rationaleText = "Without Location access, Android blocks TelephonyManager cell identities and GPS fixes. Please allow Location to enable Radar, Map, and GNSS Sky-Plot.",
                    permanentlyDeniedText = "Location permission was denied permanently. Open Android App Settings -> Permissions -> Location and select 'Allow only while using the app'.",
                    impactText = "Affects: GPS/GNSS Sky-Plot, Cell Tower IDs, Wi-Fi Scan, Distance Calculation",
                    requestTestTag = "perm_enable_precise_gps",
                    onRequestPermission = { locationPermissionsState.launchMultiplePermissionRequest() },
                    onOpenSettings = openAppSettings
                )
            }

            // System Location Services toggle check
            item(key = "loc_sys_card") {
                SystemToggleCard(
                    title = "Android Location Services (Master Switch)",
                    isEnabled = locationServicesEnabled,
                    enabledText = "System Location Services are ON.",
                    disabledText = "Master Android Location switch is OFF. Even with runtime permissions granted, GNSS and radio location APIs return empty until enabled.",
                    actionLabel = "LOCATION SETTINGS",
                    testTag = "perm_enable_location_services",
                    onAction = openLocationSettings
                )
            }

            // 2. Phone State & SIM Numbers Card
            item(key = "phone_card") {
                AccompanistPermissionCard(
                    title = "Phone State & SIM Subscriptions",
                    icon = Icons.Default.CellTower,
                    feedbackState = phoneFeedback,
                    explanation = "Allows reading active SIM carrier info, subscription line identifiers, operator codes (MCC/MNC), network generation (2G/3G/4G/5G), and radio downgrade transitions.",
                    rationaleText = "Phone State & SIM Number permissions are strictly used for defensive RF telemetry and rogue-cell downgrade detection—Sentinel Shield never places calls or reads call audio.",
                    permanentlyDeniedText = "Phone permissions were blocked. Open Android App Settings -> Permissions -> Phone and grant access to restore cellular security monitoring.",
                    impactText = "Affects: SIM Operator, Multi-SIM Metadata, Cell Telemetry Service, 2G Downgrade Alerts",
                    requestTestTag = "perm_enable_cellular_access",
                    onRequestPermission = { phonePermissionsState.launchMultiplePermissionRequest() },
                    onOpenSettings = openAppSettings
                )
            }

            // 3. Notifications Card
            item(key = "notif_card") {
                AccompanistPermissionCard(
                    title = "Security & Monitor Notifications",
                    icon = Icons.Default.NotificationsActive,
                    feedbackState = notificationsFeedback,
                    explanation = "Displays persistent Foreground Telemetry status and high-priority cellular or Wi-Fi security anomaly alerts.",
                    rationaleText = "Allowing notifications ensures immediate alerts if your device steps down to unencrypted 2G GSM or connects to an open Wi-Fi network.",
                    permanentlyDeniedText = "Notifications are blocked in Android Settings. Alerts still log in Evidence Archive, or enable notifications in App Settings for live banners.",
                    impactText = "Affects: 5-Channel Security Alerts & Foreground Service Status Bar",
                    requestTestTag = "perm_enable_notifications",
                    onRequestPermission = { notificationsPermissionState?.launchPermissionRequest() },
                    onOpenSettings = openAppSettings
                )
            }

            // 4. Optional Bluetooth LE Card (API 31+)
            if (blePermissionsState != null) {
                item(key = "ble_card") {
                    val bleFeedback = when {
                        blePermissionsState.allPermissionsGranted -> PermissionFeedbackState.GRANTED
                        blePermissionsState.shouldShowRationale -> PermissionFeedbackState.RATIONALE_NEEDED
                        hasRequestedBle -> PermissionFeedbackState.PERMANENTLY_DENIED
                        else -> PermissionFeedbackState.NOT_REQUESTED
                    }
                    AccompanistPermissionCard(
                        title = "Bluetooth LE Discovery (Optional)",
                        icon = Icons.Default.Bluetooth,
                        feedbackState = bleFeedback,
                        explanation = "Permits scanning nearby BLE advertisement frames, service UUIDs, and randomized MAC density.",
                        rationaleText = "Grant Nearby Devices access if you want live Bluetooth LE scanning on the Radar and BLE Discovery tabs.",
                        permanentlyDeniedText = "Nearby Devices access is blocked. Enable it in App Settings if you wish to audit nearby BLE beacons.",
                        impactText = "Affects: BLE Discovery Tab & BLE Radar Blips",
                        requestTestTag = "perm_enable_ble_scan",
                        onRequestPermission = { blePermissionsState.launchMultiplePermissionRequest() },
                        onOpenSettings = openAppSettings
                    )
                }
            }

            // 5. Optional WireGuard VPN System Consent
            item(key = "vpn_card") {
                SystemToggleCard(
                    title = "VPN Tunnel Authorization (Optional)",
                    isEnabled = vpnAuthorized,
                    enabledText = "Android VpnService consent is authorized for WireGuard.",
                    disabledText = "System VPN consent will be requested when connecting WireGuard, or pre-authorize now.",
                    actionLabel = "AUTHORIZE VPN",
                    testTag = "perm_enable_vpn_auth",
                    onAction = {
                        vpnConsentIntent?.let { vpnLauncher.launch(it) } ?: onPermissionsUpdated()
                    }
                )
            }
        }

        if (isWizardModal) {
            Button(
                onClick = onContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .testTag("wizard_continue_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (coreGrantedCount < 3 || !locationServicesEnabled) PhosphorSurfaceElevated else PhosphorPrimary,
                    contentColor = if (coreGrantedCount < 3 || !locationServicesEnabled) PhosphorCyan else PhosphorBgPrimary
                )
            ) {
                Text(
                    text = if (coreGrantedCount < 3 || !locationServicesEnabled) {
                        "CONTINUE IN LIMITED MODE"
                    } else {
                        "ALL CORE READY — OPEN DASHBOARD"
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        }
    }
}

@OptIn(ExperimentalPermissionsApi::class)
private fun classifySinglePermission(
    status: PermissionStatus,
    hasRequestedOnce: Boolean
): PermissionFeedbackState = when {
    status.isGranted -> PermissionFeedbackState.GRANTED
    status.shouldShowRationale -> PermissionFeedbackState.RATIONALE_NEEDED
    hasRequestedOnce -> PermissionFeedbackState.PERMANENTLY_DENIED
    else -> PermissionFeedbackState.NOT_REQUESTED
}

@Composable
private fun AccompanistPermissionCard(
    title: String,
    icon: ImageVector,
    feedbackState: PermissionFeedbackState,
    explanation: String,
    rationaleText: String,
    permanentlyDeniedText: String,
    impactText: String,
    requestTestTag: String,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val (accentColor, statusBadge) = when (feedbackState) {
        PermissionFeedbackState.GRANTED -> PhosphorSecondaryGreen to "GRANTED"
        PermissionFeedbackState.NOT_REQUESTED -> PhosphorCyan to "REQUIRED"
        PermissionFeedbackState.RATIONALE_NEEDED -> PhosphorAmber to "DENIED · RETRY"
        PermissionFeedbackState.PERMANENTLY_DENIED -> PhosphorRed to "BLOCKED · SETTINGS"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(PhosphorSurface)
            .border(0.9.dp, if (feedbackState == PermissionFeedbackState.GRANTED) PhosphorBorder else accentColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(icon, contentDescription = title, tint = accentColor, modifier = Modifier.size(18.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = PhosphorTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            StatusChip(label = statusBadge, color = accentColor)
        }

        Text(
            text = when (feedbackState) {
                PermissionFeedbackState.RATIONALE_NEEDED -> rationaleText
                PermissionFeedbackState.PERMANENTLY_DENIED -> permanentlyDeniedText
                else -> explanation
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (feedbackState == PermissionFeedbackState.PERMANENTLY_DENIED || feedbackState == PermissionFeedbackState.RATIONALE_NEEDED) {
                PhosphorTextPrimary
            } else {
                PhosphorTextSecondary
            }
        )

        Text(
            text = impactText,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            color = TextMuted
        )

        when (feedbackState) {
            PermissionFeedbackState.GRANTED -> Unit
            PermissionFeedbackState.NOT_REQUESTED,
            PermissionFeedbackState.RATIONALE_NEEDED -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onRequestPermission,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PhosphorPrimary,
                            contentColor = PhosphorBgPrimary
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag(requestTestTag)
                    ) {
                        Text(
                            text = if (feedbackState == PermissionFeedbackState.RATIONALE_NEEDED) "TRY AGAIN" else "GRANT ACCESS",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenSettings,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PhosphorCyan),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("APP SETTINGS", fontSize = 10.sp)
                    }
                }
            }
            PermissionFeedbackState.PERMANENTLY_DENIED -> {
                Button(
                    onClick = onOpenSettings,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PhosphorRed.copy(alpha = 0.22f),
                        contentColor = PhosphorRed
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("${requestTestTag}_settings")
                ) {
                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("OPEN ANDROID APP SETTINGS", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SystemToggleCard(
    title: String,
    isEnabled: Boolean,
    enabledText: String,
    disabledText: String,
    actionLabel: String,
    testTag: String,
    onAction: () -> Unit
) {
    val accent = if (isEnabled) PhosphorSecondaryGreen else PhosphorAmber
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(PhosphorSurface)
            .border(0.8.dp, if (isEnabled) PhosphorBorder else accent.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = PhosphorTextPrimary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            StatusChip(label = if (isEnabled) "ENABLED" else "ACTION NEEDED", color = accent)
        }
        Text(
            text = if (isEnabled) enabledText else disabledText,
            style = MaterialTheme.typography.bodySmall,
            color = PhosphorTextSecondary
        )
        if (!isEnabled) {
            Button(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PhosphorPrimary,
                    contentColor = PhosphorBgPrimary
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .testTag(testTag)
            ) {
                Text(actionLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}
