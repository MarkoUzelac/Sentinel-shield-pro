package com.aistudio.sentinelshield.prosec.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.sentinelshield.prosec.model.EvidenceStatus
import com.aistudio.sentinelshield.prosec.model.SentinelSystemState
import com.aistudio.sentinelshield.prosec.ui.components.*
import com.aistudio.sentinelshield.prosec.ui.theme.*

@Composable
fun NetworkAuditScreen(
    state: SentinelSystemState,
    onRunProbe: () -> Unit,
    onRunSpeedTest: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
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
                        text = "NETWORK AUDIT & SPEED",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "HARDWARE TRANSPORT CAPABILITIES & VERIFIED DATA PROBES",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeonCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("network_audit_refresh_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Network Capabilities", tint = NeonGreen)
                }
            }

            if (state.isRefreshing) {
                TacticalLoadingBanner(
                    message = "Refreshing Android ConnectivityManager & route telemetry...",
                    modifier = Modifier.testTag("network_audit_loading_state")
                )
            }

            // Active Transport & Capabilities Card
            TacticalCard(
                title = "Hardware Transports & Routes",
                icon = Icons.Default.Router,
                status = state.network.status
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
                            text = if (state.network.isConnected) "INTERNET CONNECTIVITY VERIFIED" else "DISCONNECTED",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (state.network.isConnected) NeonGreen else StatusCritical,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Active Transports: ${state.network.activeTransports.joinToString().ifEmpty { "None" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    StatusBadge(status = if (state.network.isConnected) EvidenceStatus.ACTIVE else EvidenceStatus.UNAVAILABLE)
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = TacticalDarkCardBorder)
                Spacer(modifier = Modifier.height(8.dp))

                TelemetryRow("Network Metered", if (state.network.isMetered) "YES (CELLULAR / TETHERED)" else "NO (UNMETERED)")
                state.network.downstreamKbps?.let {
                    TelemetryRow("Downlink Hardware Bandwidth", "${it / 1000} Mbps ($it kbps)")
                }
                state.network.upstreamKbps?.let {
                    TelemetryRow("Uplink Hardware Bandwidth", "${it / 1000} Mbps ($it kbps)")
                }
                TelemetryRow("Active Interfaces", state.network.interfaceNames.joinToString().ifEmpty { "UNAVAILABLE" })
                TelemetryRow("Configured DNS Servers", state.network.dnsServers.joinToString().ifEmpty { "UNAVAILABLE" })

                EvidenceProvenanceFooter(
                    source = state.network.source,
                    capturedAt = state.network.capturedAt,
                    provenance = state.network.provenance,
                    freshnessMs = state.network.freshnessMs
                )
            }

            // HTTPS Probe Card
            TacticalCard(
                title = "Live HTTPS Latency Probe",
                icon = Icons.Default.Sensors
            ) {
                Text(
                    text = "Executes an authentic HTTP GET request with nanosecond timer to measure round-trip gateway latency.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )

                Spacer(modifier = Modifier.height(10.dp))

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
                            text = state.network.probeLatencyMs?.let { "$it ms" } ?: "NOT EXECUTED",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextTerminalCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Status: ${state.network.probeStatus}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = onRunProbe,
                        colors = ButtonDefaults.buttonColors(containerColor = TacticalDarkSurfaceVariant, contentColor = NeonCyan),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("run_probe_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("PROBE", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                state.network.probeTarget?.let {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Endpoint: $it",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }

            // Real Speed Test Engine Card
            val speed = state.speedTest
            TacticalCard(
                title = "Real Data Transfer Speed Test",
                icon = Icons.Default.Speed
            ) {
                Text(
                    text = "Measures actual payload bytes transferred across network sockets. No synthetic estimations.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Download Throughput
                    Column(modifier = Modifier.weight(1f)) {
                        Text("DOWNLOAD", style = MaterialTheme.typography.labelSmall, color = NeonGreen)
                        Text(
                            text = speed.downloadMbps?.let { "%.2f Mbps".format(it) } ?: if (speed.state == "RUNNING") "MEASURING…" else "--",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Upload Throughput
                    Column(modifier = Modifier.weight(1f)) {
                        Text("UPLOAD", style = MaterialTheme.typography.labelSmall, color = NeonCyan)
                        Text(
                            text = speed.uploadMbps?.let { "%.2f Mbps".format(it) } ?: if (speed.state == "RUNNING") "MEASURING…" else "--",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Latency
                    Column(modifier = Modifier.weight(0.8f)) {
                        Text("LATENCY", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(
                            text = speed.latencyMs?.let { "$it ms" } ?: "--",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onRunSpeedTest,
                    enabled = speed.state != "RUNNING",
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("run_speed_test_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonCyan,
                        contentColor = TacticalDarkBackground
                    )
                ) {
                    if (speed.state == "RUNNING") {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = TacticalDarkBackground, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("TRANSFERRING REAL DATA…", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("RUN REAL SPEED TEST", fontWeight = FontWeight.Bold)
                    }
                }

                if (speed.server != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TelemetryRow("Benchmark Server", speed.server)
                    speed.timestamp?.let { TelemetryRow("Measured At", it) }
                }

                if (speed.error != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Transfer Error: ${speed.error}",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusCritical
                    )
                }
            }
        }
    }
}
