package com.uzylabs.sentinelshield.prosec.telemetry

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import android.telephony.CellIdentityGsm
import android.telephony.CellIdentityLte
import android.telephony.CellIdentityNr
import android.telephony.CellIdentityWcdma
import android.telephony.CellInfo
import android.telephony.CellInfoCdma
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoTdscdma
import android.telephony.CellInfoWcdma
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.uzylabs.sentinelshield.prosec.model.CellEvidence
import com.uzylabs.sentinelshield.prosec.model.CellularSnapshot
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.SubscriptionEvidence
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Snapshot of runtime prerequisites required for native [TelephonyManager] and [CellInfo] access.
 */
data class TelephonyAccessReadiness(
    val hasTelephonyHardware: Boolean,
    val hasLocationPermissionForCellInfo: Boolean,
    val hasPhoneStatePermission: Boolean,
    val isLocationServicesEnabled: Boolean,
    val hasTelephonyService: Boolean
) {
    val canReadCellInfo: Boolean
        get() = hasTelephonyHardware && hasLocationPermissionForCellInfo && hasTelephonyService

    val canRequestActiveModemScan: Boolean
        get() = canReadCellInfo && isLocationServicesEnabled

    val blockingProvenance: String?
        get() = when {
            !hasTelephonyHardware -> CellInfoIngestionEngine.PROVENANCE_HARDWARE_UNSUPPORTED
            !hasLocationPermissionForCellInfo -> CellInfoIngestionEngine.PROVENANCE_MISSING_LOCATION
            !hasTelephonyService -> CellInfoIngestionEngine.PROVENANCE_SERVICE_UNAVAILABLE
            !isLocationServicesEnabled -> CellInfoIngestionEngine.PROVENANCE_LOCATION_DISABLED
            else -> null
        }
}

/**
 * Native Android [TelephonyManager] & [CellInfo] ingestion engine with strict runtime permission
 * gating, monotonic elapsed-realtime freshness tracking, multi-SIM deduplication, and explicit
 * provenance tracking.
 *
 * Strictly zero mocked or synthetic cells are produced under any condition.
 */
