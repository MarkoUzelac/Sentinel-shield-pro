package com.aistudio.sentinelshield.prosec.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.sentinelshield.prosec.data.local.NotificationLogEntity
import com.aistudio.sentinelshield.prosec.ui.components.TacticalCard
import com.aistudio.sentinelshield.prosec.ui.components.TacticalEmptyState
import com.aistudio.sentinelshield.prosec.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationCenterScreen(
    notifications: List<NotificationLogEntity>,
    onMarkAsRead: (Long) -> Unit,
    onMarkAllAsRead: () -> Unit,
    onDeleteNotification: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onNavigateToTarget: (String) -> Unit,
    onOpenSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableStateOf("ALL") }
    var selectedNotificationDetail by remember { mutableStateOf<NotificationLogEntity?>(null) }

    val filteredNotifications = remember(notifications, selectedFilter) {
        when (selectedFilter) {
            "CRITICAL" -> notifications.filter { it.severity == "CRITICAL" }
            "HIGH" -> notifications.filter { it.severity == "HIGH" }
            "UNREAD" -> notifications.filter { !it.isRead }
            "CELLULAR" -> notifications.filter { it.category.contains("CELL", ignoreCase = true) }
            "NETWORK" -> notifications.filter { it.category.contains("NET", ignoreCase = true) || it.category.contains("WIFI", ignoreCase = true) }
            "BLUETOOTH" -> notifications.filter { it.category.contains("BLE", ignoreCase = true) || it.category.contains("BLUETOOTH", ignoreCase = true) }
            else -> notifications
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .testTag("notification_center_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header & Actions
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
                            text = "NOTIFICATION CENTER",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = PhosphorPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Alert history, source modules & verification status",
                            fontSize = 11.sp,
                            color = TextMuted,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (onOpenSettings != null) {
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("notification_settings_btn")
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = "Notification Channel Settings", tint = PhosphorCyan)
                            }
                        }
                        Button(
                            onClick = onMarkAllAsRead,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PhosphorSurfaceElevated,
                                contentColor = PhosphorPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("mark_all_read_btn")
                        ) {
                            Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("READ", fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily)
                        }
                        Button(
                            onClick = onClearHistory,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PhosphorRed.copy(alpha = 0.15f),
                                contentColor = PhosphorRed
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("clear_history_btn")
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("CLEAR", fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily)
                        }
                    }
                }
            }

            // Filter Chips Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val filters = listOf("ALL", "UNREAD", "CRITICAL", "HIGH", "CELLULAR", "NETWORK", "BLUETOOTH")
                    filters.forEach { filter ->
                        val isSelected = selectedFilter == filter
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PhosphorPrimary.copy(alpha = 0.25f),
                                selectedLabelColor = PhosphorPrimary,
                                containerColor = PhosphorSurfaceElevated,
                                labelColor = TextSecondary
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("filter_$filter")
                        )
                    }
                }
            }

            // Notification Cards List
            if (filteredNotifications.isEmpty()) {
                item {
                    TacticalEmptyState(
                        title = "NO NOTIFICATION ALERTS",
                        description = "Sentinel Shield PRO has not recorded any security detection events matching the current filter.",
                        icon = Icons.Default.NotificationsNone,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                items(filteredNotifications, key = { it.id }) { item ->
                    NotificationCard(
                        notification = item,
                        onClick = {
                            if (!item.isRead) onMarkAsRead(item.id)
                            selectedNotificationDetail = item
                        },
                        onDelete = { onDeleteNotification(item.id) }
                    )
                }
            }
        }
    }

    // Detail Dialog Sheet when a notification is clicked
    if (selectedNotificationDetail != null) {
        val detail = selectedNotificationDetail!!
        AlertDialog(
            onDismissRequest = { selectedNotificationDetail = null },
            containerColor = PhosphorBgSecondary,
            titleContentColor = PhosphorPrimary,
            textContentColor = PhosphorTextPrimary,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = when (detail.severity) {
                            "CRITICAL" -> Icons.Default.CrisisAlert
                            "HIGH" -> Icons.Default.Warning
                            else -> Icons.Default.Info
                        },
                        contentDescription = null,
                        tint = when (detail.severity) {
                            "CRITICAL" -> PhosphorRed
                            "HIGH" -> PhosphorAmber
                            else -> PhosphorPrimary
                        },
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = detail.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        DetailRow(label = "Detection Source", value = detail.sourceModule)
                    }
                    item {
                        DetailRow(label = "Severity Level", value = detail.severity)
                    }
                    item {
                        DetailRow(label = "Timestamp", value = detail.capturedAt)
                    }
                    item {
                        DetailRow(label = "Verification Status", value = detail.verificationStatus)
                    }
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = "Event Description", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                        Text(text = detail.message, fontSize = 13.sp, color = PhosphorTextPrimary)
                    }
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(PhosphorPrimary.copy(alpha = 0.08f))
                                .border(1.dp, PhosphorPrimary.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "SECURITY DISCLAIMER & INTERPRETATION:",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PhosphorPrimary,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                                Text(
                                    text = detail.disclaimer,
                                    fontSize = 11.sp,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = { selectedNotificationDetail = null },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("CLOSE", color = TextMuted, fontFamily = JetBrainsMonoFontFamily)
                    }
                    if (detail.targetScreen.isNotBlank()) {
                        Button(
                            onClick = {
                                val target = detail.targetScreen
                                selectedNotificationDetail = null
                                onNavigateToTarget(target)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PhosphorPrimary, contentColor = PhosphorBgPrimary),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("INSPECT MODULE →", fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily)
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun NotificationCard(
    notification: NotificationLogEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val severityColor = when (notification.severity) {
        "CRITICAL" -> PhosphorRed
        "HIGH" -> PhosphorAmber
        "MEDIUM" -> Color(0xFFFFB300)
        else -> PhosphorPrimary
    }

    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("notification_card_${notification.id}"),
        colors = CardDefaults.cardColors(containerColor = PhosphorSurface),
        shape = RoundedCornerShape(10.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (!notification.isRead) severityColor.copy(alpha = 0.6f) else PhosphorBorder.copy(alpha = 0.5f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Severity Indicator Box
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(severityColor.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (notification.severity) {
                        "CRITICAL" -> Icons.Default.CrisisAlert
                        "HIGH" -> Icons.Default.Warning
                        else -> Icons.Default.Notifications
                    },
                    contentDescription = null,
                    tint = severityColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = severityColor.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = notification.severity,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = severityColor,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                        if (!notification.isRead) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(PhosphorPrimary)
                            )
                        }
                    }
                    Text(
                        text = notification.capturedAt,
                        fontSize = 10.sp,
                        color = TextMuted,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }

                Text(
                    text = notification.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = PhosphorTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = notification.message,
                    fontSize = 11.sp,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(36.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Delete Notification", tint = TextMuted, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontSize = 11.sp, color = TextMuted, fontFamily = JetBrainsMonoFontFamily)
        Text(text = value, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PhosphorTextPrimary, fontFamily = JetBrainsMonoFontFamily)
    }
}
