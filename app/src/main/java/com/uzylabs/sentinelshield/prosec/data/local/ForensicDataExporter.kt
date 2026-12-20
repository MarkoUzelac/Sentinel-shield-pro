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
    val cachedTowerCount: Int,
    val sha256File: File? = null,
    val fileSizeBytes: Long = 0L,
    val verified: Boolean = false
)

/**
 * Dedicated forensic CSV & JSON exporter with deterministic SHA-256 integrity hashing
 * and companion `.sha256` manifest files compatible with `sha256sum -c`.
 */
class ForensicDataExporter(private val context: Context) {

    private val exportManager = EvidenceExportManager(context)

    suspend fun exportCsv(
        telemetryLogs: List<CellEntity>,
        cachedTowers: List<CachedCellTowerEntity>
    ): ForensicExportArtifact = withContext(Dispatchers.IO) {
        val file = exportManager.exportForensicsToCsv(telemetryLogs, cachedTowers)
        buildVerifiedArtifact(
            file = file,
            format = "CSV",
            telemetryRecordCount = telemetryLogs.size,
            cachedTowerCount = cachedTowers.size
        )
    }

    suspend fun exportJson(
        telemetryLogs: List<CellEntity>,
        cachedTowers: List<CachedCellTowerEntity>
    ): ForensicExportArtifact = withContext(Dispatchers.IO) {
        val file = exportManager.exportForensicsToJson(telemetryLogs, cachedTowers)
        buildVerifiedArtifact(
            file = file,
            format = "JSON",
            telemetryRecordCount = telemetryLogs.size,
            cachedTowerCount = cachedTowers.size
        )
    }

    private fun buildVerifiedArtifact(
        file: File,
        format: String,
        telemetryRecordCount: Int,
        cachedTowerCount: Int
    ): ForensicExportArtifact {
        val digest = computeFileSha256(file)
        val sizeBytes = if (file.exists()) file.length() else 0L
        val manifestFile = File(file.parentFile, "${file.name}.sha256")
        manifestFile.writeText("$digest  ${file.name}\n", Charsets.UTF_8)
        val verified = file.exists() &&
            sizeBytes > 0L &&
            manifestFile.exists() &&
            computeFileSha256(file) == digest
        return ForensicExportArtifact(
            file = file,
            format = format,
            sha256Checksum = digest,
            telemetryRecordCount = telemetryRecordCount,
            cachedTowerCount = cachedTowerCount,
            sha256File = manifestFile,
            fileSizeBytes = sizeBytes,
            verified = verified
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
