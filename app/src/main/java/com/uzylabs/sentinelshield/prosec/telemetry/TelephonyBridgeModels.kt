package com.uzylabs.sentinelshield.prosec.telemetry

import android.os.Build
import com.uzylabs.sentinelshield.prosec.model.CellEvidence
import com.uzylabs.sentinelshield.prosec.model.CellularSnapshot
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.SubscriptionEvidence
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

const val TELEPHONY_BRIDGE_SCHEMA_VERSION = 1

/**
 * Immutable provenance metadata attached to every [TelephonyObservationEnvelope]
 * transferred across the [SecureTelephonyBridge].
 */
data class TelephonyProvenance(
    val sourceApi: String,
    val collectorNode: String,
    val sdkInt: Int,
    val capturedAtUtc: String,
    val elapsedRealtimeMs: Long,
    val hasTelephonyHardware: Boolean,
    val hasLocationPermission: Boolean,
    val hasPhoneStatePermission: Boolean,
    val isLocationServicesEnabled: Boolean,
    val provenanceCode: String,
    val status: EvidenceStatus
)

/**
 * Strictly typed wire DTO for an active SIM/eSIM subscription observation.
 */
data class SubscriptionObservation(
    val subscriptionId: Int,
    val simSlotIndex: Int,
    val carrierName: String?,
    val displayName: String?,
    val countryIso: String?,
    val isNetworkRoaming: Boolean,
    val mcc: String?,
    val mnc: String?,
    val isEmbedded: Boolean,
    val provenance: String
) {
    fun toSubscriptionEvidence(): SubscriptionEvidence = SubscriptionEvidence(
        subscriptionId = subscriptionId,
        simSlotIndex = simSlotIndex,
        carrierName = carrierName,
        displayName = displayName,
        countryIso = countryIso,
        isNetworkRoaming = isNetworkRoaming,
        mcc = mcc,
        mnc = mnc,
        isEmbedded = isEmbedded,
        provenance = provenance
    )

    companion object {
        fun fromEvidence(evidence: SubscriptionEvidence): SubscriptionObservation = SubscriptionObservation(
            subscriptionId = evidence.subscriptionId,
            simSlotIndex = evidence.simSlotIndex,
            carrierName = evidence.carrierName,
            displayName = evidence.displayName,
            countryIso = evidence.countryIso,
            isNetworkRoaming = evidence.isNetworkRoaming,
            mcc = evidence.mcc,
            mnc = evidence.mnc,
            isEmbedded = evidence.isEmbedded,
            provenance = evidence.provenance
        )
    }
}

/**
 * Strictly typed wire DTO for a single device-observed [android.telephony.CellInfo] record.
 * Contains zero fabricated defaults; unavailable modem fields are explicitly null.
 */
data class CellObservation(
    val technology: String,
    val registered: Boolean,
    val mcc: String?,
    val mnc: String?,
    val cellId: Long?,
    val areaCode: Int?,
    val pci: Int?,
    val signalDbm: Int?,
    val signalLevel: Int?,
    val rsrp: Int?,
    val rsrq: Int?,
    val sinr: Int?,
    val rssi: Int?,
    val channelNumber: Int?,
    val bandwidthKhz: Int?,
    val hardwareBands: List<Int>,
    val timestampElapsedRealtimeMs: Long?,
    val subscriptionId: Int?
) {
    fun toCellEvidence(): CellEvidence = CellEvidence(
        technology = technology,
        registered = registered,
        mcc = mcc,
        mnc = mnc,
        cellId = cellId,
        areaCode = areaCode,
        pci = pci,
        signalDbm = signalDbm,
        signalLevel = signalLevel,
        rsrp = rsrp,
        rsrq = rsrq,
        sinr = sinr,
        rssi = rssi,
        channelNumber = channelNumber,
        bandwidthKhz = bandwidthKhz,
        hardwareBands = hardwareBands,
        timestampElapsedRealtimeMs = timestampElapsedRealtimeMs,
        subscriptionId = subscriptionId
    )

    companion object {
        fun fromEvidence(evidence: CellEvidence): CellObservation = CellObservation(
            technology = evidence.technology,
            registered = evidence.registered,
            mcc = evidence.mcc,
            mnc = evidence.mnc,
            cellId = evidence.cellId,
            areaCode = evidence.areaCode,
            pci = evidence.pci,
            signalDbm = evidence.signalDbm,
            signalLevel = evidence.signalLevel,
            rsrp = evidence.rsrp,
            rsrq = evidence.rsrq,
            sinr = evidence.sinr,
            rssi = evidence.rssi,
            channelNumber = evidence.channelNumber,
            bandwidthKhz = evidence.bandwidthKhz,
            hardwareBands = evidence.hardwareBands,
            timestampElapsedRealtimeMs = evidence.timestampElapsedRealtimeMs,
            subscriptionId = evidence.subscriptionId
        )
    }
}

