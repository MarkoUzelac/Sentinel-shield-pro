package com.aistudio.sentinelshield.prosec.data

import android.content.Context
import com.aistudio.sentinelshield.prosec.data.local.CellDao
import com.aistudio.sentinelshield.prosec.data.local.CellEntity
import com.aistudio.sentinelshield.prosec.data.local.SentinelDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Repository over the single Room [CellDao] in `data.local`.
 * Exposes reactive telemetry streams and suspend writes for ViewModels and services.
 */
class CellRepository(private val cellDao: CellDao) {

    val latestTelemetry: Flow<List<CellEntity>> = cellDao.observeRecentCells()

    val totalCount: Flow<Int> = cellDao.observeTotalCount()

    fun observeLatest(limit: Int = 200): Flow<List<CellEntity>> =
        cellDao.observeRecentCells(limit)

    fun observeById(id: Long): Flow<CellEntity?> =
        cellDao.observeById(id)

    fun observeByCellId(cellId: Long, limit: Int = 50): Flow<List<CellEntity>> =
        cellDao.observeByCellId(cellId, limit)

    fun observeByTechnology(technology: String, limit: Int = 100): Flow<List<CellEntity>> =
        cellDao.observeCellsByTechnology(technology, limit)

    suspend fun insert(entity: CellEntity): Long = cellDao.insertCell(entity)

    suspend fun insertAll(entities: List<CellEntity>) {
        if (entities.isNotEmpty()) {
            cellDao.insertCells(entities)
        }
    }

    suspend fun update(entity: CellEntity): Int = cellDao.update(entity)

    suspend fun delete(entity: CellEntity): Int = cellDao.delete(entity)

    suspend fun deleteById(id: Long): Int = cellDao.deleteById(id)

    suspend fun pruneOlderThan(cutoffTimestampMs: Long): Int =
        cellDao.pruneOlderThan(cutoffTimestampMs)

    suspend fun clearAll() = cellDao.clearAll()

    companion object {
        fun fromDatabase(database: SentinelDatabase): CellRepository =
            CellRepository(database.cellDao())

        fun fromContext(context: Context): CellRepository =
            CellRepository(SentinelDatabase.getInstance(context).cellDao())
    }
}
