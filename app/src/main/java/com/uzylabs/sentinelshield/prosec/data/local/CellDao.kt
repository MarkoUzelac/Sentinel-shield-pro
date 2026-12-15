package com.uzylabs.sentinelshield.prosec.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Room Data Access Object (DAO) for querying and persisting cellular telemetry history.
 */
@Dao
interface CellDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCell(cell: CellEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCells(cells: List<CellEntity>)

    @Query("SELECT * FROM cell_telemetry ORDER BY timestampMs DESC LIMIT :limit")
    fun observeRecentCells(limit: Int = 200): Flow<List<CellEntity>>

    @Query("SELECT * FROM cell_telemetry ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun getRecentCellsSnapshot(limit: Int = 1000): List<CellEntity>

    @Query("SELECT * FROM cell_telemetry WHERE cellKey = :cellKey ORDER BY timestampMs DESC LIMIT :limit")
    fun observeHistoryForCell(cellKey: String, limit: Int = 50): Flow<List<CellEntity>>

    @Query("SELECT * FROM cell_telemetry WHERE technology = :technology ORDER BY timestampMs DESC LIMIT :limit")
    fun observeCellsByTechnology(technology: String, limit: Int = 100): Flow<List<CellEntity>>

    @Query("SELECT COUNT(*) FROM cell_telemetry")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT * FROM cell_telemetry WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<CellEntity?>

    @Query("SELECT * FROM cell_telemetry WHERE cellId = :cellId ORDER BY timestampMs DESC LIMIT :limit")
    fun observeByCellId(cellId: Long, limit: Int = 50): Flow<List<CellEntity>>

    @Update
    suspend fun update(entity: CellEntity): Int

    @Delete
    suspend fun delete(entity: CellEntity): Int

    @Query("DELETE FROM cell_telemetry WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM cell_telemetry WHERE timestampMs < :cutoffTimestampMs")
    suspend fun pruneOlderThan(cutoffTimestampMs: Long): Int

    @Query("DELETE FROM cell_telemetry")
    suspend fun clearAll()
}
