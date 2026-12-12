package com.uzylabs.sentinelshield.prosec.telemetry

import com.uzylabs.sentinelshield.prosec.model.CellCoordinates
import com.uzylabs.sentinelshield.prosec.model.CellEvidence
import com.uzylabs.sentinelshield.prosec.model.TowerLocationConfidence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class TowerLookupOutcome(
    val coordinates: CellCoordinates?,
    val confidence: TowerLocationConfidence,
    val samplesCount: Int?,
    val statusDetail: String,
    val attribution: String = "Cell data © OpenCelliD (CC BY-SA 4.0)"
)

/**
 * Resolves verified geographic coordinates for cell towers via OpenCellID REST API v2.
 * Uses user-configured OpenCellID API key, enforces a 1-second rate limit,
 * classifies explicit TowerLocationConfidence, and never invents tower coordinates.
 */
class CellTowerResolver {

    private val rateMutex = Mutex()
    @Volatile
    private var lastRequestAtMs: Long = 0L

    companion object {
        private const val OPENCELLID_WORKER_URL =
            "https://sentinel-opencellid-api.nexora-global.workers.dev/v1/cell/lookup"

        fun classifyConfidence(samplesCount: Int?, rangeMeters: Float?): TowerLocationConfidence {
            if (samplesCount == null && rangeMeters == null) {
                return TowerLocationConfidence.UNKNOWN_LOCATION
            }
            val samples = samplesCount ?: 0
            val range = rangeMeters ?: Float.MAX_VALUE
            return if (samples >= 5 && range <= 3000f) {
                TowerLocationConfidence.VERIFIED_DATABASE_LOCATION
            } else {
                TowerLocationConfidence.DATABASE_LOCATION_LIMITED_CONFIDENCE
            }
        }
    }