/**
 * Integrity-sealed, typed observation envelope transferring actual Android cellular telemetry
 * alongside full provenance metadata and a SHA-256 digest of its canonical payload.
 */
data class TelephonyObservationEnvelope(
    val schemaVersion: Int = TELEPHONY_BRIDGE_SCHEMA_VERSION,
    val envelopeId: String,
    val sequenceNumber: Long,
    val provenance: TelephonyProvenance,
    val subscriptions: List<SubscriptionObservation>,
    val observations: List<CellObservation>,
    val payloadSha256: String
) {
    fun toCellularSnapshot(): CellularSnapshot = CellularSnapshot(
        source = provenance.sourceApi,
        capturedAt = provenance.capturedAtUtc,
        status = provenance.status,
        provenance = provenance.provenanceCode,
        freshnessMs = if (observations.isEmpty()) {
            null
        } else {
            val freshest = observations.mapNotNull { it.timestampElapsedRealtimeMs }.maxOrNull()
            freshest?.let { (provenance.elapsedRealtimeMs - it).coerceAtLeast(0L) }
        },
        subscriptions = subscriptions.map { it.toSubscriptionEvidence() },
        cells = observations.map { it.toCellEvidence() }
    )

    fun toCanonicalPayloadJson(): String = TelephonyBridgeCodec.canonicalPayloadJson(
        schemaVersion = schemaVersion,
        envelopeId = envelopeId,
        sequenceNumber = sequenceNumber,
        provenance = provenance,
        subscriptions = subscriptions,
        observations = observations
    )

    fun toWireJson(): String = JSONObject()
        .put("schemaVersion", schemaVersion)
        .put("envelopeId", envelopeId)
        .put("sequenceNumber", sequenceNumber)
        .put("payloadSha256", payloadSha256)
        .put("payload", JSONObject(toCanonicalPayloadJson()))
        .toString()

    fun verifyIntegrity(): Boolean {
        val expectedBytes = TelephonyBridgeCodec.sha256Hex(toCanonicalPayloadJson()).toByteArray(Charsets.UTF_8)
        val actualBytes = payloadSha256.lowercase().toByteArray(Charsets.UTF_8)
        return expectedBytes.size == 64 && MessageDigest.isEqual(expectedBytes, actualBytes)
    }
}

sealed class BridgeDecodeResult {
    data class Verified(val envelope: TelephonyObservationEnvelope) : BridgeDecodeResult()
    data class Rejected(val reason: String) : BridgeDecodeResult()
}

/**
 * Deterministic canonical JSON codec and constant-time SHA-256 verifier for
 * [TelephonyObservationEnvelope] payloads.
 */
object TelephonyBridgeCodec {

    const val MAX_WIRE_BYTES = 256 * 1024

