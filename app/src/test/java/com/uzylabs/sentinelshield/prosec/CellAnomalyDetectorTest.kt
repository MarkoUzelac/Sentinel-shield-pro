package com.uzylabs.sentinelshield.prosec

import com.uzylabs.sentinelshield.prosec.data.local.CellEntity
import com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyDetector
import com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyFinding
import com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyRiskLevel
import com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CellAnomalyDetectorTest {

    private lateinit var detector: CellAnomalyDetector
    private val triggeredFindings = mutableListOf<CellAnomalyFinding>()

    @Before
    fun setup() {
        triggeredFindings.clear()
        detector = CellAnomalyDetector(
            onAnomalyTriggered = { triggeredFindings.add(it) }
        )
    }

    @Test
    fun testNormalCellSequence_returnsNormalRisk() {
        val now = System.currentTimeMillis()
        val cells = listOf(
            CellEntity.observation(
                id = 1L,
                cellId = 1001L,
                mcc = "219",
                mnc = "01",
                technology = "LTE",
                signalStrength = -85,
                timestamp = now - 60_000,
                areaCode = 5001,
                registered = true,
                isCipheringEncrypted = true,
                cipheringAlgorithm = "AES_128"
            ),
            CellEntity.observation(
                id = 2L,
                cellId = 1001L,
                mcc = "219",
                mnc = "01",
                technology = "LTE",
                signalStrength = -87,
                timestamp = now,
                areaCode = 5001,
                registered = true,
                isCipheringEncrypted = true,
                cipheringAlgorithm = "AES_128"
            )
        )

        val findings = detector.evaluateCellHistory(cells)
        assertTrue("Expected no critical anomalies in normal sequence", findings.none { it.riskLevel == CellAnomalyRiskLevel.CRITICAL_ANOMALY })
        assertEquals(CellAnomalyRiskLevel.NORMAL, detector.currentRiskLevel.value)
    }

    @Test
    fun testReservedTestMcc_triggersCriticalAnomaly() {
        val now = System.currentTimeMillis()
        val cells = listOf(
            CellEntity.observation(
                id = 1L,
                cellId = 2002L,
                mcc = "001", // Test MCC
                mnc = "01",
                technology = "LTE",
                signalStrength = -75,
                timestamp = now,
                areaCode = 1234,
                registered = true
            )
        )

        val findings = detector.evaluateCellHistory(cells)
        val testMccFinding = findings.find { it.type == CellAnomalyType.RESERVED_TEST_MCC_MNC }
        assertNotNull("Expected finding for reserved test MCC", testMccFinding)
        assertEquals(CellAnomalyRiskLevel.CRITICAL_ANOMALY, testMccFinding?.riskLevel)
    }

    @Test
    fun testSharedInternationalMcc901_isNotTreatedAsTestNetwork() {
        val now = System.currentTimeMillis()
        val cells = listOf(
            CellEntity.observation(
                id = 1L,
                cellId = 2901L,
                mcc = "901",
                mnc = "18",
                technology = "LTE",
                signalStrength = -82,
                timestamp = now,
                areaCode = 4321,
                registered = true,
                isCipheringEncrypted = true,
                cipheringAlgorithm = "AES_128"
            )
        )

        val findings = detector.evaluateCellHistory(cells)
        assertTrue(
            "MCC 901 is a shared international assignment, not a reserved test network",
            findings.none { it.type == CellAnomalyType.RESERVED_TEST_MCC_MNC }
        )
    }

    @Test
    fun testTacMutationOnSameCellId_triggersCriticalAnomaly() {
        val now = System.currentTimeMillis()
        val cells = listOf(
            CellEntity.observation(
                id = 1L,
                cellId = 5555L,
                mcc = "219",
                mnc = "01",
                technology = "LTE",
                signalStrength = -80,
                timestamp = now - 120_000,
                areaCode = 1000,
                registered = true
            ),
            CellEntity.observation(
                id = 2L,
                cellId = 5555L, // Same Cell ID with mutated TAC
                mcc = "219",
                mnc = "01",
                technology = "LTE",
                signalStrength = -72,
                timestamp = now - 10_000,
                areaCode = 9999, // Mutated TAC
                registered = true
            )
        )

        val findings = detector.evaluateCellHistory(cells)
        val tacFinding = findings.find { it.type == CellAnomalyType.TAC_MUTATION_SAME_CELL }
        assertNotNull("Expected TAC mutation finding", tacFinding)
        assertEquals(CellAnomalyRiskLevel.CRITICAL_ANOMALY, tacFinding?.riskLevel)
        assertTrue(tacFinding!!.description.contains("9999"))
    }

    @Test
    fun testAnomalousTacShiftAcrossTowers_triggersCriticalAnomaly() {
        val now = System.currentTimeMillis()
        val cells = listOf(
            CellEntity.observation(
                id = 1L,
                cellId = 1111L,
                mcc = "219",
                mnc = "01",
                technology = "LTE",
                signalStrength = -78,
                timestamp = now - 25_000,
                areaCode = 1020,
                registered = true
            ),
            CellEntity.observation(
                id = 2L,
                cellId = 2222L,
                mcc = "219",
                mnc = "01",
                technology = "LTE",
                signalStrength = -70,
                timestamp = now,
                areaCode = 8090, // Sudden TAC shift across distinct towers in 25s
                registered = true
            )
        )

        val findings = detector.evaluateCellHistory(cells)
        val shiftFinding = findings.find { it.type == CellAnomalyType.ANOMALOUS_TAC_SHIFT }
        assertNotNull("Expected anomalous TAC shift finding", shiftFinding)
        assertEquals(CellAnomalyRiskLevel.CRITICAL_ANOMALY, shiftFinding?.riskLevel)
        assertTrue(shiftFinding!!.technicalEvidence.contains("1020"))
        assertTrue(shiftFinding.technicalEvidence.contains("8090"))
    }

    @Test
    fun testUnencryptedCipheringFlag_triggersCriticalAnomaly() {
        val now = System.currentTimeMillis()
        val cells = listOf(
            CellEntity.observation(
                id = 1L,
                cellId = 3333L,
                mcc = "219",
                mnc = "01",
                technology = "GSM",
                signalStrength = -68,
                timestamp = now,
                areaCode = 4000,
                registered = true,
                isCipheringEncrypted = false,
                cipheringAlgorithm = "A5/0"
            )
        )

        val findings = detector.evaluateCellHistory(cells)
        val unencryptedFinding = findings.find { it.type == CellAnomalyType.UNENCRYPTED_OR_NULL_CIPHER }
        assertNotNull("Expected unencrypted ciphering finding", unencryptedFinding)
        assertEquals(CellAnomalyRiskLevel.CRITICAL_ANOMALY, unencryptedFinding?.riskLevel)
        assertTrue(unencryptedFinding!!.description.contains("A5/0"))
    }

    @Test
    fun testNullCipherAlgorithmOnLte_triggersCriticalAnomaly() {
        val now = System.currentTimeMillis()
        val cells = listOf(
            CellEntity.observation(
                id = 1L,
                cellId = 4444L,
                mcc = "219",
                mnc = "01",
                technology = "LTE",
                signalStrength = -70,
                timestamp = now,
                areaCode = 2000,
                registered = true,
                isCipheringEncrypted = true,
                cipheringAlgorithm = "NULL" // Explicit NULL cipher on LTE
            )
        )

        val findings = detector.evaluateCellHistory(cells)
        val unencryptedFinding = findings.find { it.type == CellAnomalyType.UNENCRYPTED_OR_NULL_CIPHER }
        assertNotNull("Expected null cipher finding", unencryptedFinding)
        assertEquals(CellAnomalyRiskLevel.CRITICAL_ANOMALY, unencryptedFinding?.riskLevel)
    }

    @Test
    fun testEncryptedLteAndNrCiphering_doesNotTriggerUnencryptedCipheringAnomaly() {
        val now = System.currentTimeMillis()
        val cells = listOf(
            CellEntity.observation(
                id = 1L,
                cellId = 6001L,
                mcc = "219",
                mnc = "01",
                technology = "NR",
                signalStrength = -82,
                timestamp = now - 10_000,
                areaCode = 5000,
                registered = true,
                isCipheringEncrypted = true,
                cipheringAlgorithm = "NEA2_AES"
            ),
            CellEntity.observation(
                id = 2L,
                cellId = 6002L,
                mcc = "219",
                mnc = "01",
                technology = "LTE",
                signalStrength = -80,
                timestamp = now,
                areaCode = 5000,
                registered = true,
                isCipheringEncrypted = true,
                cipheringAlgorithm = "EEA2_AES"
            )
        )

        val findings = detector.evaluateCellHistory(cells)
        assertFalse(
            "Encrypted LTE and 5G NR should not produce unencrypted ciphering anomalies",
            findings.any { it.type == CellAnomalyType.UNENCRYPTED_OR_NULL_CIPHER }
        )
    }

    @Test
    fun testForced2gDowngradeAttack_triggersCriticalAnomaly() {
        val now = System.currentTimeMillis()
        val cells = listOf(
            CellEntity.observation(
                id = 1L,
                cellId = 7777L,
                mcc = "219",
                mnc = "01",
                technology = "LTE",
                signalStrength = -70,
                timestamp = now - 5000,
                areaCode = 1000,
                registered = true
            ),
            CellEntity.observation(
                id = 2L,
                cellId = 8888L,
                mcc = "219",
                mnc = "01",
                technology = "GSM", // Downgrade to 2G
                signalStrength = -115, // Severe drop of 45 dBm
                timestamp = now,
                areaCode = 1000,
                registered = true
            )
        )

        val findings = detector.evaluateCellHistory(cells)
        val downgradeFinding = findings.find { it.type == CellAnomalyType.FORCED_2G_DOWNGRADE }
        assertNotNull("Expected forced 2G downgrade finding", downgradeFinding)
        assertEquals(CellAnomalyRiskLevel.CRITICAL_ANOMALY, downgradeFinding?.riskLevel)
    }

    @Test
    fun testRapidHandoverThrashing_triggersHighAnomaly() {
        val now = System.currentTimeMillis()
        val cells = listOf(
            CellEntity.observation(id = 1L, cellId = 101L, mcc = "219", mnc = "01", technology = "LTE", signalStrength = -75, timestamp = now - 80_000, areaCode = 100, registered = true),
            CellEntity.observation(id = 2L, cellId = 102L, mcc = "219", mnc = "01", technology = "LTE", signalStrength = -76, timestamp = now - 60_000, areaCode = 100, registered = true),
            CellEntity.observation(id = 3L, cellId = 103L, mcc = "219", mnc = "01", technology = "LTE", signalStrength = -77, timestamp = now - 40_000, areaCode = 100, registered = true),
            CellEntity.observation(id = 4L, cellId = 101L, mcc = "219", mnc = "01", technology = "LTE", signalStrength = -78, timestamp = now - 10_000, areaCode = 100, registered = true)
        )

        val findings = detector.evaluateCellHistory(cells)
        val thrashFinding = findings.find { it.type == CellAnomalyType.RAPID_HANDOVER_THRASHING }
        assertNotNull("Expected handover thrashing finding", thrashFinding)
        assertEquals(CellAnomalyRiskLevel.HIGH_ANOMALY, thrashFinding?.riskLevel)
    }

    @Test
    fun testUnexpectedCountryShift_triggersHighAnomaly() {
        val now = System.currentTimeMillis()
        val cells = listOf(
            CellEntity.observation(id = 1L, cellId = 501L, mcc = "219", mnc = "01", technology = "LTE", signalStrength = -80, timestamp = now - 300_000, areaCode = 10, registered = true),
            CellEntity.observation(id = 2L, cellId = 502L, mcc = "220", mnc = "01", technology = "LTE", signalStrength = -82, timestamp = now, areaCode = 10, registered = true)
        )

        val findings = detector.evaluateCellHistory(cells)
        val countryFinding = findings.find { it.type == CellAnomalyType.UNEXPECTED_COUNTRY_SHIFT }
        assertNotNull("Expected country shift finding", countryFinding)
        assertEquals(CellAnomalyRiskLevel.HIGH_ANOMALY, countryFinding?.riskLevel)
    }

    @Test
    fun testAudit_triggersCallbackAndEscalatesCurrentRiskLevel() {
        val now = System.currentTimeMillis()
        val rogueCells = listOf(
            CellEntity.observation(
                id = 1L,
                cellId = 9999L,
                mcc = "219",
                mnc = "01",
                technology = "GSM",
                signalStrength = -65,
                timestamp = now,
                areaCode = 7777,
                registered = true,
                isCipheringEncrypted = false,
                cipheringAlgorithm = "A5/0"
            )
        )

        detector.audit(rogueCells)

        assertEquals(CellAnomalyRiskLevel.CRITICAL_ANOMALY, detector.currentRiskLevel.value)
        assertEquals(1, detector.recentFindings.value.size)
        assertEquals(1, triggeredFindings.size)
        assertEquals(CellAnomalyType.UNENCRYPTED_OR_NULL_CIPHER, triggeredFindings.first().type)
    }
}