    suspend fun resolveWithKey(
        cell: CellEvidence,
        apiKey: String
    ): TowerLookupOutcome = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext TowerLookupOutcome(
                coordinates = null,
                confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
                samplesCount = null,
                statusDetail = "API_KEY_NOT_CONFIGURED"
            )
        }

        val mcc = cell.mcc?.toIntOrNull() ?: return@withContext TowerLookupOutcome(
            coordinates = null,
            confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
            samplesCount = null,
            statusDetail = "MISSING_MCC"
        )
        val mnc = cell.mnc?.toIntOrNull() ?: return@withContext TowerLookupOutcome(
            coordinates = null,
            confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
            samplesCount = null,
            statusDetail = "MISSING_MNC"
        )
        val lac = cell.areaCode ?: return@withContext TowerLookupOutcome(
            coordinates = null,
            confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
            samplesCount = null,
            statusDetail = "MISSING_TAC_OR_LAC"
        )
        val cellId = cell.cellId ?: return@withContext TowerLookupOutcome(
            coordinates = null,
            confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
            samplesCount = null,
            statusDetail = "MISSING_CELL_ID"
        )

        val radioParam = when (cell.technology.uppercase()) {
            "NR" -> "&radio=NR"
            "LTE" -> "&radio=LTE"
            "WCDMA", "UMTS" -> "&radio=UMTS"
            "GSM" -> "&radio=GSM"
            else -> ""
        }

        // Enforce 1-second minimum spacing across OpenCellID HTTP requests
        rateMutex.withLock {
            val elapsed = System.currentTimeMillis() - lastRequestAtMs
            if (elapsed < 1000L) {
                kotlinx.coroutines.delay(1000L - elapsed)
            }
            lastRequestAtMs = System.currentTimeMillis()
        }

        val encodedKey = URLEncoder.encode(trimmedKey, "UTF-8")
        val queryUrl =
            "https://opencellid.org/cell/get?key=$encodedKey&mcc=$mcc&mnc=$mnc&lac=$lac&cellid=$cellId$radioParam&format=json"

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(queryUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "SentinelShield-PRO/1.0")
            }

            val code = conn.responseCode
            val body = if (code in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
            }

            if (code != 200 || body.isBlank()) {
                return@withContext TowerLookupOutcome(
                    coordinates = null,
                    confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
                    samplesCount = null,
                    statusDetail = "HTTP_$code"
                )
            }

            val json = JSONObject(body)
            if (json.has("error")) {
                return@withContext TowerLookupOutcome(
                    coordinates = null,
                    confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
                    samplesCount = null,
                    statusDetail = json.optString("error", "OPENCELLID_ERROR")
                )
            }

            if (json.has("lat") && json.has("lon")) {
                val lat = json.getDouble("lat")
                val lon = json.getDouble("lon")
                val range = json.optDouble("range", 1500.0).toFloat()
                val samples = if (json.has("samples")) json.optInt("samples") else null
                val confidence = classifyConfidence(samples, range)
                return@withContext TowerLookupOutcome(
                    coordinates = CellCoordinates(
                        latitude = lat,
                        longitude = lon,
                        accuracyMeters = range,
                        provenance = "opencellid_${confidence.name.lowercase()}",
                        source = "OpenCellID API"
                    ),
                    confidence = confidence,
                    samplesCount = samples,
                    statusDetail = "VERIFIED_HTTP_200"
                )
            }

            TowerLookupOutcome(
                coordinates = null,
                confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
                samplesCount = null,
                statusDetail = "CELL_NOT_IN_OPENCELLID"
            )
        } catch (e: Exception) {
            TowerLookupOutcome(
                coordinates = null,
                confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
                samplesCount = null,
                statusDetail = "NETWORK_ERROR: ${e.javaClass.simpleName}"
            )
        } finally {
            conn?.disconnect()
        }
    }


    /**
     * Resolves tower coordinates through the Cloudflare Worker. The OpenCellID API
     * credential remains server-side; the Firebase App Check token is sent only
     * in a request header and is never placed in the URL or logs.
     */
    suspend fun resolveViaWorker(
        cell: CellEvidence,
        appCheckToken: String
    ): TowerLookupOutcome = withContext(Dispatchers.IO) {
        val mcc = cell.mcc?.toIntOrNull() ?: return@withContext TowerLookupOutcome(
            coordinates = null,
            confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
            samplesCount = null,
            statusDetail = "MISSING_MCC"
        )
        val mnc = cell.mnc?.toIntOrNull() ?: return@withContext TowerLookupOutcome(
            coordinates = null,
            confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
            samplesCount = null,
            statusDetail = "MISSING_MNC"
        )
        val lac = cell.areaCode ?: return@withContext TowerLookupOutcome(
            coordinates = null,
            confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
            samplesCount = null,
            statusDetail = "MISSING_TAC_OR_LAC"
        )
        val cellId = cell.cellId ?: return@withContext TowerLookupOutcome(
            coordinates = null,
            confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
            samplesCount = null,
            statusDetail = "MISSING_CELL_ID"
        )

        val radio = when (cell.technology.uppercase()) {
            "NR" -> "NR"
            "LTE" -> "LTE"
            "WCDMA", "UMTS" -> "UMTS"
            "GSM" -> "GSM"
            "CDMA" -> "CDMA"
            else -> ""
        }
        val payload = JSONObject()
            .put("mcc", mcc)
            .put("mnc", mnc)
            .put("lac", lac)
            .put("cellid", cellId)
            .put("radio", radio)

        rateMutex.withLock {
            val elapsed = System.currentTimeMillis() - lastRequestAtMs
            if (elapsed < 1000L) {
                kotlinx.coroutines.delay(1000L - elapsed)
            }
            lastRequestAtMs = System.currentTimeMillis()
        }

        var connection: HttpURLConnection? = null
        try {
            connection = (URL(OPENCELLID_WORKER_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 8000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("X-Firebase-AppCheck", appCheckToken)
                setRequestProperty("User-Agent", "SentinelShield-PRO/1.0")
            }
            connection.outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }

            val code = connection.responseCode
            val responseBody = if (code in 200..299) {
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            }

            if (code != 200 || responseBody.isBlank()) {
                val upstreamError = runCatching { JSONObject(responseBody).optString("error") }.getOrDefault("")
                val status = when {
                    code == 401 -> "APP_CHECK_REJECTED"
                    code == 429 -> "OPENCELLID_RATE_LIMITED"
                    upstreamError == "APP_CHECK_VERIFICATION_UNAVAILABLE" -> "APP_CHECK_VERIFICATION_UNAVAILABLE"
                    upstreamError == "OPENCELLID_NOT_CONFIGURED" -> "BACKEND_NOT_CONFIGURED"
                    code == 503 -> "BACKEND_NOT_CONFIGURED"
                    else -> "HTTP_$code"
                }
                return@withContext TowerLookupOutcome(
                    coordinates = null,
                    confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
                    samplesCount = null,
                    statusDetail = status
                )
            }

            val json = JSONObject(responseBody)
            if (json.has("error")) {
                return@withContext TowerLookupOutcome(
                    coordinates = null,
                    confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
                    samplesCount = null,
                    statusDetail = json.optString("error", "CELL_NOT_IN_OPENCELLID")
                )
            }

            if (!json.has("lat") || !json.has("lon")) {
                return@withContext TowerLookupOutcome(
                    coordinates = null,
                    confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
                    samplesCount = null,
                    statusDetail = "CELL_NOT_IN_OPENCELLID"
                )
            }

            val latitude = json.getDouble("lat")
            val longitude = json.getDouble("lon")
            if (!latitude.isFinite() || latitude !in -90.0..90.0 ||
                !longitude.isFinite() || longitude !in -180.0..180.0
            ) {
                return@withContext TowerLookupOutcome(
                    coordinates = null,
                    confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
                    samplesCount = null,
                    statusDetail = "INVALID_COORDINATES"
                )
            }

            val range = json.optDouble("range", 1500.0).toFloat().takeIf { it.isFinite() && it >= 0f } ?: 1500f
            val samples = if (json.has("samples") && !json.isNull("samples")) json.optInt("samples") else null
            val confidence = classifyConfidence(samples, range)

            TowerLookupOutcome(
                coordinates = CellCoordinates(
                    latitude = latitude,
                    longitude = longitude,
                    accuracyMeters = range,
                    provenance = "opencellid_worker_${confidence.name.lowercase()}",
                    source = "OpenCellID API via Sentinel Worker"
                ),
                confidence = confidence,
                samplesCount = samples,
                statusDetail = "VERIFIED_HTTP_200"
            )
        } catch (e: Exception) {
            TowerLookupOutcome(
                coordinates = null,
                confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
                samplesCount = null,
                statusDetail = "NETWORK_ERROR: ${e.javaClass.simpleName}"
            )
        } finally {
            connection?.disconnect()
        }
    }


}
