package com.uzylabs.sentinelshield.prosec.data.local

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

data class ForensicExportArtifact(
    val file: File,
    val format: String,
    val sha256Checksum: String,
    val telemetryRecordCount: Int,
    val cachedTowerCount: Int
)

/**
 * Dedicated forensic CSV & JSON exporter with deterministic SHA-256 integrity hashing
 * for Sentinel Shield PRO Room telemetry snapshots and verified OpenCellID tower records.
 */
class ForensicDataExporter(private val context: Context) {

    private val exportManager = EvidenceExportManager(context)

    suspend fun exportCsv(
        telemetryLogs: List<CellEntity>,
        cachedTowers: List<CachedCellTowerEntity>
    ): ForensicExportArtifact = withContext(Dispatchers.IO) {
        val file = exportManager.exportForensicsToCsv(telemetryLogs, cachedTowers)
        val digest = computeFileSha256(file)
        ForensicExportArtifact(
            file = file,
            format = "CSV",
            sha256Checksum = digest,
            telemetryRecordCount = telemetryLogs.size,
            cachedTowerCount = cachedTowers.size
        )
    }

    suspend fun exportJson(
        telemetryLogs: List<CellEntity>,
        cachedTowers: List<CachedCellTowerEntity>
    ): ForensicExportArtifact = withContext(Dispatchers.IO) {
        val file = exportManager.exportForensicsToJson(telemetryLogs, cachedTowers)
        val digest = computeFileSha256(file)
        ForensicExportArtifact(
            file = file,
            format = "JSON",
            sha256Checksum = digest,
            telemetryRecordCount = telemetryLogs.size,
            cachedTowerCount = cachedTowers.size
        )
    }

    companion object {
        fun computeSha256(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun computeSha256(content: String): String =
            computeSha256(content.toByteArray(Charsets.UTF_8))

        fun computeFileSha256(file: File): String =
            computeSha256(file.readBytes())
    }
}
