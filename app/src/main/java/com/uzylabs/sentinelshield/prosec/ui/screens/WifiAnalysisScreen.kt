package com.uzylabs.sentinelshield.prosec.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uzylabs.sentinelshield.prosec.model.WifiEvidence
import com.uzylabs.sentinelshield.prosec.ui.components.EvidenceProvenanceFooter
import com.uzylabs.sentinelshield.prosec.ui.components.TacticalCard
import com.uzylabs.sentinelshield.prosec.ui.components.TacticalEmptyState
import com.uzylabs.sentinelshield.prosec.ui.components.TacticalLoadingBanner
import com.uzylabs.sentinelshield.prosec.ui.components.TelemetryRow
import com.uzylabs.sentinelshield.prosec.ui.theme.*

@Composable
fun WifiAnalysisScreen(
    wifi: WifiEvidence,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    isRefreshing: Boolean = false
) {
    val sortedNearby = remember(wifi.nearbyScans) {
        wifi.nearbyScans.sortedByDescending { it.rssi }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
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
                            text = "WI-FI SPECTRUM AUDIT",
                            style = MaterialTheme.typography.titleLarge,
                            color = PhosphorTextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${sortedNearby.size} ACCESS POINTS OBSERVED",
                            style = MaterialTheme.typography.labelSmall,
                            color = PhosphorCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("wifi_refresh_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Wi-Fi Scan", tint = PhosphorPrimary)
                    }
                }
            }

            if (isRefreshing && sortedNearby.isEmpty()) {
                item {
                    TacticalLoadingBanner(
                        message = "Scanning 2.4 / 5 / 6 GHz Wi-Fi channels...",
                        modifier = Modifier.testTag("wifi_loading_state")
                    )
                }
            }

            item {
                TacticalCard(
                    title = "Connected Wi-Fi Interface",
                    icon = Icons.Default.Wifi,
                    status = wifi.status
                ) {
                    val secColor = when (wifi.security) {
                        "OPEN", "WEP" -> PhosphorRed
                        "WPA3", "WPA3-SAE", "WPA3-ENTERPRISE" -> PhosphorPrimary
                        else -> PhosphorSecondaryGreen
                    }
                    TelemetryRow("SSID", wifi.connectedSsid ?: "NOT CONNECTED", accentColor = PhosphorPrimary)
                    TelemetryRow("BSSID", wifi.bssid ?: "N/A")
                    TelemetryRow("Security Protocol", wifi.security ?: "N/A", accentColor = secColor)
                    TelemetryRow("RSSI / Link Speed", "${wifi.rssi?.let { "$it dBm" } ?: "--"} · ${wifi.linkSpeedMbps?.let { "$it Mbps" } ?: "--"}")
                    TelemetryRow("Frequency / Channel", "${wifi.frequencyMhz?.let { "$it MHz" } ?: "--"} · Ch ${wifi.channel ?: "--"}")
                    wifi.wifiStandard?.let { std ->
                        TelemetryRow("PHY Standard", std)
                    }
                    if (wifi.auditFlags.isNotEmpty()) {
                        TelemetryRow(
                            "Security Audit Flags",
                            wifi.auditFlags.joinToString(", "),
                            accentColor = PhosphorAmber
                        )
                    }
                    TelemetryRow("Local IPv4", wifi.ipAddress ?: "N/A")
                    EvidenceProvenanceFooter(
                        source = wifi.source,
                        capturedAt = wifi.capturedAt,
                        provenance = wifi.provenance,
                        freshnessMs = wifi.freshnessMs
                    )
                }
            }

            if (sortedNearby.isEmpty()) {
                item {
                    TacticalEmptyState(
                        title = "No Nearby Access Points Observed",
                        description = "Ensure Location permission and system Location Services are enabled for Android Wi-Fi BSSID scan results (${wifi.provenance}).",
                        icon = Icons.Default.WifiFind,
                        accentColor = PhosphorCyan,
                        actionLabel = if (!isRefreshing) "SCAN WI-FI" else null,
                        actionTestTag = "wifi_empty_scan_button",
                        onAction = onRefresh,
                        modifier = Modifier.testTag("wifi_empty_state")
                    )
                }
            } else {
                items(sortedNearby, key = { "${it.bssid}_${it.ssid}" }) { ap ->
                    val band = when {
                        ap.frequencyMhz >= 5925 -> "6 GHz"
                        ap.frequencyMhz >= 5000 -> "5 GHz"
                        else -> "2.4 GHz"
                    }
                    val isOpen = !ap.capabilities.contains("WPA", ignoreCase = true) &&
                        !ap.capabilities.contains("RSN", ignoreCase = true) &&
                        !ap.capabilities.contains("SAE", ignoreCase = true) &&
                        !ap.capabilities.contains("WEP", ignoreCase = true)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(PhosphorSurface)
                            .border(0.6.dp, if (isOpen) PhosphorAmber else PhosphorBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = ap.ssid,
                                style = MaterialTheme.typography.titleSmall,
                                color = PhosphorTextPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${ap.bssid} · $band (${ap.frequencyMhz} MHz)",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = PhosphorTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isOpen) "OPEN / UNENCRYPTED (${ap.capabilities})" else ap.capabilities,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                color = if (isOpen) PhosphorRed else TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${ap.rssi} dBm",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = if (ap.rssi >= -65) PhosphorPrimary else PhosphorCyan
                        )
                    }
                }
            }
        }
    }
}
