package com.uzylabs.sentinelshield.prosec.ui.screens

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uzylabs.sentinelshield.prosec.model.VpnConnectionStatus
import com.uzylabs.sentinelshield.prosec.model.VpnProtocol
import com.uzylabs.sentinelshield.prosec.model.VpnTunnelState
import com.uzylabs.sentinelshield.prosec.ui.components.TacticalCard
import com.uzylabs.sentinelshield.prosec.ui.components.TacticalEmptyState
import com.uzylabs.sentinelshield.prosec.ui.components.TacticalLoadingBanner
import com.uzylabs.sentinelshield.prosec.ui.components.TelemetryRow
import com.uzylabs.sentinelshield.prosec.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VpnCenterScreen(
    vpnState: VpnTunnelState,
    getConsentIntent: () -> Intent?,
    onSelectProtocol: (VpnProtocol) -> Unit,
    onSaveWireGuardConfig: (String) -> Result<*>,
    onProvisionFreeWireGuard: () -> Unit = {},
    onClearConfig: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onRefreshPermissionAndDns: () -> Unit,
    onRunIpLeakCheck: () -> Unit,
    onFetchFreeOpenVpnServers: () -> Unit = {},
    onSelectOpenVpnServer: (String) -> Unit = {},
    onExportSelectedOvpn: ((Result<android.net.Uri>) -> Unit) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showPasteEditor by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf("") }
    var importFeedback by remember { mutableStateOf<String?>(null) }
    val needsProfile = !vpnState.configSummary.isConfigured || vpnState.configSummary.isTemplate
    val connected = vpnState.connectionStatus == VpnConnectionStatus.CONNECTED
    var pendingAction by remember { mutableStateOf<VpnAction?>(null) }

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        onRefreshPermissionAndDns()
        if (result.resultCode == Activity.RESULT_OK && getConsentIntent() == null) {
            onConnect()
        }
    }

    pendingAction?.let { action ->
        VpnDisclosure(
            action = action,
            onDismiss = { pendingAction = null },
            onConfirm = {
                pendingAction = null
                if (action == VpnAction.REGISTER) {
                    onProvisionFreeWireGuard()
                } else {
                    val consent = getConsentIntent()
                    if (consent != null) consentLauncher.launch(consent) else onConnect()
                }
            }
        )
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val res = onSaveWireGuardConfig(text)
                importFeedback = if (res.isSuccess) "Encrypted WireGuard profile imported." else res.exceptionOrNull()?.message
            } catch (e: Exception) {
                importFeedback = "Failed to read .conf file: ${e.message}"
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "ENCRYPTED VPN CENTER",
                style = MaterialTheme.typography.titleLarge,
                color = PhosphorTextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "WIREGUARD TUNNEL · ENCRYPTED PROFILE VAULT · DNS & IP LEAK AUDIT",
                style = MaterialTheme.typography.labelSmall,
                color = PhosphorPrimary
            )

            // Protocol Selector (WireGuard primary + honest OpenVPN availability note)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VpnProtocol.entries.forEach { proto ->
                    FilterChip(
                        selected = vpnState.protocol == proto,
                        onClick = { onSelectProtocol(proto) },
                        label = {
                            Text(
                                text = if (proto == VpnProtocol.WIREGUARD) "WireGuard" else "OpenVPN 3",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PhosphorPrimary.copy(alpha = 0.22f),
                            selectedLabelColor = PhosphorPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("vpn_protocol_${proto.name.lowercase()}")
                    )
                }
            }

            if (vpnState.protocol == VpnProtocol.OPENVPN) {
                TacticalCard(title = "VPN Gate Free OpenVPN Directory", icon = Icons.Default.Public) {
                    Text(
                        text = vpnState.openVpnAvailabilityNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = PhosphorAmber
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onFetchFreeOpenVpnServers,
                            enabled = !vpnState.isLoadingOpenVpnDirectory,
                            colors = ButtonDefaults.buttonColors(containerColor = PhosphorPrimary, contentColor = PhosphorBgPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("vpn_fetch_vpngate_button")
                        ) {
                            if (vpnState.isLoadingOpenVpnDirectory) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = PhosphorBgPrimary
                                )
                            } else {
                                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("FETCH VPNGATE", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = {
                                onExportSelectedOvpn { res ->
                                    res.onSuccess { uri ->
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/x-openvpn-profile"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Open / Share .ovpn Profile"))
                                    }.onFailure { err ->
                                        importFeedback = err.message
                                    }
                                }
                            },
                            enabled = vpnState.freeOpenVpnServers.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("vpn_export_ovpn_button")
                        ) {
                            Text("EXPORT .OVPN", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    if (vpnState.isLoadingOpenVpnDirectory) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TacticalLoadingBanner(
                            message = "Fetching live VPN Gate OpenVPN relays...",
                            modifier = Modifier.testTag("vpn_openvpn_loading_state")
                        )
                    }

                    if (!vpnState.openVpnDirectoryError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(text = vpnState.openVpnDirectoryError, fontSize = 11.sp, color = PhosphorRed)
                    }

                    if (vpnState.freeOpenVpnServers.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "LIVE PUBLIC RELAYS (${vpnState.freeOpenVpnServers.size})",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = PhosphorCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        vpnState.freeOpenVpnServers.take(6).forEach { server ->
                            val isSelected = server.ip == vpnState.selectedOpenVpnServerIp
                            Surface(
                                onClick = { onSelectOpenVpnServer(server.ip) },
                                color = if (isSelected) PhosphorPrimary.copy(alpha = 0.14f) else PhosphorBgPrimary,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .padding(vertical = 3.dp)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) PhosphorPrimary else PhosphorBorder,
                                        shape = RoundedCornerShape(6.dp)
                                    )
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${server.countryShort} · ${server.ip}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) PhosphorPrimary else PhosphorTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp)
                                        )
                                        Text(
                                            text = "${server.pingMs ?: "--"}ms · ${"%.1f".format(server.speedMbps)} Mbps",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            color = PhosphorCyan,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    Text(
                                        text = "${server.countryLong} · ${server.protocol ?: "OVPN"} · ${server.remoteEndpoint ?: server.hostName}" +
                                            if (server.dnsOptions.isNotEmpty()) " · DNS ${server.dnsOptions.joinToString(",")}" else "",
                                        fontSize = 10.sp,
                                        color = PhosphorTextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    } else if (!vpnState.isLoadingOpenVpnDirectory && vpnState.openVpnDirectoryError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TacticalEmptyState(
                            title = "No OpenVPN Relays Loaded",
                            description = "Tap FETCH VPNGATE above to query live public OpenVPN relays and embedded .ovpn profiles.",
                            icon = Icons.Default.Public,
                            modifier = Modifier.testTag("vpn_openvpn_empty_state")
                        )
                    }
                }
            }

            // Primary Tunnel Status & Connect Button
            TacticalCard(
                title = "WireGuard Tunnel Control",
                icon = Icons.Default.VpnLock
            ) {
                val statusColor = when (vpnState.connectionStatus) {
                    VpnConnectionStatus.CONNECTED -> PhosphorSecondaryGreen
                    VpnConnectionStatus.CONNECTING -> PhosphorCyan
                    VpnConnectionStatus.AUTHORIZATION_REQUIRED -> PhosphorAmber
                    VpnConnectionStatus.ERROR -> PhosphorRed
                    VpnConnectionStatus.DISCONNECTED -> StatusUnavailable
                }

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
                            text = vpnState.connectionStatus.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = statusColor,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (vpnState.isSystemPermissionGranted) "VpnService Authorized" else "VpnService Authorization Required",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = if (vpnState.isSystemPermissionGranted) PhosphorSecondaryGreen else PhosphorAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = {
                            when {
                                connected -> onDisconnect()
                                needsProfile -> pendingAction = VpnAction.REGISTER
                                else -> pendingAction = VpnAction.CONNECT
                            }
                        },
                        enabled = connected || (vpnState.protocol == VpnProtocol.WIREGUARD &&
                            !vpnState.isProvisioningWireGuard && vpnState.connectionStatus != VpnConnectionStatus.CONNECTING),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (vpnState.connectionStatus == VpnConnectionStatus.CONNECTED) PhosphorRed else PhosphorPrimary,
                            contentColor = PhosphorBgPrimary
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("vpn_connect_toggle_button")
                    ) {
                        Text(
                            text = when {
                                connected -> "DISCONNECT"
                                needsProfile -> "SET UP WARP"
                                else -> "CONNECT"
                            },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (!vpnState.errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = vpnState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = PhosphorRed
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                TelemetryRow("Rx / Tx Bytes", "${formatBytes(vpnState.rxBytes)} / ${formatBytes(vpnState.txBytes)}", accentColor = PhosphorCyan)
                TelemetryRow(
                    "Cryptographic Handshake",
                    when (vpnState.handshakeStatus) {
                        com.uzylabs.sentinelshield.prosec.model.CryptographicHandshakeStatus.ESTABLISHED -> "VERIFIED (Active NoiseIK)"
                        com.uzylabs.sentinelshield.prosec.model.CryptographicHandshakeStatus.INITIATING -> "INITIATING..."
                        com.uzylabs.sentinelshield.prosec.model.CryptographicHandshakeStatus.STALE -> "STALE (>180s)"
                        com.uzylabs.sentinelshield.prosec.model.CryptographicHandshakeStatus.UNRESPONSIVE -> "UNRESPONSIVE"
                        com.uzylabs.sentinelshield.prosec.model.CryptographicHandshakeStatus.NOT_ATTEMPTED -> if (vpnState.connectionStatus == VpnConnectionStatus.CONNECTED) "WAITING FOR FRAMES" else "IDLE"
                    },
                    accentColor = when (vpnState.handshakeStatus) {
                        com.uzylabs.sentinelshield.prosec.model.CryptographicHandshakeStatus.ESTABLISHED -> PhosphorSecondaryGreen
                        com.uzylabs.sentinelshield.prosec.model.CryptographicHandshakeStatus.INITIATING -> PhosphorCyan
                        com.uzylabs.sentinelshield.prosec.model.CryptographicHandshakeStatus.STALE -> PhosphorAmber
                        com.uzylabs.sentinelshield.prosec.model.CryptographicHandshakeStatus.UNRESPONSIVE -> PhosphorRed
                        com.uzylabs.sentinelshield.prosec.model.CryptographicHandshakeStatus.NOT_ATTEMPTED -> TextMuted
                    }
                )
                TelemetryRow(
                    "Latest Handshake",
                    vpnState.lastHandshakeEpochMs?.let {
                        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(it))
                        val elapsed = vpnState.handshakeEvidence.elapsedSinceHandshakeSec
                        if (elapsed != null) "$timeStr (${elapsed}s ago)" else timeStr
                    } ?: "NO HANDSHAKE YET"
                )
                TelemetryRow(
                    "Active System DNS",
                    vpnState.activeDnsServers.ifEmpty { listOf("NONE DETECTED") }.joinToString(", ")
                )
            }

            // Sanitized WireGuard Config Import & Vault Card (never prints private key)
            TacticalCard(
                title = "Encrypted WireGuard Profile Vault",
                icon = Icons.Default.Key
            ) {
                val cfg = vpnState.configSummary
                if (!needsProfile) {
                    TelemetryRow("Endpoint", cfg.endpoint ?: "N/A", accentColor = PhosphorPrimary)
                    TelemetryRow("Interface Address", cfg.interfaceAddresses.joinToString(", ").ifBlank { "N/A" })
                    TelemetryRow("Allowed IPs", cfg.allowedIps.joinToString(", ").ifBlank { "N/A" })
                    TelemetryRow("Profile DNS", cfg.dnsServers.joinToString(", ").ifBlank { "System Default" })
                    TelemetryRow("Pre-Shared Key", if (cfg.hasPreSharedKey) "PRESENT (REDACTED)" else "NONE")
                    TelemetryRow("Private Key", "ENCRYPTED AT REST (REDACTED)", accentColor = PhosphorSecondaryGreen)
                } else {
                    Text(
                        text = "Import your own WireGuard profile or set up Cloudflare WARP. Connecting requires a separate confirmation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PhosphorTextSecondary
                    )
                }

                if (importFeedback != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = importFeedback!!, fontSize = 11.sp, color = PhosphorCyan)
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { pendingAction = VpnAction.REGISTER },
                    enabled = needsProfile && !vpnState.isProvisioningWireGuard,
                    colors = ButtonDefaults.buttonColors(containerColor = PhosphorPrimary, contentColor = PhosphorBgPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("vpn_provision_warp_button")
                ) {
                    if (vpnState.isProvisioningWireGuard) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = PhosphorBgPrimary
                        )
                    } else {
                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (vpnState.isProvisioningWireGuard) "SETTING UP CLOUDFLARE WARP..." else "SET UP CLOUDFLARE WARP",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                        colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("vpn_import_conf_button")
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("IMPORT .CONF", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { showPasteEditor = !showPasteEditor },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("vpn_paste_conf_button")
                    ) {
                        Text(if (showPasteEditor) "HIDE EDITOR" else "PASTE .CONF", fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (cfg.isConfigured) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            onClearConfig()
                            importFeedback = "Encrypted profile removed."
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PhosphorAmber),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("vpn_delete_profile_button")
                    ) {
                        Text("DELETE STORED PROFILE", fontSize = 10.sp)
                    }
                }

                if (showPasteEditor) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pasteText,
                        onValueChange = { pasteText = it },
                        label = { Text("WireGuard .conf ([Interface] & [Peer])") },
                        minLines = 5,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = {
                            val res = onSaveWireGuardConfig(pasteText)
                            if (res.isSuccess) {
                                pasteText = ""
                                showPasteEditor = false
                                importFeedback = "Encrypted WireGuard profile saved."
                            } else {
                                importFeedback = res.exceptionOrNull()?.message
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PhosphorPrimary, contentColor = PhosphorBgPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("vpn_save_pasted_conf_button")
                    ) {
                        Text("VALIDATE & ENCRYPT PROFILE", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // DNS & IP Leak Diagnostics + Android Always-On Kill Switch Shortcut
            TacticalCard(title = "Kill-Switch & IP Leak Diagnostics", icon = Icons.Default.Shield) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onRunIpLeakCheck,
                        colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorCyan),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("vpn_ip_check_button")
                    ) {
                        Text("CHECK PUBLIC IP", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS)) },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("vpn_system_settings_button")
                    ) {
                        Text("KILL-SWITCH OS", fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (!vpnState.ipLeakCheckResult.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(5.dp))
                            .background(PhosphorBgPrimary)
                            .border(0.6.dp, PhosphorBorder, RoundedCornerShape(5.dp))
                            .padding(8.dp)
                    ) {
                        Text(
                            text = vpnState.ipLeakCheckResult,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = PhosphorPrimary
                        )
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_048_576L -> "%.2f MB".format(bytes / 1_048_576.0)
    bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
