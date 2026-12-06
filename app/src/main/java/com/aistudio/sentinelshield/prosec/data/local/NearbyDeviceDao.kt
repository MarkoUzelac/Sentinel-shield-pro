package com.aistudio.sentinelshield.prosec.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Room Data Access Object for logged nearby Bluetooth / BLE device observations.
 */
@Dao
interface NearbyDeviceDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDevice(device: NearbyDeviceEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDevices(devices: List<NearbyDeviceEntity>)

    @Query("SELECT * FROM nearby_devices ORDER BY timestamp_ms DESC LIMIT :limit")
    fun observeRecentDevices(limit: Int = 100): Flow<List<NearbyDeviceEntity>>

    @Query("SELECT * FROM nearby_devices WHERE address = :address ORDER BY timestamp_ms DESC LIMIT :limit")
    fun observeByAddress(address: String, limit: Int = 50): Flow<List<NearbyDeviceEntity>>

    @Query("SELECT * FROM nearby_devices ORDER BY timestamp_ms DESC LIMIT :limit")
    suspend fun getRecentDevices(limit: Int = 100): List<NearbyDeviceEntity>

    @Query("SELECT COUNT(*) FROM nearby_devices")
    fun observeCount(): Flow<Int>

    @Query("DELETE FROM nearby_devices WHERE timestamp_ms < :cutoffTimestampMs")
    suspend fun deleteOlderThan(cutoffTimestampMs: Long): Int

    @Query("DELETE FROM nearby_devices")
    suspend fun clearAll()
}
