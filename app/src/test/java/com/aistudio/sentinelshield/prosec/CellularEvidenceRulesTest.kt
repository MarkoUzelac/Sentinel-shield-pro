package com.aistudio.sentinelshield.prosec

import com.aistudio.sentinelshield.prosec.model.EvidenceStatus
import com.aistudio.sentinelshield.prosec.telemetry.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CellularEvidenceRulesTest {

    @Test
    fun `API 29 nanosecond timestamps are converted to elapsed realtime milliseconds`() {
        assertEquals(1_500L, cellTimestampToElapsedRealtimeMillis(1_500_000_000L, 29))
    }

    @Test
    fun `API 30 millisecond timestamps are preserved`() {
        assertEquals(1_500L, cellTimestampToElapsedRealtimeMillis(1_500L, 30))
    }

    @Test
    fun `zero or negative timestamps are unavailable`() {
        assertNull(cellTimestampToElapsedRealtimeMillis(0L, 30))
        assertNull(cellTimestampToElapsedRealtimeMillis(-1L, 29))
    }

    @Test
    fun `freshness uses elapsed realtime rather than wall clock time`() {
        val result = calculateCellFreshness(
            hasCells = true,
            nowElapsedRealtimeMs = 1_000_000L,
            timestampsElapsedRealtimeMs = listOf(990_000L),
            ttlMillis = 300_000L
        )
        assertEquals(10_000L, result.ageMillis)
        assertEquals(EvidenceStatus.ACTIVE, result.status)
    }

    @Test
    fun `cell evidence older than TTL is stale`() {
        val result = calculateCellFreshness(
            hasCells = true,
            nowElapsedRealtimeMs = 1_000_000L,
            timestampsElapsedRealtimeMs = listOf(600_000L),
            ttlMillis = 300_000L
        )
        assertEquals(400_000L, result.ageMillis)
        assertEquals(EvidenceStatus.STALE, result.status)
    }

    @Test
    fun `cells without a usable timestamp are unverified`() {
        val result = calculateCellFreshness(
            hasCells = true,
            nowElapsedRealtimeMs = 1_000_000L,
            timestampsElapsedRealtimeMs = emptyList(),
            ttlMillis = 300_000L
        )
        assertNull(result.ageMillis)
        assertEquals(EvidenceStatus.ACTIVE_UNVERIFIED, result.status)
    }

    @Test
    fun `empty cell list is unavailable`() {
        val result = calculateCellFreshness(
            hasCells = false,
            nowElapsedRealtimeMs = 1_000_000L,
            timestampsElapsedRealtimeMs = emptyList(),
            ttlMillis = 300_000L
        )
        assertNull(result.ageMillis)
        assertEquals(EvidenceStatus.UNAVAILABLE, result.status)
    }

    @Test
    fun `NR TAC and NRARFCN are kept in separate fields`() {
        val result = mapNrIdentityFields(
            tac = 123_456,
            nrarfcn = 640_000,
            unavailableValue = Int.MAX_VALUE
        )
        assertEquals(123_456, result.areaCode)
        assertEquals(640_000, result.channelNumber)
    }

    @Test
    fun `unavailable NR identity values remain null`() {
        val result = mapNrIdentityFields(
            tac = Int.MAX_VALUE,
            nrarfcn = Int.MAX_VALUE,
            unavailableValue = Int.MAX_VALUE
        )
        assertNull(result.areaCode)
        assertNull(result.channelNumber)
    }

    @Test
    fun `LTE EARFCN frequency band description returns correct bands`() {
        assertEquals("Band 3 (1800 MHz)", getBandDescription("LTE", 1500))
        assertEquals("Band 7 (2600 MHz)", getBandDescription("LTE", 3000))
        assertEquals("Band 20 (800 MHz DD)", getBandDescription("LTE", 6300))
    }

    @Test
    fun `NR NRARFCN frequency band description returns correct bands`() {
        assertEquals("n78 (3500 MHz C-Band)", getBandDescription("NR", 640_000))
    }

    @Test
    fun `signal quality correctly classifies strong and weak dBm`() {
        assertEquals("EXCELLENT", evaluateSignalQuality("LTE", -75))
        assertEquals("GOOD", evaluateSignalQuality("LTE", -90))
        assertEquals("FAIR", evaluateSignalQuality("LTE", -100))
        assertEquals("POOR", evaluateSignalQuality("LTE", -115))
        assertEquals("CRITICAL_LOW", evaluateSignalQuality("LTE", -130))
    }
}
