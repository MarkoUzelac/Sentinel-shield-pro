package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notification_logs",
    indices = [
        Index(value = ["timestampMs"]),
        Index(value = ["category"])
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
    val capturedAt: String
)
