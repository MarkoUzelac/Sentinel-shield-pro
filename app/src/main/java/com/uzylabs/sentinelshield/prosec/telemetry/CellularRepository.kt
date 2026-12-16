package com.uzylabs.sentinelshield.prosec.telemetry

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.telephony.*
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.uzylabs.sentinelshield.prosec.model.CellEvidence
import com.uzylabs.sentinelshield.prosec.model.CellularSnapshot
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.SubscriptionEvidence
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Production CellularRepository for Sentinel Shield PRO.
 * Replaces placeholders with robust, actual Android CellInfo API extraction
 * for LTE, 5G NR, WCDMA, GSM, TD-SCDMA, and CDMA.
 * Handles runtime permissions, multi-SIM subscriptions, and exception safety.
 */
class CellularRepository(private val context: Context) {

    fun getCellularSnapshot(): CellularSnapshot {
        val capturedAt = formatUtcTimestamp(System.currentTimeMillis())
        val nowElapsedRealtimeMs = SystemClock.elapsedRealtime()

        if (!hasTelephonyHardware()) {
            return CellularSnapshot(
                source = "Android TelephonyManager/SubscriptionManager",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "telephony_hardware_unsupported",
                freshnessMs = null,
                subscriptions = emptyList(),
                cells = emptyList()
            )
        }

        if (!hasLocationPermissionForCellInfo()) {
            return CellularSnapshot(
                source = "Android TelephonyManager/SubscriptionManager",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "runtime_permission_missing_location",
                freshnessMs = null,
                subscriptions = emptyList(),
                cells = emptyList()
            )
        }

        val tm = context.getSystemService(TelephonyManager::class.java)

        if (tm == null) {
            return CellularSnapshot(
                source = "Android TelephonyManager",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "telephony_service_unavailable",
                freshnessMs = null,
                subscriptions = emptyList(),
                cells = emptyList()
            )
        }

        // READ_PHONE_STATE is strictly optional for SIM/subscription metadata and must not block CellInfo.
        val subscriptions = if (hasPhoneStatePermission()) {
            getActiveSubscriptions()
        } else {
            emptyList()
        }

        val taggedRawCells = mutableListOf<Pair<Int?, CellInfo>>()
        var encounteredSecurityException = false
        var encounteredUnsupported = false
        var encounteredRuntimeError = false
        var anySubscriptionReadSucceeded = false

        // Multi-SIM extraction: poll every active subscription via TelephonyManager.createForSubscriptionId
        if (subscriptions.isNotEmpty()) {
            for (sub in subscriptions) {
                try {
                    val subTm = tm.createForSubscriptionId(sub.subscriptionId)
                    val subCells = subTm.allCellInfo.orEmpty()
                    anySubscriptionReadSucceeded = true
                    subCells.forEach { info -> taggedRawCells.add(sub.subscriptionId to info) }
                } catch (_: SecurityException) {
                    encounteredSecurityException = true
                } catch (_: UnsupportedOperationException) {
                    encounteredUnsupported = true
                } catch (_: RuntimeException) {
                    encounteredRuntimeError = true
                }
            }
        }

        // Also query default TelephonyManager (acts as primary fallback when READ_PHONE_STATE is absent or sub-scoped calls fail)
        try {
            val defaultCells = tm.allCellInfo.orEmpty()
            anySubscriptionReadSucceeded = true
            defaultCells.forEach { info -> taggedRawCells.add(null to info) }
        } catch (_: SecurityException) {
            encounteredSecurityException = true
        } catch (_: UnsupportedOperationException) {
            encounteredUnsupported = true
        } catch (_: RuntimeException) {
            encounteredRuntimeError = true
        }

        if (!anySubscriptionReadSucceeded && taggedRawCells.isEmpty()) {
            val errorProvenance = when {
                encounteredSecurityException -> "telephony_security_exception"
                encounteredUnsupported -> "telephony_hardware_unsupported"
                encounteredRuntimeError -> "telephony_read_error"
                else -> "telephony_read_error"
            }
            return CellularSnapshot(
                source = "Android TelephonyManager/SubscriptionManager",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = errorProvenance,
                freshnessMs = null,
                subscriptions = subscriptions,
                cells = emptyList()
            )
        }

        return buildSnapshotFromTaggedCellInfos(
            taggedRawCellInfos = taggedRawCells,
            subscriptions = subscriptions,
            source = "Android TelephonyManager/SubscriptionManager",
            capturedAt = capturedAt,
            nowElapsedRealtimeMs = nowElapsedRealtimeMs
        )
    }