    fun createEnvelope(
        snapshot: CellularSnapshot,
        readiness: TelephonyAccessReadiness,
        sequenceNumber: Long,
        collectorNode: String,
        elapsedRealtimeMs: Long,
        sdkInt: Int = Build.VERSION.SDK_INT,
        envelopeId: String = UUID.randomUUID().toString()
    ): TelephonyObservationEnvelope {
        val provenance = TelephonyProvenance(
            sourceApi = snapshot.source,
            collectorNode = collectorNode,
            sdkInt = sdkInt,
            capturedAtUtc = snapshot.capturedAt,
            elapsedRealtimeMs = elapsedRealtimeMs,
            hasTelephonyHardware = readiness.hasTelephonyHardware,
            hasLocationPermission = readiness.hasLocationPermissionForCellInfo,
            hasPhoneStatePermission = readiness.hasPhoneStatePermission,
            isLocationServicesEnabled = readiness.isLocationServicesEnabled,
            provenanceCode = snapshot.provenance,
            status = snapshot.status
        )
        val subs = snapshot.subscriptions.map { SubscriptionObservation.fromEvidence(it) }
        val obs = snapshot.cells.map { CellObservation.fromEvidence(it) }
        val canonical = canonicalPayloadJson(
            schemaVersion = TELEPHONY_BRIDGE_SCHEMA_VERSION,
            envelopeId = envelopeId,
            sequenceNumber = sequenceNumber,
            provenance = provenance,
            subscriptions = subs,
            observations = obs
        )
        return TelephonyObservationEnvelope(
            schemaVersion = TELEPHONY_BRIDGE_SCHEMA_VERSION,
            envelopeId = envelopeId,
            sequenceNumber = sequenceNumber,
            provenance = provenance,
            subscriptions = subs,
            observations = obs,
            payloadSha256 = sha256Hex(canonical)
        )
    }

    fun canonicalPayloadJson(
        schemaVersion: Int,
        envelopeId: String,
        sequenceNumber: Long,
        provenance: TelephonyProvenance,
        subscriptions: List<SubscriptionObservation>,
        observations: List<CellObservation>
    ): String {
        val provObj = JSONObject()
            .put("sourceApi", provenance.sourceApi)
            .put("collectorNode", provenance.collectorNode)
            .put("sdkInt", provenance.sdkInt)
            .put("capturedAtUtc", provenance.capturedAtUtc)
            .put("elapsedRealtimeMs", provenance.elapsedRealtimeMs)
            .put("hasTelephonyHardware", provenance.hasTelephonyHardware)
            .put("hasLocationPermission", provenance.hasLocationPermission)
            .put("hasPhoneStatePermission", provenance.hasPhoneStatePermission)
            .put("isLocationServicesEnabled", provenance.isLocationServicesEnabled)
            .put("provenanceCode", provenance.provenanceCode)
            .put("status", provenance.status.name)

        val subsArr = JSONArray()
        subscriptions.forEach { sub ->
            subsArr.put(
                JSONObject()
                    .put("subscriptionId", sub.subscriptionId)
                    .put("simSlotIndex", sub.simSlotIndex)
                    .put("carrierName", sub.carrierName ?: JSONObject.NULL)
                    .put("displayName", sub.displayName ?: JSONObject.NULL)
                    .put("countryIso", sub.countryIso ?: JSONObject.NULL)
                    .put("isNetworkRoaming", sub.isNetworkRoaming)
                    .put("mcc", sub.mcc ?: JSONObject.NULL)
                    .put("mnc", sub.mnc ?: JSONObject.NULL)
                    .put("isEmbedded", sub.isEmbedded)
                    .put("provenance", sub.provenance)
            )
        }

        val obsArr = JSONArray()
        observations.forEach { cell ->
            val bandsArr = JSONArray()
            cell.hardwareBands.forEach { bandsArr.put(it) }
            obsArr.put(
                JSONObject()
                    .put("technology", cell.technology)
                    .put("registered", cell.registered)
                    .put("mcc", cell.mcc ?: JSONObject.NULL)
                    .put("mnc", cell.mnc ?: JSONObject.NULL)
                    .put("cellId", cell.cellId ?: JSONObject.NULL)
                    .put("areaCode", cell.areaCode ?: JSONObject.NULL)
                    .put("pci", cell.pci ?: JSONObject.NULL)
                    .put("signalDbm", cell.signalDbm ?: JSONObject.NULL)
                    .put("signalLevel", cell.signalLevel ?: JSONObject.NULL)
                    .put("rsrp", cell.rsrp ?: JSONObject.NULL)
                    .put("rsrq", cell.rsrq ?: JSONObject.NULL)
                    .put("sinr", cell.sinr ?: JSONObject.NULL)
                    .put("rssi", cell.rssi ?: JSONObject.NULL)
                    .put("channelNumber", cell.channelNumber ?: JSONObject.NULL)
                    .put("bandwidthKhz", cell.bandwidthKhz ?: JSONObject.NULL)
                    .put("hardwareBands", bandsArr)
                    .put("timestampElapsedRealtimeMs", cell.timestampElapsedRealtimeMs ?: JSONObject.NULL)
                    .put("subscriptionId", cell.subscriptionId ?: JSONObject.NULL)
            )
        }

        return JSONObject()
            .put("schemaVersion", schemaVersion)
            .put("envelopeId", envelopeId)
            .put("sequenceNumber", sequenceNumber)
            .put("provenance", provObj)
            .put("subscriptions", subsArr)
            .put("observations", obsArr)
            .toString()
    }

