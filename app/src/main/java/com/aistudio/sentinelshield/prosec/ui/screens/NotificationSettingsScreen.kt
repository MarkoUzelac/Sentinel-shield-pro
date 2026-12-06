package com.aistudio.sentinelshield.prosec.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.sentinelshield.prosec.data.local.NotificationLogEntity
import com.aistudio.sentinelshield.prosec.model.NotificationCategory
import com.aistudio.sentinelshield.prosec.model.NotificationPreferences
import com.aistudio.sentinelshield.prosec.model.SecuritySeverity
import com.aistudio.sentinelshield.prosec.ui.components.TacticalCard
import com.aistudio.sentinelshield.prosec.ui.components.TacticalEmptyState
import com.aistudio.sentinelshield.prosec.ui.theme.*

@Composable
fun NotificationSettingsScreen(
    prefs: NotificationPreferences,
    history: List<NotificationLogEntity>,
    onUpdatePrefs: (NotificationPreferences) -> Unit,
    onSendTestAlert: () -> Unit,
    onClearHistory: () -> Unit,
    onBackToAlerts: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .testTag("notifications_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onBackToAlerts != null) {
                        IconButton(
                            onClick = onBackToAlerts,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("notif_back_to_alerts_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to Notification Center",
                                tint = PhosphorPrimary
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        Text(
                            text = "ALERT CHANNELS & HISTORY",
                            style = MaterialTheme.typography.titleLarge,
                            color = PhosphorTextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "5 SECURITY CHANNELS · QUIET HOURS · AUDIT LOG",
                            style = MaterialTheme.typography.labelSmall,
                            color = PhosphorPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = onSendTestAlert,
                        colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorCyan),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("notif_test_alert_button")
                    ) {
                        Text("TEST ALERT", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 5 Category Toggles
            item {
                TacticalCard(title = "Notification Categories", icon = Icons.Default.NotificationsActive) {
                    NotificationCategory.entries.forEach { cat ->
                        val enabled = cat in prefs.enabledCategories
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(text = cat.title, style = MaterialTheme.typography.bodyMedium, color = PhosphorTextPrimary)
                                Text(text = cat.channelId, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp, color = TextMuted)
                            }
                            Switch(
                                checked = enabled,
                                onCheckedChange = { checked ->
                                    val nextCats = if (checked) prefs.enabledCategories + cat else prefs.enabledCategories - cat
                                    onUpdatePrefs(prefs.copy(enabledCategories = nextCats))
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("notif_cat_${cat.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Minimum Severity & Quiet Hours
            item {
                TacticalCard(title = "Severity Threshold & Quiet Hours", icon = Icons.Default.NotificationsOff) {
                    Text("Minimum Alert Severity", style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(SecuritySeverity.LOW, SecuritySeverity.MEDIUM, SecuritySeverity.HIGH, SecuritySeverity.CRITICAL).forEach { sev ->
                            FilterChip(
                                selected = prefs.minimumSeverity == sev,
                                onClick = { onUpdatePrefs(prefs.copy(minimumSeverity = sev)) },
                                label = { Text(sev.name, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .testTag("notif_sev_${sev.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Quiet Hours (${prefs.quietStartHour}:00 – ${prefs.quietEndHour}:00)", style = MaterialTheme.typography.bodyMedium, color = PhosphorTextPrimary)
                            Text("Suppresses non-critical popups overnight while still logging to Room.", style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)
                        }
                        Switch(
                            checked = prefs.quietHoursEnabled,
                            onCheckedChange = { onUpdatePrefs(prefs.copy(quietHoursEnabled = it)) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("notif_quiet_hours_switch")
                        )
                    }
                }
            }

            // Cellular Signal Drop Threshold
            item {
                TacticalCard(title = "Cellular Signal Drop Threshold", icon = Icons.Default.SignalCellularAlt) {
                    Text("Alert when serving cell RSSI/RSRP drops below", style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(-85, -95, -105, -115).forEach { threshold ->
                            val label = "$threshold dBm"
                            FilterChip(
                                selected = prefs.signalThresholdDbm == threshold,
                                onClick = { onUpdatePrefs(prefs.copy(signalThresholdDbm = threshold)) },
                                label = { Text(label, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .testTag("notif_signal_thresh_$threshold")
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "NOTIFICATION AUDIT LOG (${history.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = PhosphorCyan,
                        fontWeight = FontWeight.Bold
                    )
                    if (history.isNotEmpty()) {
                        TextButton(
                            onClick = onClearHistory,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("notif_clear_history_button")
                        ) {
                            Icon(Icons.Default.ClearAll, contentDescription = null, modifier = Modifier.size(14.dp), tint = PhosphorAmber)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("CLEAR", fontSize = 10.sp, color = PhosphorAmber)
                        }
                    }
                }
            }

            if (history.isEmpty()) {
                item {
                    TacticalEmptyState(
                        title = "No Logged Security Alerts",
                        description = "Triggered cellular, Wi-Fi, GNSS, and VPN alerts will appear here for chronological audit review.",
                        icon = Icons.Default.NotificationsOff,
                        modifier = Modifier.testTag("notifications_empty_state")
                    )
                }
            } else {
                items(history, key = { it.id }) { row ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(PhosphorSurface)
                            .border(0.6.dp, PhosphorBorder, RoundedCornerShape(6.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "[${row.severity}] ${row.title}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = PhosphorTextPrimary
                        )
                        Text(text = row.message, fontSize = 10.sp, color = PhosphorTextSecondary)
                        Text(
                            text = "${row.category} · Posted=${row.wasPostedToSystem} · ${row.capturedAt}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 8.sp,
                            color = TextMuted
                        )
                    }
                }
            }
        }
    }
}
