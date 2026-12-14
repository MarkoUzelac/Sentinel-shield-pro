package com.uzylabs.sentinelshield.prosec.telemetry

import android.bluetooth.le.ScanRecord
import android.bluetooth.le.ScanResult
import android.os.Build
import java.nio.ByteBuffer
import java.util.Locale

data class ParsedBeaconMetadata(
    val category: String,
    val protocol: String? = null,
    val identifier: String? = null,
    val txPowerDbm: Int? = null
)

/**
 * Pure Kotlin parser for Bluetooth Low Energy (BLE) advertisement payloads and beacon identifiers.
 * Decodes iBeacon, Apple FindMy / Continuity, Eddystone (UID/URL/TLM), Tile, Samsung SmartTag,
 * Google Fast Pair, and Exposure Notification frames for security auditing.
 */
object BleBeaconParser {

    private const val MFG_APPLE = 0x004C
    private const val MFG_MICROSOFT = 0x0006
    private const val MFG_GOOGLE = 0x00E0

    private const val UUID_EDDYSTONE_PREFIX = "0000FEAA"
    private const val UUID_EXPOSURE_PREFIX = "0000FD6F"
    private const val UUID_TILE_PREFIX = "0000FEED"
    private const val UUID_SMARTTAG_PREFIX = "0000FD5A"
    private const val UUID_FAST_PAIR_PREFIX = "0000FE2C"
    private const val UUID_NEARBY_PREFIX = "0000FE9F"

    fun parse(
        result: ScanResult,
        deviceName: String?,
        serviceUuids: List<String>,
        manufacturerIds: List<Int>
    ): ParsedBeaconMetadata {
        val record = result.scanRecord
        val mfgMap = mutableMapOf<Int, ByteArray>()
        val rawMfg = record?.manufacturerSpecificData
        if (rawMfg != null) {
            for (i in 0 until rawMfg.size()) {
                mfgMap[rawMfg.keyAt(i)] = rawMfg.valueAt(i)
            }
        }

        val serviceDataMap = mutableMapOf<String, ByteArray>()
        record?.serviceData?.forEach { (parcelUuid, bytes) ->
            serviceDataMap[parcelUuid.uuid.toString().uppercase(Locale.US)] = bytes
        }

        val recordTxPower = record?.txPowerLevel?.takeUnless { it == Int.MIN_VALUE || it == 127 }
        val resultTxPower = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            result.txPower.takeUnless { it == ScanResult.TX_POWER_NOT_PRESENT || it == 127 }
        } else null

