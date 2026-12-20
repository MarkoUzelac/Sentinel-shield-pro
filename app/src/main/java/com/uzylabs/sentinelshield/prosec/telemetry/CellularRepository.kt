package com.uzylabs.sentinelshield.prosec.telemetry

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.telephony.CellInfo
import com.uzylabs.sentinelshield.prosec.model.CellEvidence
import com.uzylabs.sentinelshield.prosec.model.CellularSnapshot
import com.uzylabs.sentinelshield.prosec.model.SubscriptionEvidence

/**
 * Production CellularRepository for Sentinel Shield PRO.
 *
 * Delegates SIM/eSIM subscription access to [SubscriptionIngestionManager] and
 * TelephonyManager/CellInfo ingestion (LTE, 5G NR, WCDMA, GSM, TD-SCDMA, CDMA) to
 * [CellInfoIngestionEngine] with strict runtime permission checks and explicit provenance
 * tracking. Never fabricates mocked or synthetic cellular data.
 */
class CellularRepository(
    context: Context,
    val subscriptionManager: SubscriptionIngestionManager = SubscriptionIngestionManager(context.applicationContext),
    val cellInfoEngine: CellInfoIngestionEngine = CellInfoIngestionEngine(context.applicationContext, subscriptionManager)
) {

    fun getCellularSnapshot(): CellularSnapshot = cellInfoEngine.ingestCurrentSnapshot()

    fun getSubscriptionReadResult(): SubscriptionReadResult = subscriptionManager.readActiveSubscriptions()

    fun getActiveSubscriptions(): List<SubscriptionEvidence> =
        (subscriptionManager.readActiveSubscriptions() as? SubscriptionReadResult.Available)?.subscriptions.orEmpty()

    fun evaluateReadiness(sdkInt: Int = Build.VERSION.SDK_INT): TelephonyAccessReadiness =
        cellInfoEngine.evaluateReadiness(sdkInt)

    fun isLocationServicesEnabled(): Boolean = cellInfoEngine.isLocationServicesEnabled()

    fun buildSnapshotFromRawCellInfos(
        rawCellInfos: List<CellInfo>,
        subscriptions: List<SubscriptionEvidence> = getActiveSubscriptions(),
        source: String = "Android TelephonyManager",
        capturedAt: String = CellInfoIngestionEngine.formatUtcTimestamp(System.currentTimeMillis()),
        nowElapsedRealtimeMs: Long = SystemClock.elapsedRealtime()
    ): CellularSnapshot = cellInfoEngine.buildSnapshotFromTaggedCellInfos(
        taggedRawCellInfos = rawCellInfos.map { null to it },
        subscriptions = subscriptions,
        source = source,
        capturedAt = capturedAt,
        nowElapsedRealtimeMs = nowElapsedRealtimeMs
    )

    fun buildSnapshotFromTaggedCellInfos(
        taggedRawCellInfos: List<Pair<Int?, CellInfo>>,
        subscriptions: List<SubscriptionEvidence> = getActiveSubscriptions(),
        source: String = CellInfoIngestionEngine.SOURCE_DEFAULT,
        capturedAt: String = CellInfoIngestionEngine.formatUtcTimestamp(System.currentTimeMillis()),
        nowElapsedRealtimeMs: Long = SystemClock.elapsedRealtime()
    ): CellularSnapshot = cellInfoEngine.buildSnapshotFromTaggedCellInfos(
        taggedRawCellInfos = taggedRawCellInfos,
        subscriptions = subscriptions,
        source = source,
        capturedAt = capturedAt,
        nowElapsedRealtimeMs = nowElapsedRealtimeMs
    )

    internal fun deduplicateCells(cells: List<CellEvidence>): List<CellEvidence> =
        cellInfoEngine.deduplicateCells(cells)

    fun hasTelephonyHardware(
        packageManager: PackageManager = subscriptionManager.let { contextPm },
        sdkInt: Int = Build.VERSION.SDK_INT
    ): Boolean = subscriptionManager.hasTelephonyHardware(packageManager, sdkInt)

    private val contextPm: PackageManager = context.applicationContext.packageManager

    fun hasLocationPermissionForCellInfo(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        cellInfoEngine.hasLocationPermissionForCellInfo(sdkInt)

    fun hasFineLocationPermission(): Boolean = hasLocationPermissionForCellInfo()

    fun hasPhoneStatePermission(): Boolean = subscriptionManager.hasPhoneStatePermission()
}
