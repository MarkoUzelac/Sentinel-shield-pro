package com.example.persistence

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Room DAO supporting full CRUD operations and reactive Flow queries for [CellEntity]
 * in `com.example.persistence`.
 */
@Dao
interface CellDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: CellEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<CellEntity>)

    @Query("SELECT * FROM cell_entities ORDER BY timestamp DESC LIMIT :limit")
    fun observeLatest(limit: Int = 200): Flow<List<CellEntity>>

    @Query("SELECT * FROM cell_entities WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<CellEntity?>

    @Query("SELECT * FROM cell_entities WHERE cell_id = :cellId ORDER BY timestamp DESC LIMIT :limit")
    fun observeByCellId(cellId: Long, limit: Int = 50): Flow<List<CellEntity>>

    @Query("SELECT * FROM cell_entities WHERE technology = :technology ORDER BY timestamp DESC LIMIT :limit")
    fun observeByTechnology(technology: String, limit: Int = 100): Flow<List<CellEntity>>

    @Query("SELECT COUNT(*) FROM cell_entities")
    fun observeCount(): Flow<Int>

    @Update
    suspend fun update(entity: CellEntity): Int

    @Delete
    suspend fun delete(entity: CellEntity): Int

    @Query("DELETE FROM cell_entities WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM cell_entities WHERE timestamp < :cutoffTimestampMs")
    suspend fun deleteOlderThan(cutoffTimestampMs: Long): Int

    @Query("DELETE FROM cell_entities")
    suspend fun clearAll()
}
