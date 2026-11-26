package com.example.ui.screens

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.EvidenceLogEntity
import com.example.ui.theme.*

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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showConfirmClear by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "EVIDENCE ARCHIVE & REPORTS",
                    style = MaterialTheme.typography.titleLarge,
                    color = PhosphorTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${logs.size} ROOM RECORDS · SEARCHABLE · CSV & PDF EXPORT",
                    style = MaterialTheme.typography.labelSmall,
                    color = PhosphorPrimary
                )
            }
            if (logs.isNotEmpty()) {
                IconButton(
                    onClick = { showConfirmClear = true },
                    modifier = Modifier.testTag("evidence_clear_all_button")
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
                    label = { Text(dom, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PhosphorPrimary.copy(alpha = 0.22f),
                        selectedLabelColor = PhosphorPrimary
                    )
                )
            }
        }

        // CSV / PDF Export Actions
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    onExportCsv { shareIntent ->
                        context.startActivity(Intent.createChooser(shareIntent, "Share Evidence CSV"))
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = PhosphorSurfaceElevated, contentColor = PhosphorCyan),
                modifier = Modifier.weight(1f).testTag("export_csv_button")
            ) {
                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("EXPORT CSV", fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = {
                    onExportPdf { shareIntent ->
                        context.startActivity(Intent.createChooser(shareIntent, "Share Audit PDF"))
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = PhosphorPrimary, contentColor = PhosphorBgPrimary),
                modifier = Modifier.weight(1f).testTag("export_pdf_button")
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("EXPORT PDF", fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Evidence Timeline List
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(logs, key = { it.id }) { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(PhosphorSurface)
                        .border(0.6.dp, PhosphorBorder, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                        Text(
                            text = "[${entry.domain}] ${entry.measurement}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = PhosphorTextPrimary
                        )
                        Text(
                            text = entry.details,
                            fontSize = 10.sp,
                            color = PhosphorTextSecondary,
                            maxLines = 2
                        )
                        Text(
                            text = "${entry.capturedAt} · ${entry.source} · ${entry.verificationStatus}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 8.sp,
                            color = TextMuted
                        )
                    }
                    IconButton(onClick = { onDeleteLog(entry.id) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Evidence Entry", tint = TextMuted, modifier = Modifier.size(16.dp))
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
}
