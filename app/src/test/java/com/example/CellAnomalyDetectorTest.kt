package com.example

import com.example.persistence.CellEntity
import com.example.telemetry.CellAnomalyDetector
import com.example.telemetry.CellAnomalyRiskLevel
import com.example.telemetry.CellAnomalyType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CellAnomalyDetectorTest {

    private lateinit var detector: CellAnomalyDetector

    @Before
    fun setup() {
        detector = CellAnomalyDetector()
    }

    @Test
    fun testNormalCellSequence_returnsNormalRisk() {
        val now = System.currentTimeMillis()
        val cells = listOf(
            CellEntity(
                id = 1L,
                cellId = 1001L,
                mcc = "219",
                mnc = "01",
                technology = "LTE",
                signalStrength = -85,
                timestamp = now - 60_000,
                areaCode = 5001,
                registered = true
            ),
            CellEntity(
                id = 2L,
                cellId = 1001L,
                mcc = "219",
                mnc = "01",
                technology = "LTE",
                signalStrength = -87,
                timestamp = now,
                areaCode = 5001,
                registered = true
            )
        )

        val findings = detector.evaluateCellHistory(cells)
        assertTrue("Expected no critical anomalies in normal sequence", findings.none { it.riskLevel == CellAnomalyRiskLevel.CRITICAL_ANOMALY })
    }

    @Test
    fun testReservedTestMcc_isElevatedNotConfirmed() {
        val now = System.currentTimeMillis()
        val cells = listOf(
            CellEntity(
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
        assertTrue("Expected finding for reserved test MCC", testMccFinding != null)
        assertEquals(CellAnomalyRiskLevel.ELEVATED_RISK, testMccFinding?.riskLevel)
    }

    @Test
    fun testMcc901_sharedNetworkCodeIsNotFlaggedAsTestMcc() {
        val cell = CellEntity(
            id = 1L, cellId = 2003L, mcc = "901", mnc = "01",
            technology = "LTE", signalStrength = -78, timestamp = System.currentTimeMillis(),
            areaCode = 1234, registered = true
        )
        val findings = detector.evaluateCellHistory(listOf(cell))
        assertTrue(findings.none { it.type == CellAnomalyType.RESERVED_TEST_MCC_MNC })
    }

    @Test
    fun testSameCellIdAcrossDifferentNetworks_doesNotTriggerTacMutation() {
        val now = System.currentTimeMillis()
        val cells = listOf(
            CellEntity(id = 1L, cellId = 5555L, mcc = "219", mnc = "01",
                technology = "LTE", signalStrength = -80, timestamp = now - 120_000,
                areaCode = 1000, registered = true),
            CellEntity(id = 2L, cellId = 5555L, mcc = "310", mnc = "260",
                technology = "LTE", signalStrength = -72, timestamp = now - 10_000,
                areaCode = 9999, registered = true)
        )
        val findings = detector.evaluateCellHistory(cells)
        assertTrue(findings.none { it.type == CellAnomalyType.TAC_MUTATION_SAME_CELL })
    }

    @Test
    fun testTacMutationOnSameNetworkCell_isElevatedNotConfirmed() {
        val now = System.currentTimeMillis()
        val cells = listOf(
            CellEntity(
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
            CellEntity(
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
        assertTrue("Expected TAC mutation finding", tacFinding != null)
        assertEquals(CellAnomalyRiskLevel.ELEVATED_RISK, tacFinding?.riskLevel)
    }

    @Test
    fun testForced2gDowngradeAttack_triggersCriticalAnomaly() {
        val now = System.currentTimeMillis()
        val cells = listOf(
            CellEntity(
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
            CellEntity(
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
        assertTrue("Expected forced 2G downgrade finding", downgradeFinding != null)
        assertEquals(CellAnomalyRiskLevel.HIGH_ANOMALY, downgradeFinding?.riskLevel)
    }
}