class CellInfoIngestionEngine(
    private val context: Context,
    private val subscriptionManager: SubscriptionIngestionManager = SubscriptionIngestionManager(context)
) {

    fun evaluateReadiness(sdkInt: Int = Build.VERSION.SDK_INT): TelephonyAccessReadiness {
        val tm = context.getSystemService(TelephonyManager::class.java)
        return TelephonyAccessReadiness(
            hasTelephonyHardware = subscriptionManager.hasTelephonyHardware(context.packageManager, sdkInt),
            hasLocationPermissionForCellInfo = hasLocationPermissionForCellInfo(sdkInt),
            hasPhoneStatePermission = subscriptionManager.hasPhoneStatePermission(),
            isLocationServicesEnabled = isLocationServicesEnabled(),
            hasTelephonyService = tm != null
        )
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

    fun isLocationServicesEnabled(): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return try {
            LocationManagerCompat.isLocationEnabled(lm)
        } catch (_: RuntimeException) {
            false
        }
    }

    /**
     * Collects a point-in-time [CellularSnapshot] across all active SIM subscriptions (when
     * `READ_PHONE_STATE` is granted) and the default [TelephonyManager].
     */
    fun ingestCurrentSnapshot(): CellularSnapshot {
        val capturedAt = formatUtcTimestamp(System.currentTimeMillis())
        val nowElapsedRealtimeMs = SystemClock.elapsedRealtime()
        val readiness = evaluateReadiness()

        if (!readiness.hasTelephonyHardware) {
            return unavailableSnapshot(capturedAt, PROVENANCE_HARDWARE_UNSUPPORTED)
        }
        if (!readiness.hasLocationPermissionForCellInfo) {
            return unavailableSnapshot(capturedAt, PROVENANCE_MISSING_LOCATION)
        }
        val tm = context.getSystemService(TelephonyManager::class.java)
            ?: return unavailableSnapshot(capturedAt, PROVENANCE_SERVICE_UNAVAILABLE, "Android TelephonyManager")

        val subscriptionResult = if (readiness.hasPhoneStatePermission) {
            subscriptionManager.readActiveSubscriptions()
        } else {
            SubscriptionReadResult.Unavailable(SubscriptionIngestionManager.PROVENANCE_MISSING_PHONE_STATE)
        }
        val subscriptions = (subscriptionResult as? SubscriptionReadResult.Available)?.subscriptions.orEmpty()

        val taggedRawCells = mutableListOf<Pair<Int?, CellInfo>>()
        var encounteredSecurityException = false
        var encounteredUnsupported = false
        var encounteredRuntimeError = false
        var anySubscriptionReadSucceeded = false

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
                encounteredSecurityException -> PROVENANCE_SECURITY_EXCEPTION
                encounteredUnsupported -> PROVENANCE_HARDWARE_UNSUPPORTED
                encounteredRuntimeError -> PROVENANCE_READ_ERROR
                else -> PROVENANCE_READ_ERROR
            }
            return unavailableSnapshot(
                capturedAt = capturedAt,
                provenance = errorProvenance,
                subscriptions = subscriptions
            )
        }

        val snapshot = buildSnapshotFromTaggedCellInfos(
            taggedRawCellInfos = taggedRawCells,
            subscriptions = subscriptions,
            source = SOURCE_DEFAULT,
            capturedAt = capturedAt,
            nowElapsedRealtimeMs = nowElapsedRealtimeMs
        )

        if (snapshot.cells.isEmpty() && !readiness.isLocationServicesEnabled) {
            return snapshot.copy(provenance = PROVENANCE_LOCATION_DISABLED)
        }

        return snapshot
    }

    fun buildSnapshotFromTaggedCellInfos(
        taggedRawCellInfos: List<Pair<Int?, CellInfo>>,
        subscriptions: List<SubscriptionEvidence> = emptyList(),
        source: String = SOURCE_DEFAULT,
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
            ttlMillis = DEFAULT_CELL_TTL_MS
        )
        val activeSubCount = cells.mapNotNull { it.subscriptionId }.distinct().size
        val provenance = when {
            cells.isEmpty() -> PROVENANCE_NO_CELLS_IN_RANGE
            activeSubCount > 1 -> PROVENANCE_OBSERVED_MULTISIM
            else -> PROVENANCE_OBSERVED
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

    fun deduplicateCells(cells: List<CellEvidence>): List<CellEvidence> {
        if (cells.size <= 1) return cells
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

    fun mapCellInfo(info: CellInfo, subscriptionId: Int? = null): CellEvidence {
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
        val sig = info.cellSignalStrength as? android.telephony.CellSignalStrengthNr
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
            channelNumber = id.uarfcn.takeUnless { it == CELL_UNAVAILABLE },
            timestampElapsedRealtimeMs = timestampElapsedRealtimeMs(info),
            subscriptionId = subscriptionId
        )
    }

    private fun mapGsmCell(info: CellInfoGsm, subscriptionId: Int? = null): CellEvidence {
        val id = info.cellIdentity
        val sig = info.cellSignalStrength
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
            channelNumber = id.arfcn.takeUnless { it == CELL_UNAVAILABLE },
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
            @Suppress("DEPRECATION")
            info.timeStamp
        }
        return cellTimestampToElapsedRealtimeMillis(raw, Build.VERSION.SDK_INT)
    }

    private fun mcc(id: CellIdentityLte): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mccString
        else @Suppress("DEPRECATION") id.mcc.takeUnless { it == CELL_UNAVAILABLE }?.toString()

    private fun mnc(id: CellIdentityLte): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mncString
        else @Suppress("DEPRECATION") id.mnc.takeUnless { it == CELL_UNAVAILABLE }?.toString()

    private fun mcc(id: CellIdentityWcdma): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mccString
        else @Suppress("DEPRECATION") id.mcc.takeUnless { it == CELL_UNAVAILABLE }?.toString()

    private fun mnc(id: CellIdentityWcdma): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mncString
        else @Suppress("DEPRECATION") id.mnc.takeUnless { it == CELL_UNAVAILABLE }?.toString()

    private fun mcc(id: CellIdentityGsm): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mccString
        else @Suppress("DEPRECATION") id.mcc.takeUnless { it == CELL_UNAVAILABLE }?.toString()

    private fun mnc(id: CellIdentityGsm): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mncString
        else @Suppress("DEPRECATION") id.mnc.takeUnless { it == CELL_UNAVAILABLE }?.toString()

    private fun unavailableSnapshot(
        capturedAt: String,
        provenance: String,
        source: String = SOURCE_DEFAULT,
        subscriptions: List<SubscriptionEvidence> = emptyList()
    ): CellularSnapshot = CellularSnapshot(
        source = source,
        capturedAt = capturedAt,
        status = EvidenceStatus.UNAVAILABLE,
        provenance = provenance,
        freshnessMs = null,
        subscriptions = subscriptions,
        cells = emptyList()
    )

    companion object {
        const val SOURCE_DEFAULT = "Android TelephonyManager/SubscriptionManager"
        const val DEFAULT_CELL_TTL_MS = 300_000L
        private const val CELL_UNAVAILABLE = Int.MAX_VALUE

        const val PROVENANCE_HARDWARE_UNSUPPORTED = "telephony_hardware_unsupported"
        const val PROVENANCE_MISSING_LOCATION = "runtime_permission_missing_location"
        const val PROVENANCE_LOCATION_DISABLED = "location_services_disabled"
        const val PROVENANCE_SERVICE_UNAVAILABLE = "telephony_service_unavailable"
        const val PROVENANCE_SECURITY_EXCEPTION = "telephony_security_exception"
        const val PROVENANCE_READ_ERROR = "telephony_read_error"
        const val PROVENANCE_NO_CELLS_IN_RANGE = "no_cells_in_range"
        const val PROVENANCE_OBSERVED = "device_observed_cell_info"
        const val PROVENANCE_OBSERVED_MULTISIM = "device_observed_cell_info_multisim"

        @RequiresApi(Build.VERSION_CODES.Q)
        fun mapCellInfoUpdateErrorProvenance(errorCode: Int): String = when (errorCode) {
            TelephonyManager.CellInfoCallback.ERROR_TIMEOUT -> "cell_info_update_timeout"
            TelephonyManager.CellInfoCallback.ERROR_MODEM_ERROR -> "cell_info_update_modem_error"
            else -> "cell_info_update_error_$errorCode"
        }

        fun formatUtcTimestamp(millis: Long): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            return sdf.format(Date(millis))
        }
    }
}
