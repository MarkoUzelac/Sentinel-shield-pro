package com.uzylabs.sentinelshield.prosec.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uzylabs.sentinelshield.prosec.data.cloud.CloudAuthState
import com.uzylabs.sentinelshield.prosec.data.cloud.CloudSyncStatus
import com.uzylabs.sentinelshield.prosec.data.cloud.CloudSyncSummary
import com.uzylabs.sentinelshield.prosec.model.DnsBlockerConfig
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.IocCategory
import com.uzylabs.sentinelshield.prosec.model.OpenCellIdConfig
import com.uzylabs.sentinelshield.prosec.model.PermissionDashboardState
import com.uzylabs.sentinelshield.prosec.model.SentinelSystemState
import com.uzylabs.sentinelshield.prosec.model.VpnTunnelState
import com.uzylabs.sentinelshield.prosec.ui.components.BridgeIntegrityCard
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
    onToggleOpenCellIdConsent: (Boolean) -> Unit = {},
    onSaveOpenCellIdKey: (String) -> Unit = {},
    onSaveDualOpenCellIdKeys: ((String, String) -> Unit)? = null,
    onSetPreferredKeyTier: ((String) -> Unit)? = null,
    onClearOpenCellIdOverrides: (() -> Unit)? = null,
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
    cloudAuthState: CloudAuthState = CloudAuthState(),
    cloudSyncSummary: CloudSyncSummary = CloudSyncSummary(),
    onGoogleSignIn: () -> Unit = {},
    onGoogleSignOut: () -> Unit = {},
    onCloudSyncNow: () -> Unit = {},
    onDismissCloudError: () -> Unit = {},
    themePrefs: ThemePreferences = ThemePreferences(),
    onSelectSkin: (SentinelSkin) -> Unit = {},
    onToggleReducedMotion: (Boolean) -> Unit = {},
    bridgeMetrics: com.uzylabs.sentinelshield.prosec.telemetry.TelephonyBridgeMetrics = com.uzylabs.sentinelshield.prosec.telemetry.TelephonyBridgeMetrics(),
    latestEnvelope: com.uzylabs.sentinelshield.prosec.telemetry.TelephonyObservationEnvelope? = null,
    isBridgeScanning: Boolean = false,
    onTriggerActiveScan: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val powerManager = remember(context) { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    val isBatteryUnrestricted = remember(context, state.serviceState.isForegroundRunning) {
        powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
    }
    var showTokenOverrideDialog by rememberSaveable { mutableStateOf(false) }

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

            PrivacyPolicyButton()

            // Secure Telephony Bridge Integrity Card
            BridgeIntegrityCard(
                metrics = bridgeMetrics,
                latestEnvelope = latestEnvelope,
                onTriggerActiveScan = onTriggerActiveScan,
                isScanning = isBridgeScanning
            )

            // Appearance, Skins & Reduced Motion Card
            TacticalCard(
                title = "Appearance & Motion",
                subtitle = "Live skin palette & accessibility controls",
                icon = Icons.Default.Palette,
                status = EvidenceStatus.ACTIVE,
                modifier = Modifier.testTag("settings_appearance_card")
            ) {
                Text(
                    text = "Select an active command console skin. Palette tokens and Material 3 colors update live and persist on device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PhosphorTextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SentinelSkin.entries.chunked(2).forEach { rowSkins ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowSkins.forEach { skin ->
                                val palette = skin.toPalette()
                                val isSelected = themePrefs.skin == skin
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 72.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isSelected) PhosphorSurfaceElevated else PhosphorBgSecondary)
                                        .border(
                                            width = if (isSelected) 1.6.dp else 0.8.dp,
                                            color = if (isSelected) palette.primary else PhosphorBorder,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable(onClickLabel = "Switch skin to ${skin.displayName}") {
                                            onSelectSkin(skin)
                                        }
                                        .padding(10.dp)
                                        .testTag("settings_skin_chip_${skin.id}"),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            palette.previewSwatches.forEach { swatch ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(12.dp)
                                                        .clip(CircleShape)
                                                        .background(swatch)
                                                        .border(0.6.dp, PhosphorBorder, CircleShape)
                                                )
                                            }
                                        }
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "${skin.displayName} active",
                                                tint = palette.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = skin.displayName,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) palette.primary else PhosphorTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = skin.subtitle,
                                        fontSize = 9.sp,
                                        color = PhosphorTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = PhosphorBorderSubtle)
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Reduced Motion Mode",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = PhosphorTextPrimary
                        )
                        Text(
                            text = "Pauses continuous radar sweeps, pulsing halos, and chart draw animations while keeping live telemetry alerts visible.",
                            style = MaterialTheme.typography.labelSmall,
                            color = PhosphorTextSecondary
                        )
                    }
                    Switch(
                        checked = themePrefs.reducedMotion,
                        onCheckedChange = onToggleReducedMotion,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("settings_reduced_motion_switch")
                    )
                }
            }

            // Optional Cloud Account & Firestore Sync Card
            TacticalCard(
                title = "Cloud Account & Firestore Sync",
                icon = Icons.Default.CloudSync,
                status = when {
                    cloudAuthState.isSignedIn && cloudSyncSummary.status == CloudSyncStatus.SYNCED -> EvidenceStatus.ACTIVE
                    cloudAuthState.isSignedIn -> EvidenceStatus.ACTIVE_UNVERIFIED
                    else -> EvidenceStatus.UNAVAILABLE
                },
                modifier = Modifier.testTag("cloud_sync_card")
            ) {
                if (!cloudAuthState.isSignedIn) {
                    TelemetryRow(
                        "Cloud Status",
                        if (cloudAuthState.firebaseConfigured) "OFFLINE / LOCAL ONLY" else "FIREBASE NOT CONFIGURED",
                        accentColor = PhosphorAmber
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "RF, cellular, GNSS, BLE, and WireGuard tools stay functional offline. Sign in with Google to sync evidence logs, detected cell anomalies, security events, and non-secret DNS/alert settings across devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PhosphorTextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onGoogleSignIn,
                        enabled = !cloudAuthState.isBusy && cloudAuthState.firebaseConfigured,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PhosphorPrimary,
                            contentColor = PhosphorBgPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("google_sign_in_button")
                    ) {
                        if (cloudAuthState.isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = PhosphorBgPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("CONNECTING GOOGLE...", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("SIGN IN WITH GOOGLE", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    TelemetryRow(
                        "Operator Account",
                        cloudAuthState.displayName ?: "Sentinel Operator",
                        accentColor = PhosphorPrimary
                    )
                    if (!cloudAuthState.email.isNullOrBlank()) {
                        TelemetryRow("Account Email", cloudAuthState.email, accentColor = PhosphorCyan)
                    }
                    TelemetryRow(
                        "Sync State",
                        cloudSyncSummary.lastSyncLabel,
                        accentColor = when (cloudSyncSummary.status) {
                            CloudSyncStatus.SYNCED -> PhosphorSecondaryGreen
                            CloudSyncStatus.SYNCING -> PhosphorCyan
                            CloudSyncStatus.ERROR -> PhosphorRed
                            else -> PhosphorAmber
                        }
                    )
                    TelemetryRow("Synced Evidence Logs", "${cloudSyncSummary.syncedEvidenceCount} records")
                    TelemetryRow("Synced Findings", "${cloudSyncSummary.syncedFindingsCount} items")
                    TelemetryRow(
                        "DNS & Alert Prefs",
                        if (cloudSyncSummary.preferencesSynced) "SYNCED" else "PENDING",
                        accentColor = if (cloudSyncSummary.preferencesSynced) PhosphorSecondaryGreen else PhosphorAmber
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onCloudSyncNow,
                            enabled = !cloudAuthState.isBusy && cloudSyncSummary.status != CloudSyncStatus.SYNCING,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PhosphorPrimary,
                                contentColor = PhosphorBgPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("cloud_sync_now_button")
                        ) {
                            if (cloudSyncSummary.status == CloudSyncStatus.SYNCING) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = PhosphorBgPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("SYNC NOW", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onGoogleSignOut,
                            enabled = !cloudAuthState.isBusy,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PhosphorAmber),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("google_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("SIGN OUT", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                val activeCloudError = cloudAuthState.errorMessage ?: cloudSyncSummary.errorMessage
                AnimatedVisibility(visible = !activeCloudError.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .testTag("cloud_auth_error_banner")
                    ) {
                        Text(
                            text = activeCloudError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = PhosphorRed
                        )
                        if (cloudAuthState.errorMessage != null) {
                            TextButton(
                                onClick = onDismissCloudError,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("DISMISS", fontSize = 10.sp, color = PhosphorCyan)
                            }
                        }
                    }
                }
            }

            // OpenCellID Real Database Status, Consent Opt-In & Cache Management (API key stays server-side / Build Secrets)
            TacticalCard(
                title = "OpenCellID Tower Registry API",
                icon = Icons.Default.CellTower,
                status = when {
                    openCellIdConfig.externalLookupConsentEnabled && openCellIdConfig.apiKeyConfigured -> EvidenceStatus.ACTIVE
                    openCellIdConfig.externalLookupConsentEnabled -> EvidenceStatus.ACTIVE_UNVERIFIED
                    else -> EvidenceStatus.UNAVAILABLE
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "External Base Station Lookup (Opt-In)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = PhosphorTextPrimary
                        )
                        Text(
                            text = "Disabled by default. Sends only MCC/MNC/TAC/Cell ID & radio tech—never device GPS or SIM/subscriber IDs. Cached towers stay usable if revoked.",
                            style = MaterialTheme.typography.labelSmall,
                            color = PhosphorTextSecondary
                        )
                    }
                    Switch(
                        checked = openCellIdConfig.externalLookupConsentEnabled,
                        onCheckedChange = onToggleOpenCellIdConsent,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_opencellid_consent_switch")
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                TelemetryRow(
                    "External Lookup Consent",
                    if (openCellIdConfig.externalLookupConsentEnabled) "ENABLED (REVOCABLE)" else "DISABLED (LOCAL CACHE ONLY)",
                    accentColor = if (openCellIdConfig.externalLookupConsentEnabled) PhosphorSecondaryGreen else PhosphorAmber
                )
                TelemetryRow(
                    "Primary Token (Secrets)",
                    when {
                        openCellIdConfig.primaryCooldownRemainingSec > 0 -> "RATE LIMITED (${openCellIdConfig.primaryCooldownRemainingSec}s COOLDOWN)"
                        openCellIdConfig.primaryKeyConfigured -> "CONFIGURED (READY)"
                        else -> "NOT CONFIGURED IN SECRETS"
                    },
                    accentColor = when {
                        openCellIdConfig.primaryCooldownRemainingSec > 0 -> PhosphorAmber
                        openCellIdConfig.primaryKeyConfigured -> PhosphorSecondaryGreen
                        else -> PhosphorRed
                    }
                )
                TelemetryRow(
                    "Secondary Token (Secrets)",
                    when {
                        openCellIdConfig.secondaryCooldownRemainingSec > 0 -> "RATE LIMITED (${openCellIdConfig.secondaryCooldownRemainingSec}s COOLDOWN)"
                        openCellIdConfig.secondaryKeyConfigured -> "CONFIGURED (STANDBY)"
                        else -> "NOT CONFIGURED IN SECRETS"
                    },
                    accentColor = when {
                        openCellIdConfig.secondaryCooldownRemainingSec > 0 -> PhosphorAmber
                        openCellIdConfig.secondaryKeyConfigured -> PhosphorCyan
                        else -> TextMuted
                    }
                )
                TelemetryRow(
                    "Active Token Tier",
                    openCellIdConfig.activeTokenTier,
                    accentColor = when (openCellIdConfig.activeTokenTier) {
                        "PRIMARY" -> PhosphorSecondaryGreen
                        "SECONDARY" -> PhosphorCyan
                        "COOLDOWN_EXHAUSTED" -> PhosphorRed
                        else -> PhosphorAmber
                    }
                )
                if (openCellIdConfig.failoverCount > 0) {
                    TelemetryRow(
                        "Failover Events",
                        "${openCellIdConfig.failoverCount} automated failovers",
                        accentColor = PhosphorAmber
                    )
                }
                TelemetryRow("Cached Cell Towers", "${openCellIdConfig.cachedTowerCount} towers cached")
                TelemetryRow("Last Lookup Status", openCellIdConfig.lastSyncStatus)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showTokenOverrideDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("settings_token_overrides_button")
                    ) {
                        Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("KEY OVERRIDES", fontSize = 10.sp)
                    }
                    OutlinedButton(
                        onClick = onClearTowerCache,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("settings_clear_tower_cache_button")
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("CLEAR CACHE", fontSize = 10.sp)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = openCellIdConfig.attribution, fontSize = 9.sp, color = TextMuted)
            }

            if (showTokenOverrideDialog) {
                var primaryInput by rememberSaveable { mutableStateOf("") }
                var secondaryInput by rememberSaveable { mutableStateOf("") }
                var selectedTier by rememberSaveable { mutableStateOf(openCellIdConfig.preferredKeyTier.ifBlank { "AUTO" }) }

                AlertDialog(
                    onDismissRequest = { showTokenOverrideDialog = false },
                    title = {
                        Text(
                            "OpenCellID Access Tokens & Routing",
                            style = MaterialTheme.typography.titleMedium,
                            color = PhosphorPrimary
                        )
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Configure manual access tokens and preferred routing mode with automatic rate-limit failover.",
                                style = MaterialTheme.typography.bodySmall,
                                color = PhosphorTextSecondary
                            )
                            OutlinedTextField(
                                value = primaryInput,
                                onValueChange = { primaryInput = it },
                                label = { Text("Primary Token Override", fontSize = 12.sp) },
                                placeholder = { Text("Leave blank to keep BuildConfig primary", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("opencellid_primary_override_input")
                            )
                            OutlinedTextField(
                                value = secondaryInput,
                                onValueChange = { secondaryInput = it },
                                label = { Text("Secondary Token Override", fontSize = 12.sp) },
                                placeholder = { Text("Leave blank to keep BuildConfig secondary", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("opencellid_secondary_override_input")
                            )
                            Text("Preferred Routing Mode", style = MaterialTheme.typography.labelMedium, color = PhosphorPrimary)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf("AUTO", "PRIMARY", "SECONDARY").forEach { tier ->
                                    FilterChip(
                                        selected = selectedTier == tier,
                                        onClick = { selectedTier = tier },
                                        label = { Text(tier, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("opencellid_tier_$tier")
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                onSaveDualOpenCellIdKeys?.invoke(primaryInput, secondaryInput)
                                    ?: onSaveOpenCellIdKey(primaryInput)
                                onSetPreferredKeyTier?.invoke(selectedTier)
                                showTokenOverrideDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PhosphorPrimary,
                                contentColor = PhosphorBgPrimary
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("save_token_overrides_btn")
                        ) {
                            Text("SAVE", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    },
                    dismissButton = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    onClearOpenCellIdOverrides?.invoke()
                                    showTokenOverrideDialog = false
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("clear_token_overrides_btn")
                            ) {
                                Text("RESET TO SECRETS", color = PhosphorAmber, fontSize = 10.sp)
                            }
                            TextButton(
                                onClick = { showTokenOverrideDialog = false },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("CANCEL", color = PhosphorTextSecondary, fontSize = 10.sp)
                            }
                        }
                    },
                    containerColor = PhosphorSurface,
                    textContentColor = PhosphorTextPrimary
                )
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
