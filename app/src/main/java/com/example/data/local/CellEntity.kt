package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room database entity for persisted cellular telemetry observations captured by
 * CellTelemetryService and CellTelemetryWorker.
 */
@Entity(
    tableName = "cell_telemetry",
    indices = [
        Index(value = ["cellKey"]),
        Index(value = ["timestampMs"]),
        Index(value = ["technology"])
    ]
)
data class CellEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val cellKey: String,
    val cellId: Long?,
    val mcc: String?,
    val mnc: String?,
    val areaCode: Int? = null,
    val pci: Int? = null,
    val technology: String,
    val registered: Boolean = false,
    val signalDbm: Int?,
    val rsrp: Int? = null,
    val rsrq: Int? = null,
    val sinr: Int? = null,
    val channelNumber: Int? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val provenance: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val capturedAt: String
)
