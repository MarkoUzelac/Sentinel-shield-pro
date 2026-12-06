package com.aistudio.sentinelshield.prosec.data.local

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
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
