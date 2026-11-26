package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.NotificationLogEntity
import com.example.model.NotificationCategory
import com.example.model.NotificationPreferences
import com.example.model.SecuritySeverity
import com.example.ui.components.TacticalCard
import com.example.ui.theme.*

@Composable
fun NotificationSettingsScreen(
    prefs: NotificationPreferences,
    history: List<NotificationLogEntity>,
    onUpdatePrefs: (NotificationPreferences) -> Unit,
    onSendTestAlert: () -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ALERT CHANNELS & HISTORY",
                        style = MaterialTheme.typography.titleLarge,
                        color = PhosphorTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "5 SECURITY CHANNELS · QUIET HOURS · AUDIT LOG",
                        style = MaterialTheme.typography.labelSmall,
                        color = PhosphorPrimary
                    )
                }
                Button(
                    onClick = onSendTestAlert,
                    colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorCyan),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("notif_test_alert_button")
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = cat.title, style = MaterialTheme.typography.bodyMedium, color = PhosphorTextPrimary)
                            Text(text = cat.channelId, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp, color = TextMuted)
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { checked ->
                                val nextCats = if (checked) prefs.enabledCategories + cat else prefs.enabledCategories - cat
                                onUpdatePrefs(prefs.copy(enabledCategories = nextCats))
                            }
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(SecuritySeverity.LOW, SecuritySeverity.MEDIUM, SecuritySeverity.HIGH, SecuritySeverity.CRITICAL).forEach { sev ->
                        FilterChip(
                            selected = prefs.minimumSeverity == sev,
                            onClick = { onUpdatePrefs(prefs.copy(minimumSeverity = sev)) },
                            label = { Text(sev.name, fontSize = 9.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Quiet Hours (${prefs.quietStartHour}:00 – ${prefs.quietEndHour}:00)", style = MaterialTheme.typography.bodyMedium, color = PhosphorTextPrimary)
                        Text("Suppresses non-critical popups overnight while still logging to Room.", style = MaterialTheme.typography.labelSmall, color = PhosphorTextSecondary)
                    }
                    Switch(
                        checked = prefs.quietHoursEnabled,
                        onCheckedChange = { onUpdatePrefs(prefs.copy(quietHoursEnabled = it)) }
                    )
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
                    TextButton(onClick = onClearHistory) {
                        Icon(Icons.Default.ClearAll, contentDescription = null, modifier = Modifier.size(14.dp), tint = PhosphorAmber)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("CLEAR", fontSize = 10.sp, color = PhosphorAmber)
                    }
                }
            }
        }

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
