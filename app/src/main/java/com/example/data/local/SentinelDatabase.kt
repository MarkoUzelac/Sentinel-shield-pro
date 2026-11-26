package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Thread-safe local Room database for Sentinel Shield PRO evidence, cell history,
 * OpenCellID tower cache, and security notification logs.
 */
@Database(
    entities = [
        CellEntity::class,
        com.example.persistence.CellEntity::class,
        EvidenceLogEntity::class,
        CachedCellTowerEntity::class,
        NotificationLogEntity::class,
        NearbyDeviceEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class SentinelDatabase : RoomDatabase() {

    abstract fun cellDao(): CellDao
    abstract fun persistenceCellDao(): com.example.persistence.CellDao
    abstract fun evidenceLogDao(): EvidenceLogDao
    abstract fun cachedCellTowerDao(): CachedCellTowerDao
    abstract fun notificationLogDao(): NotificationLogDao
    abstract fun nearbyDeviceDao(): NearbyDeviceDao

    companion object {
        @Volatile
        private var INSTANCE: SentinelDatabase? = null

        fun getInstance(context: Context): SentinelDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SentinelDatabase::class.java,
                    "sentinel_telemetry.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
