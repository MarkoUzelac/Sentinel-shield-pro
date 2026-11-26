package com.example.repositories

import com.example.model.BleEvidence
import com.example.model.WifiEvidence
import com.example.telemetry.BleCollector
import com.example.telemetry.WifiCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Reactive Bluetooth LE repository backed by BleCollector.
 */
class BluetoothRepository(private val collector: BleCollector) {

    val bleEvidence: StateFlow<BleEvidence> = collector.bleEvidence

    fun startOrRefreshScan(): BleEvidence = collector.collect()

    fun stopScan() = collector.stopScan()

    fun clearHistory() = collector.clearDiscovered()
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