    fun getActiveSubscriptions(): List<SubscriptionEvidence> {
        if (!hasTelephonyHardware() || !hasPhoneStatePermission()) return emptyList()
        val sm = context.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        return try {
            sm.activeSubscriptionInfoList.orEmpty().map { info ->
                SubscriptionEvidence(
                    subscriptionId = info.subscriptionId,
                    simSlotIndex = info.simSlotIndex,
                    carrierName = info.carrierName?.toString(),
                    displayName = info.displayName?.toString(),
                    countryIso = info.countryIso?.uppercase(),
                    isNetworkRoaming = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        try { sm.isNetworkRoaming(info.subscriptionId) } catch (_: Exception) { false }
                    } else false
                )
            }
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun buildSnapshotFromRawCellInfos(
        rawCellInfos: List<CellInfo>,
        subscriptions: List<SubscriptionEvidence> = getActiveSubscriptions(),
        source: String = "Android TelephonyManager",
        capturedAt: String = formatUtcTimestamp(System.currentTimeMillis()),
        nowElapsedRealtimeMs: Long = SystemClock.elapsedRealtime()
    ): CellularSnapshot = buildSnapshotFromTaggedCellInfos(
        taggedRawCellInfos = rawCellInfos.map { null to it },
        subscriptions = subscriptions,
        source = source,
        capturedAt = capturedAt,
        nowElapsedRealtimeMs = nowElapsedRealtimeMs
    )

    fun buildSnapshotFromTaggedCellInfos(
        taggedRawCellInfos: List<Pair<Int?, CellInfo>>,
        subscriptions: List<SubscriptionEvidence> = getActiveSubscriptions(),
        source: String = "Android TelephonyManager/SubscriptionManager",
        capturedAt: String = formatUtcTimestamp(System.currentTimeMillis()),
        nowElapsedRealtimeMs: Long = SystemClock.elapsedRealtime()
    ): CellularSnapshot {
        val mapped = taggedRawCellInfos.mapNotNull { (subId, info) ->
            try {
                mapCellInfo(info, subId)
            } catch (_: RuntimeException) {
                null
            }
        }
        val cells = deduplicateCells(mapped)
        val freshness = calculateCellFreshness(
            hasCells = cells.isNotEmpty(),
            nowElapsedRealtimeMs = nowElapsedRealtimeMs,
            timestampsElapsedRealtimeMs = cells.mapNotNull { it.timestampElapsedRealtimeMs },
            ttlMillis = 300_000L
        )
        val activeSubCount = cells.mapNotNull { it.subscriptionId }.distinct().size
        val provenance = when {
            cells.isEmpty() -> "no_cells_in_range"
            activeSubCount > 1 -> "device_observed_cell_info_multisim"
            else -> "device_observed_cell_info"
        }

        return CellularSnapshot(
            source = source,
            capturedAt = capturedAt,
            status = freshness.status,
            provenance = provenance,
            freshnessMs = freshness.ageMillis,
            subscriptions = subscriptions,
            cells = cells
        )
    }

    internal fun deduplicateCells(cells: List<CellEvidence>): List<CellEvidence> {
        if (cells.size <= 1) return cells

        // Process subscription-scoped observations before unscoped default-TelephonyManager observations
        // so default-TM echoes merge cleanly into subscription-tagged cells without duplicating towers.
        val ordered = cells.sortedBy { if (it.subscriptionId != null) 0 else 1 }
        val result = mutableListOf<CellEvidence>()

        for (candidate in ordered) {
            val matchIndex = result.indexOfFirst { existing ->
                samePhysicalCell(existing, candidate) &&
                    (candidate.subscriptionId == null ||
                        existing.subscriptionId == null ||
                        existing.subscriptionId == candidate.subscriptionId)
            }
            if (matchIndex >= 0) {
                result[matchIndex] = mergeCellPair(result[matchIndex], candidate)
            } else {
                result.add(candidate)
            }
        }
        return result
    }

    private fun samePhysicalCell(a: CellEvidence, b: CellEvidence): Boolean {
        if (a.technology != b.technology) return false
        if (a.mcc != null && b.mcc != null && a.mcc != b.mcc) return false
        if (a.mnc != null && b.mnc != null && a.mnc != b.mnc) return false
        if (a.cellId != null || b.cellId != null) {
            return a.cellId == b.cellId &&
                (a.areaCode == null || b.areaCode == null || a.areaCode == b.areaCode)
        }
        if (a.pci != null || b.pci != null) {
            return a.pci == b.pci &&
                (a.channelNumber == null || b.channelNumber == null || a.channelNumber == b.channelNumber)
        }
        return a.channelNumber != null && a.channelNumber == b.channelNumber && a.areaCode == b.areaCode
    }

    private fun mergeCellPair(primary: CellEvidence, incoming: CellEvidence): CellEvidence {
        val primaryTs = primary.timestampElapsedRealtimeMs ?: Long.MIN_VALUE
        val incomingTs = incoming.timestampElapsedRealtimeMs ?: Long.MIN_VALUE
        val newer = if (incomingTs > primaryTs) incoming else primary
        val older = if (newer === incoming) primary else incoming

        return newer.copy(
            registered = primary.registered || incoming.registered,
            subscriptionId = primary.subscriptionId ?: incoming.subscriptionId,
            mcc = newer.mcc ?: older.mcc,
            mnc = newer.mnc ?: older.mnc,
            cellId = newer.cellId ?: older.cellId,
            areaCode = newer.areaCode ?: older.areaCode,
            pci = newer.pci ?: older.pci,
            signalDbm = newer.signalDbm ?: older.signalDbm,
            signalLevel = newer.signalLevel ?: older.signalLevel,
            rsrp = newer.rsrp ?: older.rsrp,
            rsrq = newer.rsrq ?: older.rsrq,
            sinr = newer.sinr ?: older.sinr,
            rssi = newer.rssi ?: older.rssi,
            channelNumber = newer.channelNumber ?: older.channelNumber,
            bandwidthKhz = newer.bandwidthKhz ?: older.bandwidthKhz,
            hardwareBands = if (newer.hardwareBands.isNotEmpty()) newer.hardwareBands else older.hardwareBands,
            timestampElapsedRealtimeMs = maxOf(
                primary.timestampElapsedRealtimeMs ?: Long.MIN_VALUE,
                incoming.timestampElapsedRealtimeMs ?: Long.MIN_VALUE
            ).takeUnless { it == Long.MIN_VALUE },
            coordinates = newer.coordinates ?: older.coordinates
        )
    }

    @SuppressLint("InlinedApi") // FEATURE_TELEPHONY_RADIO_ACCESS is only read on API 33+ below.
    fun hasTelephonyHardware(
        packageManager: PackageManager = context.packageManager,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): Boolean = if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
        packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS)
    } else {
        packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    }

    fun hasLocationPermissionForCellInfo(sdkInt: Int = Build.VERSION.SDK_INT): Boolean {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (sdkInt >= Build.VERSION_CODES.Q) {
            return fineGranted
        }
        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fineGranted || coarseGranted
    }

    fun hasFineLocationPermission(): Boolean = hasLocationPermissionForCellInfo()

    fun hasPhoneStatePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    private fun mapCellInfo(info: CellInfo, subscriptionId: Int? = null): CellEvidence? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            when (info) {
                is CellInfoNr -> return mapNrCell(info, subscriptionId)
                is CellInfoTdscdma -> return mapTdscdmaCell(info, subscriptionId)
            }
        }

        return when (info) {
            is CellInfoLte -> mapLteCell(info, subscriptionId)
            is CellInfoWcdma -> mapWcdmaCell(info, subscriptionId)
            is CellInfoGsm -> mapGsmCell(info, subscriptionId)
            is CellInfoCdma -> mapCdmaCell(info, subscriptionId)
            else -> CellEvidence(
                technology = "UNKNOWN",
                registered = info.isRegistered,
                mcc = null,
                mnc = null,
                cellId = null,
                areaCode = null,
                pci = null,
                signalDbm = null,
                signalLevel = null,
                timestampElapsedRealtimeMs = timestampElapsedRealtimeMs(info),
                subscriptionId = subscriptionId
            )
        }
    }

    private fun mapLteCell(info: CellInfoLte, subscriptionId: Int? = null): CellEvidence {
        val id = info.cellIdentity
        val sig = info.cellSignalStrength

        val earfcn = id.earfcn.takeUnless { it == CELL_UNAVAILABLE }

        val bw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            id.bandwidth.takeUnless { it == CELL_UNAVAILABLE }
        } else null

        val hardwareBands = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                id.bands.toList().filter { it > 0 }
            } catch (_: Exception) {
                emptyList()
            }
        } else emptyList()

        val rsrp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            sig.rsrp.takeUnless { it == CellInfo.UNAVAILABLE }
        } else null

        val rsrq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            sig.rsrq.takeUnless { it == CellInfo.UNAVAILABLE }
        } else null

        val rssi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            sig.rssi.takeUnless { it == CellInfo.UNAVAILABLE }
        } else null

        val sinr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            sig.rssnr.takeUnless { it == CellInfo.UNAVAILABLE }
        } else null

        return CellEvidence(
            technology = "LTE",
            registered = info.isRegistered,
            mcc = mcc(id),
            mnc = mnc(id),
            cellId = id.ci.takeUnless { it == CELL_UNAVAILABLE }?.toLong(),
            areaCode = id.tac.takeUnless { it == CELL_UNAVAILABLE },
            pci = id.pci.takeUnless { it == CELL_UNAVAILABLE },
            signalDbm = sig.dbm.takeUnless { it == CELL_UNAVAILABLE },
            signalLevel = sig.level.takeUnless { it == 0 },
            rsrp = rsrp,
            rsrq = rsrq,
            sinr = sinr,
            rssi = rssi,
            channelNumber = earfcn,
            bandwidthKhz = bw,
            hardwareBands = hardwareBands,
            timestampElapsedRealtimeMs = timestampElapsedRealtimeMs(info),
            subscriptionId = subscriptionId
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun mapNrCell(info: CellInfoNr, subscriptionId: Int? = null): CellEvidence {
        val id = info.cellIdentity as? CellIdentityNr
        val sig = info.cellSignalStrength as? CellSignalStrengthNr

        val tac = id?.tac ?: CellInfo.UNAVAILABLE
        val nrarfcn = id?.nrarfcn ?: CellInfo.UNAVAILABLE
        val mappedFields = mapNrIdentityFields(tac, nrarfcn, CellInfo.UNAVAILABLE)
        val hardwareBands = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                id?.bands?.toList()?.filter { it > 0 }.orEmpty()
            } catch (_: Exception) {
                emptyList()
            }
        } else emptyList()

        return CellEvidence(
            technology = "NR",
            registered = info.isRegistered,
            mcc = id?.mccString,
            mnc = id?.mncString,
            cellId = id?.nci?.takeUnless { it == CellInfo.UNAVAILABLE_LONG },
            areaCode = mappedFields.areaCode,
            pci = id?.pci?.takeUnless { it == CellInfo.UNAVAILABLE },
            signalDbm = sig?.dbm?.takeUnless { it == CellInfo.UNAVAILABLE },
            signalLevel = sig?.level?.takeUnless { it == 0 },
            rsrp = sig?.ssRsrp?.takeUnless { it == CellInfo.UNAVAILABLE },
            rsrq = sig?.ssRsrq?.takeUnless { it == CellInfo.UNAVAILABLE },
            sinr = sig?.ssSinr?.takeUnless { it == CellInfo.UNAVAILABLE },
            channelNumber = mappedFields.channelNumber,
            hardwareBands = hardwareBands,
            timestampElapsedRealtimeMs = timestampElapsedRealtimeMs(info),
            subscriptionId = subscriptionId
        )
    }

    private fun mapWcdmaCell(info: CellInfoWcdma, subscriptionId: Int? = null): CellEvidence {
        val id = info.cellIdentity
        val sig = info.cellSignalStrength

        val uarfcn = id.uarfcn.takeUnless { it == CELL_UNAVAILABLE }

        return CellEvidence(
            technology = "WCDMA",
            registered = info.isRegistered,
            mcc = mcc(id),
            mnc = mnc(id),
            cellId = id.cid.takeUnless { it == CELL_UNAVAILABLE }?.toLong(),
            areaCode = id.lac.takeUnless { it == CELL_UNAVAILABLE },
            pci = id.psc.takeUnless { it == CELL_UNAVAILABLE },
            signalDbm = sig.dbm.takeUnless { it == CELL_UNAVAILABLE },
            signalLevel = sig.level.takeUnless { it == 0 },
            channelNumber = uarfcn,
            timestampElapsedRealtimeMs = timestampElapsedRealtimeMs(info),
            subscriptionId = subscriptionId
        )
    }

    private fun mapGsmCell(info: CellInfoGsm, subscriptionId: Int? = null): CellEvidence {
        val id = info.cellIdentity
        val sig = info.cellSignalStrength

        val arfcn = id.arfcn.takeUnless { it == CELL_UNAVAILABLE }
        val dbm = sig.dbm.takeUnless { it == CELL_UNAVAILABLE }
        val gsmRssi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            sig.rssi.takeUnless { it == CELL_UNAVAILABLE } ?: dbm
        } else {
            dbm
        }

        return CellEvidence(
            technology = "GSM",
            registered = info.isRegistered,
            mcc = mcc(id),
            mnc = mnc(id),
            cellId = id.cid.takeUnless { it == CELL_UNAVAILABLE }?.toLong(),
            areaCode = id.lac.takeUnless { it == CELL_UNAVAILABLE },
            pci = id.bsic.takeUnless { it == CELL_UNAVAILABLE },
            signalDbm = dbm,
            signalLevel = sig.level.takeUnless { it == 0 },
            rssi = gsmRssi,
            channelNumber = arfcn,
            timestampElapsedRealtimeMs = timestampElapsedRealtimeMs(info),
            subscriptionId = subscriptionId
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun mapTdscdmaCell(info: CellInfoTdscdma, subscriptionId: Int? = null): CellEvidence {
        val id = info.cellIdentity
        val sig = info.cellSignalStrength

        return CellEvidence(
            technology = "TD-SCDMA",
            registered = info.isRegistered,
            mcc = id.mccString,
            mnc = id.mncString,
            cellId = id.cid.takeUnless { it == CellInfo.UNAVAILABLE }?.toLong(),
            areaCode = id.lac.takeUnless { it == CellInfo.UNAVAILABLE },
            pci = id.cpid.takeUnless { it == CellInfo.UNAVAILABLE },
            signalDbm = sig.dbm.takeUnless { it == CellInfo.UNAVAILABLE },
            signalLevel = sig.level.takeUnless { it == 0 },
            timestampElapsedRealtimeMs = timestampElapsedRealtimeMs(info),
            subscriptionId = subscriptionId
        )
    }

    private fun mapCdmaCell(info: CellInfoCdma, subscriptionId: Int? = null): CellEvidence {
        val id = info.cellIdentity
        val sig = info.cellSignalStrength

        return CellEvidence(
            technology = "CDMA",
            registered = info.isRegistered,
            mcc = null,
            mnc = null,
            cellId = id.basestationId.takeUnless { it == CELL_UNAVAILABLE }?.toLong(),
            areaCode = id.networkId.takeUnless { it == CELL_UNAVAILABLE },
            pci = null,
            signalDbm = sig.dbm.takeUnless { it == CELL_UNAVAILABLE },
            signalLevel = sig.level.takeUnless { it == 0 },
            timestampElapsedRealtimeMs = timestampElapsedRealtimeMs(info),
            subscriptionId = subscriptionId
        )
    }

    private fun timestampElapsedRealtimeMs(info: CellInfo): Long? {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            info.timestampMillis
        } else {
            info.timeStamp
        }
        return cellTimestampToElapsedRealtimeMillis(raw, Build.VERSION.SDK_INT)
    }

    private fun mcc(id: CellIdentityLte): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mccString
        else id.mcc.takeUnless { it == CELL_UNAVAILABLE }?.toString()

    private fun mnc(id: CellIdentityLte): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mncString
        else id.mnc.takeUnless { it == CELL_UNAVAILABLE }?.toString()

    private fun mcc(id: CellIdentityWcdma): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mccString
        else id.mcc.takeUnless { it == CELL_UNAVAILABLE }?.toString()

    private fun mnc(id: CellIdentityWcdma): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mncString
        else id.mnc.takeUnless { it == CELL_UNAVAILABLE }?.toString()

    private fun mcc(id: CellIdentityGsm): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mccString
        else id.mcc.takeUnless { it == CELL_UNAVAILABLE }?.toString()

    private fun mnc(id: CellIdentityGsm): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mncString
        else id.mnc.takeUnless { it == CELL_UNAVAILABLE }?.toString()

    private fun formatUtcTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }

    private companion object {
        // Matches CellInfo.UNAVAILABLE (Int.MAX_VALUE) safely on API 24-28 without referencing Q+ field.
        private const val CELL_UNAVAILABLE = Int.MAX_VALUE
    }
}