        return parseRaw(
            deviceName = deviceName,
            serviceUuids = serviceUuids,
            manufacturerIds = manufacturerIds,
            manufacturerData = mfgMap,
            serviceData = serviceDataMap,
            fallbackTxPowerDbm = resultTxPower ?: recordTxPower
        )
    }

    fun parseRaw(
        deviceName: String?,
        serviceUuids: List<String>,
        manufacturerIds: List<Int>,
        manufacturerData: Map<Int, ByteArray>,
        serviceData: Map<String, ByteArray>,
        fallbackTxPowerDbm: Int? = null
    ): ParsedBeaconMetadata {
        // 1. Apple Manufacturer Data (iBeacon / FindMy / Continuity)
        manufacturerData[MFG_APPLE]?.let { appleBytes ->
            parseApplePayload(appleBytes)?.let { parsed ->
                return parsed.copy(txPowerDbm = parsed.txPowerDbm ?: fallbackTxPowerDbm)
            }
        }

        // 2. Eddystone Service Data (0xFEAA)
        val eddystoneEntry = serviceData.entries.firstOrNull {
            it.key.startsWith(UUID_EDDYSTONE_PREFIX, ignoreCase = true)
        }
        if (eddystoneEntry != null) {
            parseEddystoneFrame(eddystoneEntry.value)?.let { parsed ->
                return parsed.copy(txPowerDbm = parsed.txPowerDbm ?: fallbackTxPowerDbm)
            }
        }

        // 3. Samsung SmartTag (0xFD5A)
        val smartTagData = serviceData.entries.firstOrNull {
            it.key.startsWith(UUID_SMARTTAG_PREFIX, ignoreCase = true)
        }?.value
        if (smartTagData != null || serviceUuids.any { it.contains("FD5A") }) {
            val tagHint = smartTagData?.take(8)?.toHexString() ?: "UUID=FD5A"
            return ParsedBeaconMetadata(
                category = "TRACKER_SMARTTAG",
                protocol = "Samsung SmartTag",
                identifier = "SmartTag:$tagHint",
                txPowerDbm = fallbackTxPowerDbm
            )
        }

        // 4. Tile Tracker (0xFEED)
        val tileData = serviceData.entries.firstOrNull {
            it.key.startsWith(UUID_TILE_PREFIX, ignoreCase = true)
        }?.value
        if (tileData != null || serviceUuids.any { it.contains("FEED") }) {
            val tileHint = tileData?.take(8)?.toHexString() ?: "UUID=FEED"
            return ParsedBeaconMetadata(
                category = "TRACKER_TILE",
                protocol = "Tile Tracker",
                identifier = "Tile:$tileHint",
                txPowerDbm = fallbackTxPowerDbm
            )
        }

        // 5. Exposure Notification (0xFD6F)
        val exposureData = serviceData.entries.firstOrNull {
            it.key.startsWith(UUID_EXPOSURE_PREFIX, ignoreCase = true)
        }?.value
        if (exposureData != null || serviceUuids.any { it.contains("FD6F") }) {
            val rpiHint = exposureData?.take(6)?.toHexString() ?: "UUID=FD6F"
            return ParsedBeaconMetadata(
                category = "EXPOSURE_BEACON",
                protocol = "Exposure Notification",
                identifier = "RPI:$rpiHint",
                txPowerDbm = fallbackTxPowerDbm
            )
        }

        // 6. Google Fast Pair (0xFE2C)
        val fastPairData = serviceData.entries.firstOrNull {
            it.key.startsWith(UUID_FAST_PAIR_PREFIX, ignoreCase = true)
        }?.value
        if (fastPairData != null || serviceUuids.any { it.contains("FE2C") }) {
            val modelId = if (fastPairData != null && fastPairData.size >= 3) {
                fastPairData.take(3).toHexString()
            } else "FE2C"
            return ParsedBeaconMetadata(
                category = "GOOGLE_FAST_PAIR",
                protocol = "Google Fast Pair",
                identifier = "Model:$modelId",
                txPowerDbm = fallbackTxPowerDbm
            )
        }

        // 7. Generic service / manufacturer classification
        val uuidJoined = serviceUuids.joinToString(",")
        val category = when {
            uuidJoined.contains("180D") -> "HEART_RATE"
            uuidJoined.contains("180F") -> "BATTERY_SERVICE"
            uuidJoined.contains("FEAA") || uuidJoined.contains("FE9F") -> "BEACON"
            manufacturerIds.contains(MFG_APPLE) -> "APPLE_BLE"
            manufacturerIds.contains(MFG_MICROSOFT) -> "MICROSOFT_BLE"
            manufacturerIds.contains(MFG_GOOGLE) -> "GOOGLE_BLE"
            !deviceName.isNullOrBlank() -> "NAMED_PERIPHERAL"
            else -> "UNCLASSIFIED"
        }

        val genericId = when {
            serviceUuids.isNotEmpty() -> "SVC:${serviceUuids.first().substring(0, minOf(8, serviceUuids.first().length))}"
            manufacturerIds.isNotEmpty() -> "MFG:0x${manufacturerIds.first().toString(16).uppercase(Locale.US)}"
            else -> null
        }

        return ParsedBeaconMetadata(
            category = category,
            protocol = if (uuidJoined.contains("FE9F")) "Google Nearby" else null,
            identifier = genericId,
            txPowerDbm = fallbackTxPowerDbm
        )
    }

    internal fun parseApplePayload(bytes: ByteArray): ParsedBeaconMetadata? {
        if (bytes.size < 2) return null
        val type = bytes[0].toInt() and 0xFF
        val length = bytes[1].toInt() and 0xFF

        // iBeacon: Type 0x02, Length 0x15 (21 bytes: 16 UUID + 2 Major + 2 Minor + 1 TxPower)
        if (type == 0x02 && length == 0x15 && bytes.size >= 23) {
            val buf = ByteBuffer.wrap(bytes, 2, 21)
            val msb = buf.long
            val lsb = buf.long
            val uuid = java.util.UUID(msb, lsb).toString().uppercase(Locale.US)
            val major = buf.short.toInt() and 0xFFFF
            val minor = buf.short.toInt() and 0xFFFF
            val txPower = buf.get().toInt() // signed int8
            return ParsedBeaconMetadata(
                category = "IBEACON",
                protocol = "iBeacon",
                identifier = "UUID:$uuid Maj:$major Min:$minor",
                txPowerDbm = txPower
            )
        }

        // Apple FindMy / Offline Finding (AirTag / Accessories)
        if (type == 0x12) {
            val statusByte = if (bytes.size >= 3) bytes[2].toInt() and 0xFF else 0
            val hintHex = bytes.drop(2).take(6).toByteArray().toHexString()
            return ParsedBeaconMetadata(
                category = "TRACKER_FINDMY",
                protocol = "Apple FindMy",
                identifier = "FindMy:0x${statusByte.toString(16).padStart(2, '0').uppercase(Locale.US)}:$hintHex",
                txPowerDbm = null
            )
        }

        if (type == 0x07) {
            return ParsedBeaconMetadata(
                category = "APPLE_BLE",
                protocol = "Apple Proximity Pairing",
                identifier = "Continuity:0x07",
                txPowerDbm = null
            )
        }

        if (type == 0x10) {
            return ParsedBeaconMetadata(
                category = "APPLE_BLE",
                protocol = "Apple Nearby Action",
                identifier = "Continuity:0x10",
                txPowerDbm = null
            )
        }

        return null
    }

    internal fun parseEddystoneFrame(bytes: ByteArray): ParsedBeaconMetadata? {
        if (bytes.isEmpty()) return null
        return when (bytes[0].toInt() and 0xFF) {
            // Eddystone-UID: [0]=0x00, [1]=txPower (at 0m), [2..11]=10B Namespace, [12..17]=6B Instance
            0x00 -> {
                if (bytes.size < 18) return ParsedBeaconMetadata("BEACON", "Eddystone-UID", null, null)
                val txPower = bytes[1].toInt()
                val namespace = bytes.copyOfRange(2, 12).toHexString()
                val instance = bytes.copyOfRange(12, 18).toHexString()
                ParsedBeaconMetadata(
                    category = "BEACON",
                    protocol = "Eddystone-UID",
                    identifier = "NS:$namespace Inst:$instance",
                    txPowerDbm = txPower
                )
            }
            // Eddystone-URL: [0]=0x10, [1]=txPower, [2]=scheme, [3..]=encoded URL
            0x10 -> {
                if (bytes.size < 4) return ParsedBeaconMetadata("BEACON", "Eddystone-URL", null, null)
                val txPower = bytes[1].toInt()
                val decoded = decodeEddystoneUrl(bytes)
                ParsedBeaconMetadata(
                    category = "BEACON",
                    protocol = "Eddystone-URL",
                    identifier = decoded,
                    txPowerDbm = txPower
                )
            }
            // Eddystone-TLM: [0]=0x20, [1]=version (0x00 unencrypted)
            0x20 -> {
                val version = if (bytes.size >= 2) bytes[1].toInt() and 0xFF else -1
                val id = if (version == 0x00 && bytes.size >= 6) {
                    val mv = ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[3].toInt() and 0xFF)
                    "TLM:${mv}mV"
                } else {
                    "TLM:v$version"
                }
                ParsedBeaconMetadata(
                    category = "BEACON",
                    protocol = "Eddystone-TLM",
                    identifier = id,
                    txPowerDbm = null
                )
            }
            else -> ParsedBeaconMetadata(
                category = "BEACON",
                protocol = "Eddystone",
                identifier = "Frame:0x${(bytes[0].toInt() and 0xFF).toString(16)}",
                txPowerDbm = null
            )
        }
    }

    private fun decodeEddystoneUrl(bytes: ByteArray): String {
        val scheme = when (bytes[2].toInt() and 0xFF) {
            0x00 -> "http://www."
            0x01 -> "https://www."
            0x02 -> "http://"
            0x03 -> "https://"
            else -> ""
        }
        val sb = StringBuilder(scheme)
        for (i in 3 until bytes.size) {
            val b = bytes[i].toInt() and 0xFF
            val expansion = when (b) {
                0x00 -> ".com/"
                0x01 -> ".org/"
                0x02 -> ".edu/"
                0x03 -> ".net/"
                0x04 -> ".info/"
                0x05 -> ".biz/"
                0x06 -> ".gov/"
                0x07 -> ".com"
                0x08 -> ".org"
                0x09 -> ".edu"
                0x0A -> ".net"
                0x0B -> ".info"
                0x0C -> ".biz"
                0x0D -> ".gov"
                in 32..126 -> b.toChar().toString()
                else -> ""
            }
            sb.append(expansion)
        }
        return sb.toString().take(120)
    }

    private fun ByteArray.toHexString(): String =
        joinToString("") { "%02X".format(it) }

    private fun List<Byte>.toHexString(): String =
        joinToString("") { "%02X".format(it) }
}
