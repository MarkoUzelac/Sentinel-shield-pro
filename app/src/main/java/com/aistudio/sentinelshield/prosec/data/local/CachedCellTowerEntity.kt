package com.aistudio.sentinelshield.prosec.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Cached cell tower lookup entry from OpenCellID or verified registry.
 * Stores explicit coordinates, range uncertainty, sample count, confidence, and attribution.
 */
@Entity(
    tableName = "cached_cell_towers",
    indices = [
        Index(value = ["mcc", "mnc", "areaCode", "cellId"]),
        Index(value = ["fetchedAtMs"])
    ]
)
data class CachedCellTowerEntity(
    @PrimaryKey
    val cellKey: String,
    val mcc: String,
    val mnc: String,
    val areaCode: Int,
    val cellId: Long,
    val technology: String,
    val latitude: Double?,
    val longitude: Double?,
    val rangeMeters: Float?,
    val samplesCount: Int?,
    val confidence: String,
    val attribution: String,
    val fetchedAtMs: Long = System.currentTimeMillis()
)
