package com.example.persistence

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room database entity representing a captured cellular telemetry observation
 * (CellID, MCC, MNC, radio technology, signal strength, and observation timestamp).
 */
@Entity(
    tableName = "cell_entities",
    indices = [
        Index(value = ["cell_id"]),
        Index(value = ["technology"]),
        Index(value = ["timestamp"])
    ]
)
data class CellEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "cell_id")
    val cellId: Long?,
    @ColumnInfo(name = "mcc")
    val mcc: String?,
    @ColumnInfo(name = "mnc")
    val mnc: String?,
    @ColumnInfo(name = "technology")
    val technology: String,
    @ColumnInfo(name = "signal_strength")
    val signalStrength: Int?,
    @ColumnInfo(name = "timestamp")
    val timestamp: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "area_code")
    val areaCode: Int? = null,
    @ColumnInfo(name = "pci")
    val pci: Int? = null,
    @ColumnInfo(name = "registered")
    val registered: Boolean = false,
    @ColumnInfo(name = "captured_at")
    val capturedAt: String = ""
)
