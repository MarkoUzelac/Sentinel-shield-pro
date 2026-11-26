package com.example.telemetry

import com.example.data.local.EvidenceLogDao
import com.example.data.local.EvidenceLogEntity
import com.example.persistence.CellEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/**
 * Risk classification for cellular anomaly detection based on heuristic rules.
 */
enum class CellAnomalyRiskLevel(val displayName: String, val severityOrder: Int) {
    NORMAL("Normal", 0),
    LOW_RISK("Low Risk", 1),
    ELEVATED_RISK("Elevated Risk", 2),
    HIGH_ANOMALY("High Anomaly", 3),
    CRITICAL_ANOMALY("Critical Anomaly", 4)
}

/**
 * Categorized anomaly types according to cellular threat intelligence standards.
 */
enum class CellAnomalyType {
    RAPID_HANDOVER_THRASHING,
    TAC_MUTATION_SAME_CELL,
    RESERVED_TEST_MCC_MNC,
    UNEXPECTED_COUNTRY_SHIFT,
    UNEXPECTED_SIGNAL_DROP,
    FORCED_2G_DOWNGRADE,
    UNVERIFIED_AREA_CODE,
    ANOMALOUS_SIGNAL_SURGE
}

/**
 * Immutable finding representing an evaluated cellular anomaly.
 */
data class CellAnomalyFinding(
    val id: String,
    val type: CellAnomalyType,
    val riskLevel: CellAnomalyRiskLevel,
    val title: String,
    val description: String,
    val technicalEvidence: String,
    val recommendedAction: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val formattedTimestamp: String = formatUtcTimestamp(timestampMs)
) {
    companion object {
        fun formatUtcTimestamp(millis: Long): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            return sdf.format(Date(millis))
        }
    }
}

/**
 * Heuristic Cellular Anomaly Detection Engine.
 *
 * Audits persisted cell telemetry history from Room to detect:
 * 1. Rapid handover thrashing (ping-pong switching between towers).
 * 2. TAC/LAC changes for the same reported network and cell identity.
 * 3. Unusual test/reserved MCC values on serving cells (heuristic only).
 * 4. Unexpected country shifts without extended offline transition.
 * 5. Unexpected sudden signal drops (>25 dBm plunge) and forced 4G/5G -> 2G GSM downgrade.
 *
 * Categorizes risk as NORMAL, LOW_RISK, ELEVATED_RISK, HIGH_ANOMALY, or CRITICAL_ANOMALY.
 */
