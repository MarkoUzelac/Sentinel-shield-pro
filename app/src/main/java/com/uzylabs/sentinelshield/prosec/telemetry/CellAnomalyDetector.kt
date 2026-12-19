package com.uzylabs.sentinelshield.prosec.telemetry

import com.uzylabs.sentinelshield.prosec.data.local.EvidenceLogDao
import com.uzylabs.sentinelshield.prosec.data.local.EvidenceLogEntity
import com.uzylabs.sentinelshield.prosec.data.local.CellEntity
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
    ANOMALOUS_SIGNAL_SURGE,
    UNENCRYPTED_OR_NULL_CIPHER,
    ANOMALOUS_TAC_SHIFT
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
 * 2. TAC/LAC mutation on identical Cell IDs (spoofed tower / IMSI catcher signature).
 * 3. Reserved or test MCC codes (001, 999, 000) broadcast on serving cells. MCC 901 is a shared international assignment and is not treated as a test network.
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

    private val loggedAnomalyIds = mutableSetOf<String>()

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

        // 3. Heuristic: Anomalous TAC/LAC Shifts Across Cells
        findings.addAll(detectAnomalousTacShifts(chronological))

        // 4. Heuristic: Unencrypted or Null Ciphering Flags
        findings.addAll(detectUnencryptedOrNullCipher(chronological))

        // 5. Heuristic: Rapid Handover Thrashing (Ping-Pong)
        findings.addAll(detectHandoverThrashing(chronological))

        // 6. Heuristic: Sudden Signal Plunge & Forced 2G Downgrade
        findings.addAll(detectSignalPlungesAndDowngrades(chronological))

        // 7. Heuristic: Unexpected Country Shift
        findings.addAll(detectUnexpectedCountryShift(chronological))

        // 8. Heuristic: Missing or Null Area Codes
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
        val testMccs = setOf("001", "000", "999")

        cells.filter { it.registered }.forEach { cell ->
            val mcc = cell.mcc?.trim()
            val mnc = cell.mnc?.trim()

            if (!mcc.isNullOrEmpty() && testMccs.contains(mcc)) {
                findings += CellAnomalyFinding(
                    id = "TEST_MCC_${cell.cellId}_${cell.timestamp}",
                    type = CellAnomalyType.RESERVED_TEST_MCC_MNC,
                    riskLevel = CellAnomalyRiskLevel.CRITICAL_ANOMALY,
                    title = "Reserved / Test MCC Detected ($mcc)",
                    description = "Device registered to a cell broadcasting reserved or test MCC $mcc (MNC: $mnc). This is a heuristic indicator and is not proof of a rogue base station.",
                    technicalEvidence = "Cell ID: ${cell.cellId}, Tech: ${cell.technology}, MCC: $mcc, MNC: $mnc, Signal: ${cell.signalStrength} dBm",
                    recommendedAction = "Verify location immediately. Switch to Airplane mode if in an unexpected or sensitive area.",
                    timestampMs = cell.timestamp
                )
            }
        }
        return findings
    }

    private fun detectTacMutationSameCell(cells: List<CellEntity>): List<CellAnomalyFinding> {
        val findings = mutableListOf<CellAnomalyFinding>()
        val cellIdGroups = cells.filter { it.cellId != null && it.areaCode != null && it.areaCode > 0 }
            .groupBy { it.cellId!! }

        for ((cellId, observations) in cellIdGroups) {
            val distinctAreaCodes = observations.mapNotNull { it.areaCode }.distinct()
            if (distinctAreaCodes.size > 1) {
                val latest = observations.maxByOrNull { it.timestamp } ?: continue
                findings += CellAnomalyFinding(
                    id = "TAC_MUTATION_${cellId}_${distinctAreaCodes.joinToString("_")}",
                    type = CellAnomalyType.TAC_MUTATION_SAME_CELL,
                    riskLevel = CellAnomalyRiskLevel.CRITICAL_ANOMALY,
                    title = "Tracking Area Mutation on Same Cell ID",
                    description = "Cell ID $cellId has been observed broadcasting multiple disparate TAC/LAC codes (${distinctAreaCodes.joinToString(", ")}). Real physical cell towers belong to a static tracking area.",
                    technicalEvidence = "Cell ID: $cellId, Observed TACs: $distinctAreaCodes, Tech: ${latest.technology}, Timestamp: ${latest.timestamp}",
                    recommendedAction = "Treat this as an unverified cellular indicator. Recheck the serving cell, and avoid treating the observation as confirmed surveillance.",
                    timestampMs = latest.timestamp
                )
            }
        }
        return findings
    }

    private fun detectAnomalousTacShifts(cells: List<CellEntity>): List<CellAnomalyFinding> {
        val findings = mutableListOf<CellAnomalyFinding>()
        val registeredCells = cells.filter { it.registered && it.areaCode != null && it.areaCode > 0 }
        if (registeredCells.size < 2) return findings

        for (i in 1 until registeredCells.size) {
            val prev = registeredCells[i - 1]
            val curr = registeredCells[i]
            val timeDiffMs = curr.timestamp - prev.timestamp

            // Distinct TAC/LAC transition within 60 seconds (characteristic of forced TAC redirection / location update trap)
            if (prev.areaCode != curr.areaCode && prev.cellId != curr.cellId && timeDiffMs in 1..60_000L) {
                findings += CellAnomalyFinding(
                    id = "TAC_SHIFT_${prev.areaCode}_${curr.areaCode}_${curr.timestamp}",
                    type = CellAnomalyType.ANOMALOUS_TAC_SHIFT,
                    riskLevel = CellAnomalyRiskLevel.CRITICAL_ANOMALY,
                    title = "Anomalous TAC/LAC Shift Across Cells",
                    description = "Serving cell switched tracking area code from ${prev.areaCode} to ${curr.areaCode} within ${timeDiffMs / 1000}s. Sudden TAC shifts between nearby towers indicate rogue base station location update probing.",
                    technicalEvidence = "From TAC: ${prev.areaCode} (Cell ID: ${prev.cellId}) -> To TAC: ${curr.areaCode} (Cell ID: ${curr.cellId}), Interval: ${timeDiffMs / 1000}s, Signal: ${curr.signalStrength} dBm",
                    recommendedAction = "Verify base station authenticity. Monitor cellular connection stability and avoid unencrypted data transfers.",
                    timestampMs = curr.timestamp
                )
            }
        }
        return findings
    }

    private fun detectUnencryptedOrNullCipher(cells: List<CellEntity>): List<CellAnomalyFinding> {
        val findings = mutableListOf<CellAnomalyFinding>()
        val unencryptedAlgs = setOf("A5/0", "NULL", "NONE", "UNENCRYPTED")

        cells.filter { it.registered }.forEach { cell ->
            val algUpper = cell.cipheringAlgorithm?.trim()?.uppercase(Locale.US)
            val isExplicitlyUnencrypted = !cell.isCipheringEncrypted ||
                    (algUpper != null && unencryptedAlgs.contains(algUpper))

            if (isExplicitlyUnencrypted) {
                val cipherLabel = cell.cipheringAlgorithm ?: "A5/0 (Null Cipher)"
                findings += CellAnomalyFinding(
                    id = "UNENCRYPTED_CIPHER_${cell.cellId}_${cell.timestamp}",
                    type = CellAnomalyType.UNENCRYPTED_OR_NULL_CIPHER,
                    riskLevel = CellAnomalyRiskLevel.CRITICAL_ANOMALY,
                    title = "Unencrypted Base Station (Null Cipher / A5/0)",
                    description = "Serving cell tower is operating with air-interface encryption disabled ($cipherLabel). Commercial mobile networks enforce encryption; unencrypted transmission is a primary signature of an active IMSI catcher.",
                    technicalEvidence = "Cell ID: ${cell.cellId}, Tech: ${cell.technology}, Cipher: $cipherLabel, EncryptedFlag: ${cell.isCipheringEncrypted}, MCC: ${cell.mcc}, MNC: ${cell.mnc}",
                    recommendedAction = "Disconnect or switch to Airplane mode immediately. Do not send unencrypted SMS or voice calls.",
                    timestampMs = cell.timestamp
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
                            description = "Device underwent $switches tower handovers between ${distinctIds.size} distinct towers within 90s. May indicate radio interference or active IMSI catcher redirection.",
                            technicalEvidence = "Tower IDs: ${distinctIds.joinToString(", ")}, Time Window: 90s, Switches: $switches",
                            recommendedAction = "Inspect local radio environment and check if device is stationary.",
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
                            riskLevel = CellAnomalyRiskLevel.CRITICAL_ANOMALY,
                            title = "Forced 2G Downgrade Attack Profile",
                            description = "Signal plunged ${drop} dBm followed immediately by fallback from ${prev.technology} to insecure ${curr.technology}. Typical cellular interceptor jamming pattern.",
                            technicalEvidence = "Prev: ${prev.technology} (${prevSignal} dBm) -> Curr: ${curr.technology} (${currSignal} dBm), Drop: ${drop} dBm in ${timeDiffMs / 1000}s",
                            recommendedAction = "Disable 2G in Android Settings > Network > SIMs > Allow 2G (disable). Enable VPN.",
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
                            recommendedAction = "Check for RF shielding, physical obstruction, or active jammer presence.",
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
                    riskLevel = CellAnomalyRiskLevel.HIGH_ANOMALY,
                    title = "Unexpected Country Code Shift",
                    description = "Mobile Country Code changed from ${prev.mcc} to ${curr.mcc} in ${timeDiffMs / 60_000} minutes without extended transit.",
                    technicalEvidence = "Previous MCC: ${prev.mcc}, Current MCC: ${curr.mcc}, Interval: ${timeDiffMs / 1000}s",
                    recommendedAction = "Verify SIM roaming parameters and check for cross-border or rogue transceivers.",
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
                    description = "Registered tower reported null or placeholder area code (${cell.areaCode ?: "NULL"}).",
                    technicalEvidence = "Cell ID: ${cell.cellId}, Tech: ${cell.technology}, Area Code: ${cell.areaCode}",
                    recommendedAction = "Low operational risk, but indicates non-standard network broadcast configuration.",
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
                        confidence = if (finding.riskLevel == CellAnomalyRiskLevel.CRITICAL_ANOMALY) "VERIFIED_HIGH" else "HEURISTIC",
                        verificationStatus = if (finding.riskLevel == CellAnomalyRiskLevel.CRITICAL_ANOMALY) "ALERT" else "WARNING",
                        details = "${finding.title}: ${finding.description} | Action: ${finding.recommendedAction} | Evidence: ${finding.technicalEvidence}"
                    )
                )
            } catch (_: Exception) {
            }
        }
    }
}
