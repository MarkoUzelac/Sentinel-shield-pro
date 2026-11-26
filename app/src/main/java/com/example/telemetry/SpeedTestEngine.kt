package com.example.telemetry

import com.example.model.SpeedTestEvidence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Authentic network throughput engine.
 * Performs actual data transfer over HTTP/HTTPS.
 * Never calculates upload speed from download speed or synthesizes measurements.
 */
class SpeedTestEngine {

    // Reliable public benchmark endpoints
    private val downloadUrl = "https://speed.cloudflare.com/__down?bytes=2097152" // 2 MB
    private val uploadUrl = "https://httpbin.org/post"
    private val pingUrl = "https://www.google.com/generate_204"

    suspend fun runSpeedTest(): SpeedTestEvidence = withContext(Dispatchers.IO) {
        val timestamp = formatUtcTimestamp(System.currentTimeMillis())

        // 1. Measure real latency
        val latencyStart = System.nanoTime()
        val latencyMs = try {
            val pingConn = URL(pingUrl).openConnection() as HttpURLConnection
            pingConn.connectTimeout = 4000
            pingConn.readTimeout = 4000
            pingConn.requestMethod = "GET"
            pingConn.responseCode
            val elapsed = (System.nanoTime() - latencyStart) / 1_000_000L
            pingConn.disconnect()
            elapsed
        } catch (_: Exception) {
            null
        }

        // 2. Measure actual download throughput
        var totalBytesRead = 0L
        var downloadDurationMs = 0L
        var downloadFailed = false
        var failureReason: String? = null

        val dlStart = System.nanoTime()
        try {
            val dlConn = URL(downloadUrl).openConnection() as HttpURLConnection
            dlConn.connectTimeout = 6000
            dlConn.readTimeout = 10000
            dlConn.useCaches = false
            dlConn.requestMethod = "GET"

            val stream: InputStream = dlConn.inputStream
            val buffer = ByteArray(8192)
            var bytesRead: Int
            while (stream.read(buffer).also { bytesRead = it } != -1) {
                totalBytesRead += bytesRead
                // Cap maximum duration to 10 seconds
                if ((System.nanoTime() - dlStart) > 10_000_000_000L) break
            }
            stream.close()
            dlConn.disconnect()
            downloadDurationMs = (System.nanoTime() - dlStart) / 1_000_000L
        } catch (e: Exception) {
            downloadFailed = true
            failureReason = e.localizedMessage ?: "Download transfer failed"
        }

        val downloadMbps = if (!downloadFailed && totalBytesRead > 0 && downloadDurationMs > 0) {
            val bits = totalBytesRead * 8.0
            val seconds = downloadDurationMs / 1000.0
            (bits / (seconds * 1_000_000.0)).let { Math.round(it * 100.0) / 100.0 }
        } else null

        // 3. Measure actual upload throughput (256 KB payload)
        var uploadDurationMs = 0L
        var uploadBytes = 0L
        var uploadFailed = false

        val ulStart = System.nanoTime()
        try {
            val payload = ByteArray(262144) { 0x5A } // 256 KB
            val ulConn = URL(uploadUrl).openConnection() as HttpURLConnection
            ulConn.doOutput = true
            ulConn.connectTimeout = 6000
            ulConn.readTimeout = 10000
            ulConn.requestMethod = "POST"
            ulConn.setRequestProperty("Content-Type", "application/octet-stream")
            ulConn.setFixedLengthStreamingMode(payload.size)

            val out: OutputStream = ulConn.outputStream
            out.write(payload)
            out.flush()
            out.close()

            ulConn.responseCode
            ulConn.disconnect()
            uploadDurationMs = (System.nanoTime() - ulStart) / 1_000_000L
            uploadBytes = payload.size.toLong()
        } catch (_: Exception) {
            uploadFailed = true
        }

        val uploadMbps = if (!uploadFailed && uploadBytes > 0 && uploadDurationMs > 0) {
            val bits = uploadBytes * 8.0
            val seconds = uploadDurationMs / 1000.0
            (bits / (seconds * 1_000_000.0)).let { Math.round(it * 100.0) / 100.0 }
        } else null

        if (downloadFailed && uploadFailed) {
            return@withContext SpeedTestEvidence(
                state = "FAILED",
                error = failureReason ?: "Network unreachable for transfer test",
                timestamp = timestamp
            )
        }

        SpeedTestEvidence(
            state = "COMPLETED",
            downloadMbps = downloadMbps,
            uploadMbps = uploadMbps,
            latencyMs = latencyMs,
            server = "Cloudflare Edge CDN / HTTPBin",
            timestamp = timestamp
        )
    }

    private fun formatUtcTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }
}
