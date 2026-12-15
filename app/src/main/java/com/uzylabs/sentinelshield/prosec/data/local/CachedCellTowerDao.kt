package com.uzylabs.sentinelshield.prosec.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CachedCellTowerDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTower(tower: CachedCellTowerEntity)

    @Query("SELECT * FROM cached_cell_towers WHERE cellKey = :cellKey LIMIT 1")
    suspend fun findByCellKey(cellKey: String): CachedCellTowerEntity?

    @Query("SELECT * FROM cached_cell_towers WHERE latitude IS NOT NULL AND longitude IS NOT NULL ORDER BY fetchedAtMs DESC LIMIT :limit")
    fun observeVerifiedTowers(limit: Int = 200): Flow<List<CachedCellTowerEntity>>

    @Query("SELECT * FROM cached_cell_towers ORDER BY fetchedAtMs DESC LIMIT :limit")
    suspend fun getCachedTowersSnapshot(limit: Int = 500): List<CachedCellTowerEntity>

    @Query("SELECT COUNT(*) FROM cached_cell_towers WHERE latitude IS NOT NULL AND longitude IS NOT NULL")
    fun observeLocatedTowerCount(): Flow<Int>

    @Query("DELETE FROM cached_cell_towers")
    suspend fun clearAll()
}
