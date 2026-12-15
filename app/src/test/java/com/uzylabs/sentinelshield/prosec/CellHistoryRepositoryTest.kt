package com.uzylabs.sentinelshield.prosec

import com.uzylabs.sentinelshield.prosec.data.local.CellDao
import com.uzylabs.sentinelshield.prosec.data.local.CellEntity as RoomCellEntity
import com.uzylabs.sentinelshield.prosec.data.local.CellHistoryRepository
import com.uzylabs.sentinelshield.prosec.model.CellCoordinates
import com.uzylabs.sentinelshield.prosec.model.CellEntity as DomainCellEntity
import com.uzylabs.sentinelshield.prosec.model.LocationVerificationStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class CellHistoryRepositoryTest {

    private class FakeCellDao : CellDao {
        private val records = MutableStateFlow<List<RoomCellEntity>>(emptyList())
        private var nextId = 1L

        override suspend fun insertCell(cell: RoomCellEntity): Long {
            val saved = cell.copy(id = nextId++)
            records.value = records.value + saved
            return saved.id
        }

        override suspend fun insertCells(cells: List<RoomCellEntity>) {
            val saved = cells.map { it.copy(id = nextId++) }
            records.value = records.value + saved
        }

        override fun observeRecentCells(limit: Int): Flow<List<RoomCellEntity>> =
            records.map { it.sortedByDescending { r -> r.timestampMs }.take(limit) }

        override suspend fun getRecentCellsSnapshot(limit: Int): List<RoomCellEntity> =
            records.value.sortedByDescending { r -> r.timestampMs }.take(limit)

        override fun observeHistoryForCell(cellKey: String, limit: Int): Flow<List<RoomCellEntity>> =
            records.map { it.filter { r -> r.cellKey == cellKey }.sortedByDescending { r -> r.timestampMs }.take(limit) }

        override fun observeCellsByTechnology(technology: String, limit: Int): Flow<List<RoomCellEntity>> =
            records.map { it.filter { r -> r.technology == technology }.sortedByDescending { r -> r.timestampMs }.take(limit) }

        override fun observeTotalCount(): Flow<Int> = records.map { it.size }

        override fun observeById(id: Long): Flow<RoomCellEntity?> =
            records.map { list -> list.find { it.id == id } }

        override fun observeByCellId(cellId: Long, limit: Int): Flow<List<RoomCellEntity>> =
            records.map { list -> list.filter { it.cellId == cellId }.take(limit) }

        override suspend fun update(entity: RoomCellEntity): Int {
            val exists = records.value.any { it.id == entity.id }
            if (exists) {
                records.value = records.value.map { if (it.id == entity.id) entity else it }
            }
            return if (exists) 1 else 0
        }

        override suspend fun delete(entity: RoomCellEntity): Int = deleteById(entity.id)

        override suspend fun deleteById(id: Long): Int {
            val before = records.value.size
            records.value = records.value.filterNot { it.id == id }
            return before - records.value.size
        }

        override suspend fun pruneOlderThan(cutoffTimestampMs: Long): Int {
            val before = records.value.size
            records.value = records.value.filter { it.timestampMs >= cutoffTimestampMs }
            return before - records.value.size
        }

        override suspend fun clearAll() {
            records.value = emptyList()
        }
    }

    @Test
    fun `recordSnapshot maps CellEntity fields and prunes records older than 7 days`() = runTest {
        val dao = FakeCellDao()
        val repo = CellHistoryRepository(dao)

        val oldTime = 1_000_000L
        dao.insertCell(
            RoomCellEntity(
                cellKey = "LTE_220_01_10_1",
                cellId = 1L,
                mcc = "220",
                mnc = "01",
                technology = "LTE",
                signalDbm = -95,
                provenance = "device_observed_cell_info",
                timestampMs = oldTime,
                capturedAt = "2026-11-01T00:00:00Z"
            )
        )

        val nowMs = oldTime + (8L * 24L * 60L * 60L * 1000L)
        val domainCell = DomainCellEntity(
            id = "NR_310_410_200_987654",
            cellId = 987654L,
            technology = "NR",
            registered = true,
            mcc = "310",
            mnc = "410",
            areaCode = 200,
            pci = 44,
            signalDbm = -82,
            coordinates = CellCoordinates(37.7749, -122.4194),
            locationVerificationStatus = LocationVerificationStatus.VERIFIED_EXTERNAL,
            lastObservationTimestamp = "2026-11-25T19:45:00Z",
            provenance = "device_observed_cell_info"
        )

        repo.recordSnapshot(listOf(domainCell), timestampMs = nowMs)

        val stored = repo.observeRecentTelemetry().first()
        assertEquals(1, stored.size)
        assertEquals(987654L, stored[0].cellId)
        assertEquals("310", stored[0].mcc)
        assertEquals("410", stored[0].mnc)
        assertEquals("NR", stored[0].technology)
        assertEquals(-82, stored[0].signalDbm)
        assertEquals(nowMs, stored[0].timestampMs)
    }
}
