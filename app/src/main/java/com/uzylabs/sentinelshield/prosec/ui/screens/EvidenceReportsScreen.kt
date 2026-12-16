package com.uzylabs.sentinelshield.prosec.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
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
import com.uzylabs.sentinelshield.prosec.data.cloud.CloudSyncStatus
import com.uzylabs.sentinelshield.prosec.data.cloud.CloudSyncSummary
import com.uzylabs.sentinelshield.prosec.data.local.EvidenceLogEntity
import com.uzylabs.sentinelshield.prosec.ui.components.TacticalEmptyState
import com.uzylabs.sentinelshield.prosec.ui.theme.*

@Composable
fun EvidenceReportsScreen(
    logs: List<EvidenceLogEntity>,
    activeDomain: String,
    searchQuery: String,
    onFilterChanged: (domain: String, query: String) -> Unit,
    onDeleteLog: (Long) -> Unit,
    onClearAll: () -> Unit,
    onExportCsv: ((Intent) -> Unit) -> Unit,
    onExportPdf: ((Intent) -> Unit) -> Unit,
    onExportForensics: (((String, (Intent) -> Unit) -> Unit))? = null,
    cloudSyncSummary: CloudSyncSummary = CloudSyncSummary(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showConfirmClear by remember { mutableStateOf(false) }
    var showForensicExportDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        text = "EVIDENCE ARCHIVE & REPORTS",
                        style = MaterialTheme.typography.titleLarge,
                        color = PhosphorTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("${logs.size} ROOM RECORDS · CSV & PDF")
                            if (cloudSyncSummary.status == CloudSyncStatus.SYNCED ||
                                cloudSyncSummary.status == CloudSyncStatus.SYNCING
                            ) {
                                append(" · CLOUD ${cloudSyncSummary.syncedEvidenceCount}")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = PhosphorPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (logs.isNotEmpty()) {
                    IconButton(
                        onClick = { showConfirmClear = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("evidence_clear_all_button")
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear All Evidence", tint = PhosphorAmber)
                    }
                }
            }

            // Search input
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { onFilterChanged(activeDomain, it) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = PhosphorCyan) },
                label = { Text("Search measurements, sources, or details") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("evidence_search_input")
            )

            // Domain filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("ALL", "CELLULAR", "SECURITY", "VPN", "PERMISSIONS").forEach { dom ->
                    FilterChip(
                        selected = activeDomain == dom,
                        onClick = { onFilterChanged(dom, searchQuery) },
                        label = { Text(dom, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PhosphorPrimary.copy(alpha = 0.22f),
                            selectedLabelColor = PhosphorPrimary
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("evidence_filter_${dom.lowercase()}")
                    )
                }
            }

            // CSV / PDF / FORENSIC Export Actions
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = {
                        onExportCsv { shareIntent ->
                            context.startActivity(Intent.createChooser(shareIntent, "Share Evidence CSV"))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorCyan),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("export_csv_button")
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("LOGS CSV", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = {
                        onExportPdf { shareIntent ->
                            context.startActivity(Intent.createChooser(shareIntent, "Share Audit PDF"))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("export_pdf_button")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("AUDIT PDF", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = { showForensicExportDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = PhosphorPrimary, contentColor = PhosphorBgPrimary),
                    modifier = Modifier
                        .weight(1.3f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("export_forensics_button")
                ) {
                    Icon(Icons.Default.FolderShared, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("FORENSICS", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // Evidence Timeline List or Empty State
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (logs.isEmpty()) {
                    item {
                        val isFiltered = searchQuery.isNotBlank() || activeDomain != "ALL"
                        TacticalEmptyState(
                            title = if (isFiltered) "No Matching Evidence Records" else "Evidence Archive Empty",
                            description = if (isFiltered) {
                                "No logged telemetry or security events match domain '$activeDomain' and your current filter."
                            } else {
                                "Telemetry snapshots, VPN audits, and security anomaly events will appear here automatically."
                            },
                            icon = Icons.Default.Description,
                            modifier = Modifier.testTag("evidence_empty_state"),
                            actionLabel = if (isFiltered) "RESET FILTERS" else null,
                            actionTestTag = "evidence_reset_filters_button",
                            onAction = if (isFiltered) {
                                { onFilterChanged("ALL", "") }
                            } else {
                                null
                            }
                        )
                    }
                } else {
                    items(logs, key = { it.id }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(PhosphorSurface)
                                .border(0.8.dp, PhosphorBorder, RoundedCornerShape(14.dp))
                                .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                Text(
                                    text = "[${entry.domain}] ${entry.measurement}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = PhosphorTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = entry.details,
                                    fontSize = 10.sp,
                                    color = PhosphorTextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${entry.capturedAt} · ${entry.source} · ${entry.verificationStatus}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 8.sp,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onDeleteLog(entry.id) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("evidence_delete_${entry.id}")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Evidence Entry", tint = TextMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirmClear) {
        AlertDialog(
            onDismissRequest = { showConfirmClear = false },
            title = { Text("Delete All Evidence Records?") },
            text = { Text("This permanently deletes all local Room evidence logs. Export a CSV or PDF first if you need an archive.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearAll()
                        showConfirmClear = false
                    }
                ) {
                    Text("DELETE ALL", color = PhosphorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClear = false }) {
                    Text("CANCEL")
                }
            }
        )
    }

    if (showForensicExportDialog) {
        AlertDialog(
            onDismissRequest = { showForensicExportDialog = false },
            title = {
                Text(
                    text = "Export Cellular Forensics & Towers",
                    style = MaterialTheme.typography.titleMedium,
                    color = PhosphorPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Package recorded cellular telemetry observations and OpenCellID database tower history with SHA-256 cryptographic integrity hash for external forensic analysis.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PhosphorTextSecondary
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                showForensicExportDialog = false
                                onExportForensics?.invoke("JSON") { shareIntent ->
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Forensic JSON"))
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PhosphorCyan, contentColor = PhosphorBgPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("export_forensic_json_btn")
                        ) {
                            Text("JSON FORMAT", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                        Button(
                            onClick = {
                                showForensicExportDialog = false
                                onExportForensics?.invoke("CSV") { shareIntent ->
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Forensic CSV"))
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PhosphorPrimary, contentColor = PhosphorBgPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("export_forensic_csv_btn")
                        ) {
                            Text("CSV FORMAT", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { showForensicExportDialog = false },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("CANCEL", color = PhosphorTextSecondary, fontSize = 10.sp)
                }
            },
            containerColor = PhosphorSurface,
            textContentColor = PhosphorTextPrimary
        )
    }
}
