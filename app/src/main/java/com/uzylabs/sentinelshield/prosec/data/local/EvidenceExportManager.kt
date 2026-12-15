package com.uzylabs.sentinelshield.prosec.data.local

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.uzylabs.sentinelshield.prosec.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Exports persisted Room telemetry and security evidence to CSV or multi-page PDF reports,
 * ready for FileProvider sharing without requiring legacy external storage permissions.
 */
class EvidenceExportManager(private val context: Context) {

    suspend fun exportToCsv(logs: List<EvidenceLogEntity>): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val stamp = fileTimestamp()
        val file = File(dir, "sentinel_evidence_$stamp.csv")
        file.bufferedWriter().use { writer ->
            writer.appendLine("id,domain,capturedAt,source,measurement,confidence,verificationStatus,details")
            logs.forEach { row ->
                writer.appendLine(
                    listOf(
                        row.id.toString(),
                        csvEscape(row.domain),
                        csvEscape(row.capturedAt),
                        csvEscape(row.source),
                        csvEscape(row.measurement),
                        csvEscape(row.confidence),
                        csvEscape(row.verificationStatus),
                        csvEscape(row.details)
                    ).joinToString(",")
                )
            }
        }
        file
    }

    suspend fun exportToPdf(logs: List<EvidenceLogEntity>): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "reports").apply { mkdirs() }
        val stamp = fileTimestamp()
        val file = File(dir, "sentinel_audit_report_$stamp.pdf")

        val pdf = PdfDocument()
        try {
            val pageWidth = 595
            val pageHeight = 842
            val margin = 36f
            val lineHeight = 14f

            val titlePaint = Paint().apply {
                color = Color.rgb(16, 26, 20)
                textSize = 16f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val subtitlePaint = Paint().apply {
                color = Color.DKGRAY
                textSize = 9.5f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            }
            val bodyPaint = Paint().apply {
                color = Color.BLACK
                textSize = 8.5f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            }
            val headerBgPaint = Paint().apply {
                color = Color.rgb(232, 245, 233)
            }

            var pageNumber = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var canvas: Canvas = page.canvas

            fun drawHeader(c: Canvas): Float {
                c.drawRect(margin, margin, pageWidth - margin, margin + 46f, headerBgPaint)
                c.drawText("SENTINEL SHIELD PRO // EVIDENCE AUDIT REPORT", margin + 10f, margin + 20f, titlePaint)
                c.drawText(
                    "Generated UTC: ${utcNow()}  |  Records: ${logs.size}  |  Page $pageNumber",
                    margin + 10f,
                    margin + 36f,
                    subtitlePaint
                )
                return margin + 64f
            }

            var y = drawHeader(canvas)

            if (logs.isEmpty()) {
                canvas.drawText("No persisted evidence records in local Room database.", margin, y, bodyPaint)
            } else {
                logs.take(500).forEach { entry ->
                    if (y > pageHeight - margin - 42f) {
                        pdf.finishPage(page)
                        pageNumber++
                        page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                        canvas = page.canvas
                        y = drawHeader(canvas)
                    }
                    val line1 = "[${entry.domain}] ${entry.capturedAt} · ${entry.verificationStatus} (${entry.confidence})"
                    val line2 = "  SRC: ${entry.source.take(75)} | VAL: ${entry.measurement.take(45)}"
                    val line3 = "  DTL: ${entry.details.take(92)}"
                    canvas.drawText(line1.take(95), margin, y, bodyPaint)
                    y += lineHeight
                    canvas.drawText(line2.take(95), margin, y, bodyPaint)
                    y += lineHeight
                    canvas.drawText(line3.take(95), margin, y, subtitlePaint)
                    y += lineHeight + 4f
                }
            }

            pdf.finishPage(page)
            FileOutputStream(file).use { out ->
                pdf.writeTo(out)
            }
        } finally {
            pdf.close()
        }
        file
    }

    suspend fun exportForensicsToJson(
        telemetryLogs: List<CellEntity>,
        cachedTowers: List<CachedCellTowerEntity>
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val stamp = fileTimestamp()
        val file = File(dir, "sentinel_forensics_$stamp.json")
        val root = org.json.JSONObject().apply {
            put("exportTimestamp", utcNow())
            put("appVersion", BuildConfig.VERSION_NAME)
            put("platform", "Android")
            put("telemetryRecordsCount", telemetryLogs.size)
            put("cachedTowersCount", cachedTowers.size)

            val telemetryArr = org.json.JSONArray()
            telemetryLogs.forEach { cell ->
                val obj = org.json.JSONObject().apply {
                    put("id", cell.id)
                    put("cellKey", cell.cellKey)
                    put("cellId", cell.cellId)
                    put("mcc", cell.mcc)
                    put("mnc", cell.mnc)
                    put("areaCode", cell.areaCode)
                    put("pci", cell.pci)
                    put("technology", cell.technology)
                    put("registered", cell.registered)
                    put("signalDbm", cell.signalDbm)
                    put("rsrp", cell.rsrp)
                    put("rsrq", cell.rsrq)
                    put("sinr", cell.sinr)
                    put("isCipheringEncrypted", cell.isCipheringEncrypted)
                    put("cipheringAlgorithm", cell.cipheringAlgorithm)
                    put("latitude", cell.latitude)
                    put("longitude", cell.longitude)
                    put("timestampMs", cell.timestampMs)
                    put("capturedAt", cell.capturedAt)
                }
                telemetryArr.put(obj)
            }
            put("cellularTelemetry", telemetryArr)

            val towersArr = org.json.JSONArray()
            cachedTowers.forEach { tower ->
                val obj = org.json.JSONObject().apply {
                    put("cellKey", tower.cellKey)
                    put("mcc", tower.mcc)
                    put("mnc", tower.mnc)
                    put("areaCode", tower.areaCode)
                    put("cellId", tower.cellId)
                    put("technology", tower.technology)
                    put("latitude", tower.latitude)
                    put("longitude", tower.longitude)
                    put("rangeMeters", tower.rangeMeters)
                    put("samplesCount", tower.samplesCount)
                    put("confidence", tower.confidence)
                    put("attribution", tower.attribution)
                    put("fetchedAtMs", tower.fetchedAtMs)
                }
                towersArr.put(obj)
            }
            put("openCellIdTowers", towersArr)
        }
        val preliminaryJson = root.toString(2)
        val sha256 = computeSha256(preliminaryJson)
        root.put("sha256Checksum", sha256)
        file.writeText(root.toString(2))
        file
    }

    suspend fun exportForensicsToCsv(
        telemetryLogs: List<CellEntity>,
        cachedTowers: List<CachedCellTowerEntity>
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val stamp = fileTimestamp()
        val file = File(dir, "sentinel_forensics_$stamp.csv")
        file.bufferedWriter().use { writer ->
            writer.appendLine("# SENTINEL SHIELD PRO // CELLULAR FORENSICS EXPORT")
            writer.appendLine("# ExportedAt: ${utcNow()}")
            writer.appendLine("# CellularTelemetryRecords: ${telemetryLogs.size} | OpenCellIdTowers: ${cachedTowers.size}")
            writer.appendLine("")
            writer.appendLine("# SECTION 1: OBSERVED CELLULAR TELEMETRY")
            writer.appendLine("id,cellKey,technology,registered,cellId,mcc,mnc,areaCode,pci,signalDbm,rsrp,rsrq,sinr,isCipheringEncrypted,cipheringAlgorithm,latitude,longitude,timestampMs,capturedAt")
            telemetryLogs.forEach { cell ->
                writer.appendLine(
                    listOf(
                        cell.id.toString(),
                        csvEscape(cell.cellKey),
                        csvEscape(cell.technology),
                        cell.registered.toString(),
                        cell.cellId?.toString() ?: "",
                        csvEscape(cell.mcc ?: ""),
                        csvEscape(cell.mnc ?: ""),
                        cell.areaCode?.toString() ?: "",
                        cell.pci?.toString() ?: "",
                        cell.signalDbm?.toString() ?: "",
                        cell.rsrp?.toString() ?: "",
                        cell.rsrq?.toString() ?: "",
                        cell.sinr?.toString() ?: "",
                        cell.isCipheringEncrypted.toString(),
                        csvEscape(cell.cipheringAlgorithm ?: "NONE"),
                        cell.latitude?.toString() ?: "",
                        cell.longitude?.toString() ?: "",
                        cell.timestampMs.toString(),
                        csvEscape(cell.capturedAt)
                    ).joinToString(",")
                )
            }
            writer.appendLine("")
            writer.appendLine("# SECTION 2: OPENCELLID VERIFIED BASE STATIONS")
            writer.appendLine("cellKey,technology,cellId,mcc,mnc,areaCode,latitude,longitude,rangeMeters,samplesCount,confidence,attribution,fetchedAtMs")
            cachedTowers.forEach { tower ->
                writer.appendLine(
                    listOf(
                        csvEscape(tower.cellKey),
                        csvEscape(tower.technology),
                        tower.cellId.toString(),
                        csvEscape(tower.mcc),
                        csvEscape(tower.mnc),
                        tower.areaCode.toString(),
                        tower.latitude?.toString() ?: "",
                        tower.longitude?.toString() ?: "",
                        tower.rangeMeters?.toString() ?: "",
                        tower.samplesCount?.toString() ?: "",
                        csvEscape(tower.confidence),
                        csvEscape(tower.attribution),
                        tower.fetchedAtMs.toString()
                    ).joinToString(",")
                )
            }
        }
        // The footer hashes the exact CSV payload before the checksum line is appended.
        val payload = file.readText(Charsets.UTF_8)
        val sha256 = computeSha256(payload)
        file.appendText("\n# SHA-256 (payload before this footer): $sha256\n", Charsets.UTF_8)
        file
    }

    private fun computeSha256(text: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(text.toByteArray(Charsets.UTF_8))
        return hash.joinToString("") { "%02x".format(it) }
    }

    fun buildShareIntent(file: File, mimeType: String, subject: String): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun csvEscape(raw: String): String {
        val sanitized = raw.replace("\r", " ").replace("\n", " ")
        val firstNonSpace = sanitized.trimStart().firstOrNull()
        val formulaSafe = if (firstNonSpace != null && firstNonSpace in charArrayOf('=', '+', '-', '@', '\t')) {
            "'$sanitized"
        } else {
            sanitized
        }
        val clean = formulaSafe.replace("\"", "\"\"")
        return "\"$clean\""
    }

    private fun fileTimestamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    private fun utcNow(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }
}
