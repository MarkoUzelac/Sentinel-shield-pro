package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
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
import com.example.ai.GeminiAnalysisState
import com.example.model.*
import com.example.ui.components.TacticalCard
import com.example.ui.components.TacticalEmptyState
import com.example.ui.components.TacticalLoadingBanner
import com.example.ui.components.TelemetryRow
import com.example.ui.theme.*

@Composable
fun ThreatCenterScreen(
    securityEvents: List<SecurityEvent>,
    deviceSecurity: DeviceSecuritySnapshot,
    lastLinkInspection: LinkInspectionResult?,
    onInspectUrl: (String) -> Unit,
    onRefresh: () -> Unit,
    isRefreshing: Boolean = false,
    geminiAnalysisState: GeminiAnalysisState = GeminiAnalysisState.Idle,
    onAnalyzeWithGemini: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var urlInput by remember { mutableStateOf("") }
    var showGeminiConsent by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (showGeminiConsent) {
            AlertDialog(
                onDismissRequest = { showGeminiConsent = false },
                title = { Text("Send a redacted security summary to cloud AI?") },
                text = {
                    Text(
                        "Firebase AI Logic processes this request outside your device. The prompt contains Android version and security-patch posture, radio technology and signal level, plus event categories, severity and classification. Raw cell IDs, MCC/MNC, SIM identifiers, SSID/BSSID, precise coordinates and raw technical evidence are excluded. The AI provider receives standard request metadata such as IP address and request time. Continue only if you agree to this external processing."
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showGeminiConsent = false
                        onAnalyzeWithGemini()
                    }) { Text("SEND REDACTED SUMMARY") }
                },
                dismissButton = {
                    TextButton(onClick = { showGeminiConsent = false }) { Text("CANCEL") }
                }
            )
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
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
                            text = "THREAT & MOBILE PROTECTION",
                            style = MaterialTheme.typography.titleLarge,
                            color = PhosphorTextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "ROGUE-CELL INDICATORS · PATCH AUDIT · LINK INSPECTOR",
                            style = MaterialTheme.typography.labelSmall,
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
                            .testTag("threat_center_refresh_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Security Audit", tint = PhosphorPrimary)
                    }
                }
            }

            if (isRefreshing) {
                item {
                    TacticalLoadingBanner(
                        message = "Evaluating radio anomalies & device security posture...",
                        modifier = Modifier.testTag("threat_center_loading_state")
                    )
                }
            }

            // On-Demand Gemini Security Intelligence Brief (Firebase AI Logic)
            item {
                TacticalCard(
                    title = "AI Security Intelligence Brief",
                    icon = Icons.Default.Security
                ) {
                    Text(
                        text = "Generate an evidence-grounded assessment using a redacted summary sent to Firebase AI Logic. This feature uses an external cloud service.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PhosphorTextSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { showGeminiConsent = true },
                        enabled = geminiAnalysisState !is GeminiAnalysisState.Loading &&
                            geminiAnalysisState !is GeminiAnalysisState.Streaming,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PhosphorPrimary,
                            contentColor = PhosphorBgPrimary
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("gemini_analyze_button")
                    ) {
                        Text("ANALYZE OBSERVED EVIDENCE", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    when (geminiAnalysisState) {
                        is GeminiAnalysisState.Idle -> Unit
                        is GeminiAnalysisState.Loading -> {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = PhosphorPrimary, strokeWidth = 2.dp)
                                Text("Requesting Firebase AI Logic brief...", style = MaterialTheme.typography.bodySmall, color = PhosphorCyan)
                            }
                        }
                        is GeminiAnalysisState.Streaming -> {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = geminiAnalysisState.brief,
                                style = MaterialTheme.typography.bodySmall,
                                color = PhosphorTextPrimary
                            )
                        }
                        is GeminiAnalysisState.Success -> {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = geminiAnalysisState.brief,
                                style = MaterialTheme.typography.bodySmall,
                                color = PhosphorTextPrimary,
                                modifier = Modifier.testTag("gemini_brief_success")
                            )
                        }
                        is GeminiAnalysisState.Error -> {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Analysis unavailable: ${geminiAnalysisState.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = PhosphorRed,
                                modifier = Modifier.testTag("gemini_brief_error")
                            )
                        }
                    }
                }
            }

            // Evidence-First Rogue Cell & RF Intelligence Feed
            item {
                Text(
                    text = "RADIO & TRANSPORT ANOMALY AUDIT (EVIDENCE-FIRST)",
                    style = MaterialTheme.typography.labelSmall,
                    color = PhosphorCyan,
                    fontWeight = FontWeight.Bold
                )
            }

            if (securityEvents.isEmpty()) {
                item {
                    TacticalEmptyState(
                        title = if (isRefreshing) "Scanning Radio & Transport Events..." else "No Anomaly Events Observed",
                        description = "Run a security audit to inspect cellular downgrade signals, Wi-Fi encryption, and transport posture.",
                        icon = Icons.Default.Security,
                        modifier = Modifier.testTag("threat_center_empty_state"),
                        actionLabel = if (!isRefreshing) "SCAN SECURITY AUDIT" else null,
                        actionTestTag = "threat_center_empty_scan_button",
                        onAction = if (!isRefreshing) onRefresh else null
                    )
                }
            } else {
                items(securityEvents, key = { it.id }) { ev ->
                    SecurityEventCard(ev)
                }
            }

            // Interactive Link Safety Checker
            item {
                TacticalCard(
                    title = "Link Safety Inspector",
                    icon = Icons.Default.Link
                ) {
                    Text(
                        text = "Inspect suspicious URLs for unencrypted HTTP, raw IP hosts, Punycode IDN homoglyphs, and open redirects before opening.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PhosphorTextSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Paste URL to analyze") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_inspector_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { if (urlInput.isNotBlank()) onInspectUrl(urlInput) },
                        enabled = urlInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = PhosphorPrimary, contentColor = PhosphorBgPrimary),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("link_inspector_button")
                    ) {
                        Text("INSPECT LINK", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    if (lastLinkInspection != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val color = classificationColor(lastLinkInspection.classification)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(PhosphorBgPrimary)
                                .border(0.8.dp, color.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "VERDICT: ${lastLinkInspection.classification.name} (${lastLinkInspection.host ?: "invalid"})",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = color
                            )
                            if (lastLinkInspection.warnings.isEmpty()) {
                                Text(
                                    text = "HTTPS scheme verified; no IP literal, punycode, or redirect anomalies found.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PhosphorSecondaryGreen
                                )
                            } else {
                                lastLinkInspection.warnings.forEach { w ->
                                    Text(
                                        text = "• $w",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PhosphorAmber
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Mobile Threat Protection / Device Security Posture
            item {
                TacticalCard(
                    title = "Device Security Posture",
                    icon = Icons.Default.PhonelinkLock,
                    action = {
                        TextButton(
                            onClick = { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("threat_os_security_button")
                        ) {
                            Text("OS SECURITY", fontSize = 10.sp, color = PhosphorCyan)
                        }
                    }
                ) {
                    TelemetryRow("Android Release", "Android ${deviceSecurity.androidVersion} (API ${deviceSecurity.apiLevel})")
                    TelemetryRow("Security Patch Level", deviceSecurity.securityPatchLevel, accentColor = PhosphorPrimary)
                    TelemetryRow(
                        "Hardware Keystore",
                        if (deviceSecurity.hardwareBackedKeystoreAvailable) "AVAILABLE (TEE/StrongBox)" else "UNAVAILABLE",
                        accentColor = if (deviceSecurity.hardwareBackedKeystoreAvailable) PhosphorSecondaryGreen else PhosphorAmber
                    )
                    TelemetryRow(
                        "Developer Options",
                        when (deviceSecurity.isDeveloperOptionsEnabled) {
                            true -> "ENABLED (Expanded Attack Surface)"
                            false -> "DISABLED"
                            null -> "UNAVAILABLE"
                        },
                        accentColor = if (deviceSecurity.isDeveloperOptionsEnabled == true) PhosphorAmber else PhosphorSecondaryGreen
                    )
                    TelemetryRow(
                        "Unknown App Installs",
                        when (deviceSecurity.canInstallUnknownPackages) {
                            true -> "ALLOWED FOR THIS PACKAGE"
                            false -> "RESTRICTED"
                            null -> "PRE-OREO"
                        }
                    )
                }
            }

            // Visible Launcher Apps Sensitive Permission Audit (Play-policy compliant)
            item {
                TacticalCard(
                    title = "Visible Launcher App Permissions (${deviceSecurity.sensitiveAppsAudit.size})",
                    icon = Icons.Default.VerifiedUser
                ) {
                    Text(
                        text = "Audits visible launcher applications granted Location, Camera, Microphone, Phone, Contacts, or SMS permissions (no QUERY_ALL_PACKAGES used).",
                        style = MaterialTheme.typography.bodySmall,
                        color = PhosphorTextSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (deviceSecurity.sensitiveAppsAudit.isEmpty()) {
                        TacticalEmptyState(
                            title = "No Sensitive Launcher Apps Flagged",
                            description = "No audited launcher applications currently hold sensitive location, camera, microphone, or telephony permissions.",
                            icon = Icons.Default.VerifiedUser,
                            accentColor = PhosphorSecondaryGreen,
                            modifier = Modifier.testTag("threat_apps_empty_state")
                        )
                    } else {
                        deviceSecurity.sensitiveAppsAudit.take(12).forEach { app ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(PhosphorBgPrimary)
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = "${app.appLabel} (${app.packageName})",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PhosphorTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = app.requestedSensitivePermissions.joinToString(", "),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 9.sp,
                                    color = PhosphorAmber
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecurityEventCard(ev: SecurityEvent) {
    val badgeColor = classificationColor(ev.classification)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(PhosphorSurface)
            .border(0.8.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Icon(Icons.Default.Security, contentDescription = null, tint = badgeColor, modifier = Modifier.size(16.dp))
                Text(
                    text = ev.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = PhosphorTextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(badgeColor.copy(alpha = 0.16f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = ev.classification.name,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        Text(text = ev.explanation, style = MaterialTheme.typography.bodySmall, color = PhosphorTextSecondary)
        Text(
            text = "EVIDENCE: ${ev.technicalEvidence}",
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.sp,
            color = PhosphorCyan
        )
        Text(
            text = "ACTION: ${ev.recommendedAction}",
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.sp,
            color = PhosphorPrimary
        )
        Text(
            text = "${ev.source} · Confidence: ${ev.confidence} · ${ev.timestamp}",
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 8.sp,
            color = TextMuted
        )
    }
}

private fun classificationColor(c: SecurityClassification) = when (c) {
    SecurityClassification.NORMAL -> PhosphorSecondaryGreen
    SecurityClassification.INFORMATIONAL -> PhosphorCyan
    SecurityClassification.UNUSUAL -> PhosphorAmber
    SecurityClassification.SUSPICIOUS -> PhosphorAmber
    SecurityClassification.CRITICAL -> PhosphorRed
    SecurityClassification.UNVERIFIED -> StatusUnavailable
}
