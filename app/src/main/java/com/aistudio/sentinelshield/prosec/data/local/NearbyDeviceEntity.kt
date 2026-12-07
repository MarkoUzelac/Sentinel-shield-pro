package com.aistudio.sentinelshield.prosec.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity representing an observed nearby Bluetooth / BLE device,
 * recording timestamped RF signal strength (RSSI), advertising metadata,
 * and hardware categorization.
 */
@Entity(
    tableName = "nearby_devices",
    indices = [
        Index(value = ["address"]),
        Index(value = ["timestamp_ms"])
    ]
)
data class NearbyDeviceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "address")
    val address: String,
    @ColumnInfo(name = "name")
    val name: String? = null,
    @ColumnInfo(name = "rssi")
    val rssi: Int? = null,
    @ColumnInfo(name = "timestamp_ms")
    val timestampMs: Long,
    @ColumnInfo(name = "captured_at")
    val capturedAt: String,
    @ColumnInfo(name = "device_type")
    val deviceType: String? = null,
    @ColumnInfo(name = "bond_state")
    val bondState: String? = null,
    @ColumnInfo(name = "category")
    val category: String? = null,
    @ColumnInfo(name = "is_randomized")
    val isRandomized: Boolean = false,
    @ColumnInfo(name = "service_uuids")
    val serviceUuids: String? = null
)
