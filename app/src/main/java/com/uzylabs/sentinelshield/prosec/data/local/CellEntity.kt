package com.uzylabs.sentinelshield.prosec.data.local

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
    val capturedAt: String,
    val isCipheringEncrypted: Boolean = true,
    val cipheringAlgorithm: String? = null
) {
    /** Signal in dBm. Matches the field the telemetry UI and anomaly detector read. */
    val signalStrength: Int?
        get() = signalDbm ?: rsrp

    /** Observation time in epoch millis. */
    val timestamp: Long
        get() = timestampMs

    companion object {
        /**
         * Builds a [CellEntity] from the cellular fields previously stored in the removed
         * persistence table, so callers share this single Room entity.
         */
        fun observation(
            id: Long = 0L,
            cellId: Long?,
            mcc: String?,
            mnc: String?,
            technology: String,
            signalStrength: Int?,
            timestamp: Long = System.currentTimeMillis(),
            areaCode: Int? = null,
            pci: Int? = null,
            registered: Boolean = false,
            capturedAt: String = "",
            isCipheringEncrypted: Boolean = true,
            cipheringAlgorithm: String? = null
        ): CellEntity {
            val cellKey = listOf(
                mcc ?: "x",
                mnc ?: "x",
                cellId?.toString() ?: "x",
                technology
            ).joinToString(":")
            return CellEntity(
                id = id,
                cellKey = cellKey,
                cellId = cellId,
                mcc = mcc,
                mnc = mnc,
                areaCode = areaCode,
                pci = pci,
                technology = technology,
                registered = registered,
                signalDbm = signalStrength,
                provenance = "cell_telemetry",
                timestampMs = timestamp,
                capturedAt = capturedAt,
                isCipheringEncrypted = isCipheringEncrypted,
                cipheringAlgorithm = cipheringAlgorithm
            )
        }
    }
}
