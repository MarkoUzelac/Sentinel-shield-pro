package com.aistudio.sentinelshield.prosec.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notification_logs",
    indices = [
        Index(value = ["timestampMs"]),
        Index(value = ["category"]),
        Index(value = ["isRead"])
    ]
)
data class NotificationLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val eventKey: String,
    val category: String,
    val severity: String,
    val title: String,
    val message: String,
    val targetScreen: String,
    val wasPostedToSystem: Boolean,
    val timestampMs: Long = System.currentTimeMillis(),
    val capturedAt: String,
    val isRead: Boolean = false,
    val sourceModule: String = "Sentinel Telemetry",
    val verificationStatus: String = "Suspicious Indicator — Not Confirmed Surveillance",
    val disclaimer: String = "An unusual event was detected. This indicator alone does not confirm active surveillance."
)