    fun decodeAndVerify(
        rawJson: String?,
        lastAcceptedSequence: Long = -1L,
        enforceMonotonicSequence: Boolean = false
    ): BridgeDecodeResult {
        if (rawJson.isNullOrBlank()) {
            return BridgeDecodeResult.Rejected("empty_payload")
        }
        if (rawJson.toByteArray(Charsets.UTF_8).size > MAX_WIRE_BYTES) {
            return BridgeDecodeResult.Rejected("payload_exceeds_max_size")
        }

        return try {
            val outer = JSONObject(rawJson)
            val schemaVersion = outer.getInt("schemaVersion")
            if (schemaVersion != TELEPHONY_BRIDGE_SCHEMA_VERSION) {
                return BridgeDecodeResult.Rejected("unsupported_schema_version_$schemaVersion")
            }

            val envelopeId = outer.getString("envelopeId")
            val sequenceNumber = outer.getLong("sequenceNumber")
            val payloadSha256 = outer.getString("payloadSha256").trim().lowercase()
            val payloadObj = outer.getJSONObject("payload")

            if (payloadSha256.length != 64 || !payloadSha256.all { it in '0'..'9' || it in 'a'..'f' }) {
                return BridgeDecodeResult.Rejected("invalid_digest_format")
            }

            val provObj = payloadObj.getJSONObject("provenance")
            val status = EvidenceStatus.valueOf(provObj.getString("status"))
            val provenance = TelephonyProvenance(
                sourceApi = provObj.getString("sourceApi"),
                collectorNode = provObj.getString("collectorNode"),
                sdkInt = provObj.getInt("sdkInt"),
                capturedAtUtc = provObj.getString("capturedAtUtc"),
                elapsedRealtimeMs = provObj.getLong("elapsedRealtimeMs"),
                hasTelephonyHardware = provObj.getBoolean("hasTelephonyHardware"),
                hasLocationPermission = provObj.getBoolean("hasLocationPermission"),
                hasPhoneStatePermission = provObj.getBoolean("hasPhoneStatePermission"),
                isLocationServicesEnabled = provObj.getBoolean("isLocationServicesEnabled"),
                provenanceCode = provObj.getString("provenanceCode"),
                status = status
            )

            val subsArr = payloadObj.getJSONArray("subscriptions")
            val subscriptions = buildList(subsArr.length()) {
                for (i in 0 until subsArr.length()) {
                    val obj = subsArr.getJSONObject(i)
                    add(
                        SubscriptionObservation(
                            subscriptionId = obj.getInt("subscriptionId"),
                            simSlotIndex = obj.getInt("simSlotIndex"),
                            carrierName = obj.optNullableString("carrierName"),
                            displayName = obj.optNullableString("displayName"),
                            countryIso = obj.optNullableString("countryIso"),
                            isNetworkRoaming = obj.getBoolean("isNetworkRoaming"),
                            mcc = obj.optNullableString("mcc"),
                            mnc = obj.optNullableString("mnc"),
                            isEmbedded = obj.getBoolean("isEmbedded"),
                            provenance = obj.getString("provenance")
                        )
                    )
                }
            }

            val obsArr = payloadObj.getJSONArray("observations")
            val observations = buildList(obsArr.length()) {
                for (i in 0 until obsArr.length()) {
                    val obj = obsArr.getJSONObject(i)
                    val bandsArr = obj.getJSONArray("hardwareBands")
                    val bands = buildList(bandsArr.length()) {
                        for (b in 0 until bandsArr.length()) {
                            add(bandsArr.getInt(b))
                        }
                    }
                    add(
                        CellObservation(
                            technology = obj.getString("technology"),
                            registered = obj.getBoolean("registered"),
                            mcc = obj.optNullableString("mcc"),
                            mnc = obj.optNullableString("mnc"),
                            cellId = obj.optNullableLong("cellId"),
                            areaCode = obj.optNullableInt("areaCode"),
                            pci = obj.optNullableInt("pci"),
                            signalDbm = obj.optNullableInt("signalDbm"),
                            signalLevel = obj.optNullableInt("signalLevel"),
                            rsrp = obj.optNullableInt("rsrp"),
                            rsrq = obj.optNullableInt("rsrq"),
                            sinr = obj.optNullableInt("sinr"),
                            rssi = obj.optNullableInt("rssi"),
                            channelNumber = obj.optNullableInt("channelNumber"),
                            bandwidthKhz = obj.optNullableInt("bandwidthKhz"),
                            hardwareBands = bands,
                            timestampElapsedRealtimeMs = obj.optNullableLong("timestampElapsedRealtimeMs"),
                            subscriptionId = obj.optNullableInt("subscriptionId")
                        )
                    )
                }
            }

            val payloadSeq = payloadObj.getLong("sequenceNumber")
            val payloadId = payloadObj.getString("envelopeId")
            val payloadSchema = payloadObj.getInt("schemaVersion")
            if (payloadSeq != sequenceNumber || payloadId != envelopeId || payloadSchema != schemaVersion) {
                return BridgeDecodeResult.Rejected("envelope_header_mismatch")
            }

            val envelope = TelephonyObservationEnvelope(
                schemaVersion = schemaVersion,
                envelopeId = envelopeId,
                sequenceNumber = sequenceNumber,
                provenance = provenance,
                subscriptions = subscriptions,
                observations = observations,
                payloadSha256 = payloadSha256
            )

            if (!envelope.verifyIntegrity()) {
                return BridgeDecodeResult.Rejected("sha256_integrity_mismatch")
            }

            if (enforceMonotonicSequence && sequenceNumber <= lastAcceptedSequence) {
                return BridgeDecodeResult.Rejected("replayed_or_stale_sequence_$sequenceNumber")
            }

            BridgeDecodeResult.Verified(envelope)
        } catch (e: Exception) {
            BridgeDecodeResult.Rejected("malformed_payload_${e.javaClass.simpleName}")
        }
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(digest.size * 2)
        for (byte in digest) {
            hex.append(String.format("%02x", byte))
        }
        return hex.toString()
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key)

    private fun JSONObject.optNullableInt(key: String): Int? =
        if (!has(key) || isNull(key)) null else optInt(key)

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (!has(key) || isNull(key)) null else optLong(key)
}
