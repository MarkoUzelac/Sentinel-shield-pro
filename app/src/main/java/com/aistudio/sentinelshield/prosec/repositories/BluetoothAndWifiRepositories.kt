package com.aistudio.sentinelshield.prosec.repositories

import com.aistudio.sentinelshield.prosec.data.local.NearbyDeviceEntity
import com.aistudio.sentinelshield.prosec.model.BleEvidence
import com.aistudio.sentinelshield.prosec.model.WifiEvidence
import com.aistudio.sentinelshield.prosec.telemetry.BleCollector
import com.aistudio.sentinelshield.prosec.telemetry.WifiCollector
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Reactive Bluetooth LE repository backed by BleCollector and Room nearby_devices table.
 */
class BluetoothRepository(
    private val collector: BleCollector,
    private val nearbyDeviceDao: com.aistudio.sentinelshield.prosec.data.local.NearbyDeviceDao? = null
) {

    val bleEvidence: StateFlow<BleEvidence> = collector.bleEvidence

    fun startOrRefreshScan(): BleEvidence = collector.collect()

    fun stopScan() = collector.stopScan()

    fun clearHistory() = collector.clearDiscovered()

    fun observePersistedNearbyDevices(limit: Int = 100): Flow<List<NearbyDeviceEntity>>? =
        nearbyDeviceDao?.observeRecentDevices(limit)

    fun observeNearbyDeviceCount(): Flow<Int>? =
        nearbyDeviceDao?.observeCount()
}

/**
 * Reactive Wi-Fi telemetry repository wrapping WifiCollector.
 */
class WifiRepository(private val collector: WifiCollector) {

    private val _wifiEvidence = MutableStateFlow(collector.collect())
    val wifiEvidence: StateFlow<WifiEvidence> = _wifiEvidence.asStateFlow()

    fun refresh(): WifiEvidence {
        val next = collector.collect()
        _wifiEvidence.value = next
        return next
    }
}
