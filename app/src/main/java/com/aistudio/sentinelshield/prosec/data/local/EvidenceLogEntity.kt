package com.aistudio.sentinelshield.prosec.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Unified evidence persistence entity for all telemetry & security domains:
 * CELLULAR, GNSS, BLE, WIFI, SECURITY, NETWORK, VPN, PERMISSIONS.
 */
@Entity(
    tableName = "evidence_logs",
    indices = [
        Index(value = ["domain"]),
        Index(value = ["timestampMs"]),
        Index(value = ["verificationStatus"])
    ]
)
data class EvidenceLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val domain: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val capturedAt: String,
    val source: String,
    val measurement: String,
    val confidence: String,
    val verificationStatus: String,
    val details: String
)
