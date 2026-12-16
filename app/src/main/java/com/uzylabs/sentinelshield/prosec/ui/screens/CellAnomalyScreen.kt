package com.uzylabs.sentinelshield.prosec.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyFinding
import com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyRiskLevel
import com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyType
import com.uzylabs.sentinelshield.prosec.ui.components.TacticalCard
import com.uzylabs.sentinelshield.prosec.ui.components.TacticalEmptyState
import com.uzylabs.sentinelshield.prosec.ui.theme.*

@Composable
fun CellAnomalyScreen(
    currentRisk: CellAnomalyRiskLevel,
    findings: List<CellAnomalyFinding>,
    totalPersistedCount: Int,
    onRunAudit: () -> Unit,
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
                .testTag("cell_anomaly_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header & Status
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "CELLULAR ANOMALY DETECTOR",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = PhosphorPrimary
                        )
                        Text(
                            text = "Room-backed heuristic audit for rogue BTS & IMSI catchers",
                            fontSize = 11.sp,
                            color = TextMuted,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                    Button(
                        onClick = onRunAudit,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PhosphorSurfaceElevated,
                            contentColor = PhosphorPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("audit_anomalies_btn")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("AUDIT", fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily)
                    }
                }
            }

            // Current Threat Level Banner
            item {
                val riskColor: Color
                val riskIcon: ImageVector
                val riskLabel: String
                when (currentRisk) {
                    CellAnomalyRiskLevel.CRITICAL_ANOMALY -> {
                        riskColor = PhosphorRed
                        riskIcon = Icons.Default.CrisisAlert
                        riskLabel = "CRITICAL ANOMALY"
                    }
                    CellAnomalyRiskLevel.HIGH_ANOMALY -> {
                        riskColor = PhosphorOrange
                        riskIcon = Icons.Default.Warning
                        riskLabel = "HIGH RISK DETECTED"
                    }
                    CellAnomalyRiskLevel.ELEVATED_RISK -> {
                        riskColor = PhosphorAmber
                        riskIcon = Icons.Default.ReportProblem
                        riskLabel = "ELEVATED RISK"
                    }
                    CellAnomalyRiskLevel.LOW_RISK -> {
                        riskColor = PhosphorPrimary
                        riskIcon = Icons.Default.Info
                        riskLabel = "LOW RISK NOTICED"
                    }
                    CellAnomalyRiskLevel.NORMAL -> {
                        riskColor = PhosphorPrimary
                        riskIcon = Icons.Default.Shield
                        riskLabel = "RADIO PARAMETERS NORMAL"
                    }
                }

                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, riskColor.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
                    colors = CardDefaults.elevatedCardColors(containerColor = riskColor.copy(alpha = 0.14f)),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 4.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(riskColor.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(riskIcon, contentDescription = null, tint = riskColor, modifier = Modifier.size(24.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = riskLabel,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = riskColor
                            )
                            Text(
                                text = "Evaluating $totalPersistedCount persisted records across handover, TAC mutation, and MCC heuristics",
                                fontSize = 11.sp,
                                color = TextMuted,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                    }
                }
            }

            // Active Findings Section
            item {
                Text(
                    text = "HEURISTIC DETECTION LOG (${findings.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = PhosphorPrimary
                )
            }

            if (findings.isEmpty()) {
                item {
                    TacticalEmptyState(
                        title = "NO ANOMALIES DETECTED",
                        description = "Persisted cell telemetry exhibits legitimate network behavior without ping-pong thrashing, TAC mutation, or reserved test MCCs.",
                        icon = Icons.Default.CheckCircle,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                items(findings, key = { it.id }) { finding ->
                    AnomalyFindingCard(finding = finding)
                }
            }
        }
    }
}

@Composable
private fun AnomalyFindingCard(finding: CellAnomalyFinding) {
    val badgeColor: Color
    val typeIcon: ImageVector
    when (finding.riskLevel) {
        CellAnomalyRiskLevel.CRITICAL_ANOMALY -> {
            badgeColor = PhosphorRed
            typeIcon = Icons.Default.CrisisAlert
        }
        CellAnomalyRiskLevel.HIGH_ANOMALY -> {
            badgeColor = PhosphorOrange
            typeIcon = Icons.Default.Warning
        }
        CellAnomalyRiskLevel.ELEVATED_RISK -> {
            badgeColor = PhosphorAmber
            typeIcon = Icons.Default.ReportProblem
        }
        CellAnomalyRiskLevel.LOW_RISK -> {
            badgeColor = PhosphorPrimary
            typeIcon = Icons.Default.Info
        }
        CellAnomalyRiskLevel.NORMAL -> {
            badgeColor = PhosphorPrimary
            typeIcon = Icons.Default.Shield
        }
    }

    TacticalCard(
        title = "${finding.type.name} [${finding.riskLevel.displayName.uppercase()}]",
        icon = typeIcon
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = finding.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = PhosphorTextPrimary
            )
            Text(
                text = finding.description,
                fontSize = 12.sp,
                color = TextSecondary
            )

            // Technical Evidence Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PhosphorBgSecondary)
                    .border(0.8.dp, PhosphorBorderSubtle, RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "EVIDENCE:",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextMuted,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                    Text(
                        text = finding.technicalEvidence,
                        fontSize = 11.sp,
                        color = badgeColor,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }

            // Recommended Action Box
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Lightbulb, contentDescription = null, tint = PhosphorPrimary, modifier = Modifier.size(14.dp))
                Text(
                    text = "Action: ${finding.recommendedAction}",
                    fontSize = 11.sp,
                    color = PhosphorPrimary,
                    fontFamily = JetBrainsMonoFontFamily
                )
            }
        }
    }
}
