package com.aistudio.sentinelshield.prosec.data.local

import com.aistudio.sentinelshield.prosec.model.CellEntity as DomainCellEntity
import kotlinx.coroutines.flow.Flow

/**
 * Repository abstracting Room CellDao persistence for background services and ViewModels.
 */
class CellHistoryRepository(private val cellDao: CellDao) {

    val totalRecordedCount: Flow<Int> = cellDao.observeTotalCount()

    fun observeRecentTelemetry(limit: Int = 200): Flow<List<CellEntity>> =
        cellDao.observeRecentCells(limit)

    fun observeCellHistory(cellKey: String, limit: Int = 50): Flow<List<CellEntity>> =
        cellDao.observeHistoryForCell(cellKey, limit)

    fun observeByTechnology(technology: String, limit: Int = 100): Flow<List<CellEntity>> =
        cellDao.observeCellsByTechnology(technology, limit)

    suspend fun insertEntity(entity: CellEntity): Long = cellDao.insertCell(entity)

    suspend fun recordSnapshot(
        domainCells: List<DomainCellEntity>,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        if (domainCells.isEmpty()) return

        val rows = domainCells.map { cell ->
            CellEntity(
                cellKey = cell.id,
                cellId = cell.cellId,
                mcc = cell.mcc,
                mnc = cell.mnc,
                areaCode = cell.areaCode,
                pci = cell.pci,
                technology = cell.technology,
                registered = cell.registered,
                signalDbm = cell.signalDbm,
                rsrp = cell.rsrp,
                rsrq = cell.rsrq,
                sinr = cell.sinr,
                channelNumber = cell.channelNumber,
                latitude = cell.coordinates?.latitude,
                longitude = cell.coordinates?.longitude,
                provenance = cell.provenance,
                timestampMs = timestampMs,
                capturedAt = cell.lastObservationTimestamp
            )
        }
        cellDao.insertCells(rows)

        // Retain a rolling 7-day window to protect device storage
        val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
        cellDao.pruneOlderThan(timestampMs - sevenDaysMs)
    }

    suspend fun clearHistory() {
        cellDao.clearAll()
    }
}
