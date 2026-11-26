package com.example.data

import android.content.Context
import com.example.persistence.AppDatabase
import com.example.persistence.CellDao
import com.example.persistence.CellEntity
import kotlinx.coroutines.flow.Flow

/**
 * Repository abstracting [CellDao] to expose clean reactive [Flow] telemetry streams
 * and suspend persistence operations for ViewModels.
 */
class CellRepository(private val cellDao: CellDao) {

    val latestTelemetry: Flow<List<CellEntity>> = cellDao.observeLatest()

    val totalCount: Flow<Int> = cellDao.observeCount()

    fun observeLatest(limit: Int = 200): Flow<List<CellEntity>> =
        cellDao.observeLatest(limit)

    fun observeById(id: Long): Flow<CellEntity?> =
        cellDao.observeById(id)

    fun observeByCellId(cellId: Long, limit: Int = 50): Flow<List<CellEntity>> =
        cellDao.observeByCellId(cellId, limit)

    fun observeByTechnology(technology: String, limit: Int = 100): Flow<List<CellEntity>> =
        cellDao.observeByTechnology(technology, limit)

    suspend fun insert(entity: CellEntity): Long = cellDao.insert(entity)

    suspend fun insertAll(entities: List<CellEntity>) {
        if (entities.isNotEmpty()) {
            cellDao.insertAll(entities)
        }
    }

    suspend fun update(entity: CellEntity): Int = cellDao.update(entity)

    suspend fun delete(entity: CellEntity): Int = cellDao.delete(entity)

    suspend fun deleteById(id: Long): Int = cellDao.deleteById(id)

    suspend fun pruneOlderThan(cutoffTimestampMs: Long): Int =
        cellDao.deleteOlderThan(cutoffTimestampMs)

    suspend fun clearAll() = cellDao.clearAll()

    companion object {
        fun fromDatabase(database: AppDatabase): CellRepository =
            CellRepository(database.cellDao())

        fun fromContext(context: Context): CellRepository =
            CellRepository(AppDatabase.getInstance(context).cellDao())
    }
}