class CellAnomalyDetector(
    private val evidenceLogDao: EvidenceLogDao? = null,
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.Default),
    private val onAnomalyTriggered: ((CellAnomalyFinding) -> Unit)? = null
) {
    private val _currentRiskLevel = MutableStateFlow(CellAnomalyRiskLevel.NORMAL)
    val currentRiskLevel: StateFlow<CellAnomalyRiskLevel> = _currentRiskLevel.asStateFlow()

    private val _recentFindings = MutableStateFlow<List<CellAnomalyFinding>>(emptyList())
    val recentFindings: StateFlow<List<CellAnomalyFinding>> = _recentFindings.asStateFlow()

    private val loggedAnomalyIds = ConcurrentHashMap.newKeySet<String>()

    /**
     * Evaluates a chronologically descending or ascending list of [CellEntity] records
     * and produces heuristic anomaly findings.
     */
    fun evaluateCellHistory(cells: List<CellEntity>): List<CellAnomalyFinding> {
        if (cells.isEmpty()) return emptyList()

        // Ensure chronological order (oldest to newest) for sequence analysis
        val chronological = cells.sortedBy { it.timestamp }
        val findings = mutableListOf<CellAnomalyFinding>()

        // 1. Heuristic: Reserved / Test MCC or MNC
        findings.addAll(detectTestOrReservedMccMnc(chronological))

        // 2. Heuristic: TAC/LAC Mutation on same Cell ID
        findings.addAll(detectTacMutationSameCell(chronological))

        // 3. Heuristic: Rapid Handover Thrashing (Ping-Pong)
        findings.addAll(detectHandoverThrashing(chronological))

        // 4. Heuristic: Sudden Signal Plunge & Forced 2G Downgrade
        findings.addAll(detectSignalPlungesAndDowngrades(chronological))

        // 5. Heuristic: Unexpected Country Shift
        findings.addAll(detectUnexpectedCountryShift(chronological))

        // 6. Heuristic: Missing or Null Area Codes
        findings.addAll(detectUnverifiedAreaCodes(chronological))

        return findings.distinctBy { it.id }
    }

    /**
     * Executes an audit pass on the provided cells, updates StateFlows, logs severe
     * findings into [EvidenceLogDao], and triggers audio/notification callbacks.
     */
    fun audit(cells: List<CellEntity>) {
        val findings = evaluateCellHistory(cells)
        val maxRisk = findings.maxByOrNull { it.riskLevel.severityOrder }?.riskLevel
            ?: CellAnomalyRiskLevel.NORMAL

        _recentFindings.value = findings
        _currentRiskLevel.value = maxRisk

        // Persist and dispatch new HIGH / CRITICAL findings
        findings.filter { it.riskLevel.severityOrder >= CellAnomalyRiskLevel.HIGH_ANOMALY.severityOrder }
            .forEach { finding ->
                if (loggedAnomalyIds.add(finding.id)) {
                    onAnomalyTriggered?.invoke(finding)
                    logToEvidenceDao(finding)
                }
            }
    }

    private fun detectTestOrReservedMccMnc(cells: List<CellEntity>): List<CellAnomalyFinding> {
        val findings = mutableListOf<CellAnomalyFinding>()
        val testMccs = setOf("001", "000", "999") // MCC 901 is allocated for international/shared networks.

        cells.filter { it.registered }.forEach { cell ->
            val mcc = cell.mcc?.trim()
            val mnc = cell.mnc?.trim()

            if (!mcc.isNullOrEmpty() && testMccs.contains(mcc)) {
                findings += CellAnomalyFinding(
                    id = "TEST_MCC_${mcc}_${mnc.orEmpty()}_${cell.technology}_${cell.cellId ?: "unknown"}",
                    type = CellAnomalyType.RESERVED_TEST_MCC_MNC,
                    riskLevel = CellAnomalyRiskLevel.ELEVATED_RISK,
                    title = "Unusual Test / Reserved MCC Observed ($mcc)",
                    description = "The registered-cell record reports MCC $mcc (MNC: ${mnc ?: "unavailable"}). This can occur in test or non-standard network contexts. A single observation does not establish a rogue base station or interception.",
                    technicalEvidence = "Cell ID: ${cell.cellId}, Tech: ${cell.technology}, MCC: $mcc, MNC: $mnc, Signal: ${cell.signalStrength} dBm",
                    recommendedAction = "Confirm the operator and roaming context, then collect repeated observations before treating this as a security incident.",
                    timestampMs = cell.timestamp
                )
            }
        }
        return findings
    }

    private fun detectTacMutationSameCell(cells: List<CellEntity>): List<CellAnomalyFinding> {
        val findings = mutableListOf<CellAnomalyFinding>()
        val cellIdGroups = cells.filter { it.registered && it.cellId != null && it.areaCode != null && it.areaCode > 0 && !it.mcc.isNullOrBlank() && !it.mnc.isNullOrBlank() }
            .groupBy { "${it.mcc!!.trim()}|${it.mnc!!.trim()}|${it.technology}|${it.cellId}" }

        for ((networkCellKey, observations) in cellIdGroups) {
            val distinctAreaCodes = observations.mapNotNull { it.areaCode }.distinct()
            if (distinctAreaCodes.size > 1) {
                val latest = observations.maxByOrNull { it.timestamp } ?: continue
                findings += CellAnomalyFinding(
                    id = "TAC_MUTATION_${networkCellKey}_${distinctAreaCodes.joinToString("_")}",
                    type = CellAnomalyType.TAC_MUTATION_SAME_CELL,
                    riskLevel = CellAnomalyRiskLevel.ELEVATED_RISK,
                    title = "Area Code Changed for Same Reported Cell Identity",
                    description = "The same network and reported cell identity appeared with multiple TAC/LAC values (${distinctAreaCodes.joinToString(", ")}). Carrier reconfiguration, identifier reuse, stale modem data, or reporting differences can also explain this; the observation alone is not proof of an IMSI catcher.",
                    technicalEvidence = "Network/cell key: $networkCellKey, observed TAC/LAC values: $distinctAreaCodes, timestamp: ${latest.timestamp}",
                    recommendedAction = "Collect fresh time-separated observations and compare with carrier information before escalating.",
                    timestampMs = latest.timestamp
                )
            }
        }
        return findings
    }

    private fun detectHandoverThrashing(cells: List<CellEntity>): List<CellAnomalyFinding> {
        val findings = mutableListOf<CellAnomalyFinding>()
        val registeredCells = cells.filter { it.registered && it.cellId != null }
        if (registeredCells.size < 4) return findings

        // Slide a 90-second window across chronological observations
        val windowMs = 90_000L
        for (i in 3 until registeredCells.size) {
            val current = registeredCells[i]
            val windowStart = current.timestamp - windowMs
            val recentInWindow = registeredCells.subList(0, i + 1)
                .filter { it.timestamp >= windowStart }

            if (recentInWindow.size >= 4) {
                val distinctIds = recentInWindow.mapNotNull { it.cellId }.distinct()
                // If 3+ distinct cell switches in 90 seconds
                if (distinctIds.size >= 3) {
                    val switches = countCellSwitches(recentInWindow)
                    if (switches >= 3) {
                        findings += CellAnomalyFinding(
                            id = "HANDOVER_THRASH_${current.cellId}_${current.timestamp / 60_000}",
                            type = CellAnomalyType.RAPID_HANDOVER_THRASHING,
                            riskLevel = CellAnomalyRiskLevel.HIGH_ANOMALY,
                            title = "Rapid Handover Thrashing Detected",
                            description = "Device reported $switches serving-cell handovers between ${distinctIds.size} cell IDs within 90 seconds. Movement, overlapping coverage, weak signal, or network tuning can cause this; it is not proof of interception.",
                            technicalEvidence = "Tower IDs: ${distinctIds.joinToString(", ")}, Time Window: 90s, Switches: $switches",
                            recommendedAction = "Repeat the observation while stationary and compare it with signal quality and ordinary coverage conditions.",
                            timestampMs = current.timestamp
                        )
                        break
                    }
                }
            }
        }
        return findings
    }

    private fun detectSignalPlungesAndDowngrades(cells: List<CellEntity>): List<CellAnomalyFinding> {
        val findings = mutableListOf<CellAnomalyFinding>()
        val registeredCells = cells.filter { it.registered && it.signalStrength != null }
        if (registeredCells.size < 2) return findings

        for (i in 1 until registeredCells.size) {
            val prev = registeredCells[i - 1]
            val curr = registeredCells[i]

            val timeDiffMs = curr.timestamp - prev.timestamp
            // Evaluate transitions within 30 seconds
            if (timeDiffMs in 1..30_000L) {
                val prevSignal = prev.signalStrength ?: continue
                val currSignal = curr.signalStrength ?: continue
                val drop = prevSignal - currSignal

                // Sudden plunge > 25 dBm
                if (drop >= 25 && currSignal <= -110) {
                    // Check if accompanied by downgrade from 4G/5G to 2G
                    val isDowngradeTo2G = (prev.technology == "LTE" || prev.technology == "NR") &&
                            (curr.technology == "GSM" || curr.technology == "CDMA")

                    if (isDowngradeTo2G) {
                        findings += CellAnomalyFinding(
                            id = "FORCED_2G_DOWNGRADE_${curr.timestamp}",
                            type = CellAnomalyType.FORCED_2G_DOWNGRADE,
                            riskLevel = CellAnomalyRiskLevel.HIGH_ANOMALY,
                            title = "Abrupt Signal Drop with 2G Fallback",
                            description = "Signal dropped ${drop} dBm before the reported fallback from ${prev.technology} to ${curr.technology}. Weak coverage, roaming, modem/carrier behavior, or interference can cause this; it does not confirm a cellular interceptor.",
                            technicalEvidence = "Prev: ${prev.technology} (${prevSignal} dBm) -> Curr: ${curr.technology} (${currSignal} dBm), Drop: ${drop} dBm in ${timeDiffMs / 1000}s",
                            recommendedAction = "Check coverage and repeat the scan. Disable 2G in Android SIM settings if the device and carrier support that option.",
                            timestampMs = curr.timestamp
                        )
                    } else {
                        findings += CellAnomalyFinding(
                            id = "SIGNAL_PLUNGE_${curr.timestamp}",
                            type = CellAnomalyType.UNEXPECTED_SIGNAL_DROP,
                            riskLevel = CellAnomalyRiskLevel.ELEVATED_RISK,
                            title = "Unexpected Rapid Signal Plunge",
                            description = "Radio signal dropped by $drop dBm within ${timeDiffMs / 1000} seconds into weak coverage (${currSignal} dBm).",
                            technicalEvidence = "Prior: $prevSignal dBm, Current: $currSignal dBm, Technology: ${curr.technology}, Delta: -$drop dBm",
                            recommendedAction = "Check coverage, indoor attenuation, movement and recent network changes; repeat measurements before escalating.",
                            timestampMs = curr.timestamp
                        )
                    }
                }
            }
        }
        return findings
    }

    private fun detectUnexpectedCountryShift(cells: List<CellEntity>): List<CellAnomalyFinding> {
        val findings = mutableListOf<CellAnomalyFinding>()
        val validMccCells = cells.filter { it.registered && !it.mcc.isNullOrBlank() }
        if (validMccCells.size < 2) return findings

        for (i in 1 until validMccCells.size) {
            val prev = validMccCells[i - 1]
            val curr = validMccCells[i]
            val timeDiffMs = curr.timestamp - prev.timestamp

            // If MCC changes within less than 2 hours without airplane mode
            if (prev.mcc != curr.mcc && timeDiffMs < 2 * 3600_000L) {
                findings += CellAnomalyFinding(
                    id = "COUNTRY_SHIFT_${prev.mcc}_${curr.mcc}_${curr.timestamp}",
                    type = CellAnomalyType.UNEXPECTED_COUNTRY_SHIFT,
                    riskLevel = CellAnomalyRiskLevel.ELEVATED_RISK,
                    title = "Mobile Country Code Changed",
                    description = "The reported Mobile Country Code changed from ${prev.mcc} to ${curr.mcc}. Roaming, border coverage, SIM/eSIM changes, operator reconfiguration, or stale modem observations can explain this; the change alone does not indicate a rogue transceiver.",
                    technicalEvidence = "Previous MCC: ${prev.mcc}, Current MCC: ${curr.mcc}, Interval: ${timeDiffMs / 1000}s",
                    recommendedAction = "Confirm the current operator and roaming state, then compare a fresh observation before escalating.",
                    timestampMs = curr.timestamp
                )
            }
        }
        return findings
    }

    private fun detectUnverifiedAreaCodes(cells: List<CellEntity>): List<CellAnomalyFinding> {
        val findings = mutableListOf<CellAnomalyFinding>()
        cells.filter { it.registered }.forEach { cell ->
            if (cell.areaCode == null || cell.areaCode == 0 || cell.areaCode == 65535) {
                findings += CellAnomalyFinding(
                    id = "UNVERIFIED_TAC_${cell.cellId}_${cell.timestamp}",
                    type = CellAnomalyType.UNVERIFIED_AREA_CODE,
                    riskLevel = CellAnomalyRiskLevel.LOW_RISK,
                    title = "Unverified Area Code (TAC/LAC)",
                    description = "Android or the modem did not expose a usable area code (${cell.areaCode ?: "UNAVAILABLE"}). This is a data-availability limitation, not evidence of abnormal network behavior.",
                    technicalEvidence = "Cell ID: ${cell.cellId}, Tech: ${cell.technology}, Area Code: ${cell.areaCode ?: "UNAVAILABLE"}",
                    recommendedAction = "Treat the area code as unavailable and do not infer a security threat from the missing value.",
                    timestampMs = cell.timestamp
                )
            }
        }
        return findings
    }

    private fun countCellSwitches(cells: List<CellEntity>): Int {
        var switches = 0
        for (i in 1 until cells.size) {
            if (cells[i].cellId != cells[i - 1].cellId) {
                switches++
            }
        }
        return switches
    }

    private fun logToEvidenceDao(finding: CellAnomalyFinding) {
        val dao = evidenceLogDao ?: return
        coroutineScope.launch {
            try {
                dao.insertLog(
                    EvidenceLogEntity(
                        domain = "CELLULAR",
                        timestampMs = finding.timestampMs,
                        capturedAt = finding.formattedTimestamp,
                        source = "CellAnomalyDetector",
                        measurement = "${finding.type.name} [${finding.riskLevel.displayName.uppercase()}]",
                        confidence = "HEURISTIC",
                        verificationStatus = "UNVERIFIED",
                        details = "${finding.title}: ${finding.description} | Action: ${finding.recommendedAction} | Evidence: ${finding.technicalEvidence}"
                    )
                )
            } catch (_: Exception) {
            }
        }
    }
}
