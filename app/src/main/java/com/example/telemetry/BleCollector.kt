package com.example.telemetry

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.BleDeviceItem
import com.example.model.BleEvidence
import com.example.model.EvidenceStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/**
 * Native Android Bluetooth & BLE Collector.
 * Extracts authentic paired and active BLE scan discoveries.
 */
class BleCollector(private val context: Context) {

    private val discoveredDevices = ConcurrentHashMap<String, BleDeviceItem>()
    private var isCurrentlyScanning = false

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val name = try {
                if (hasConnectPermission()) device.name else null
            } catch (_: SecurityException) { null }

            val item = BleDeviceItem(
                name = name?.takeUnless { it.isEmpty() },
                address = address,
                rssi = result.rssi,
                bondState = getBondStateLabel(device.bondState),
                type = getDeviceTypeLabel(device.type),
                timestampMs = System.currentTimeMillis()
            )
            discoveredDevices[address] = item
        }

        override fun onBatchScanResults(results: List<ScanResult>) {
            results.forEach { onScanResult(0, it) }
        }

        override fun onScanFailed(errorCode: Int) {
            isCurrentlyScanning = false
        }
    }

    fun collect(): BleEvidence {
        val capturedAt = formatUtcTimestamp(System.currentTimeMillis())

        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = bm?.adapter

        if (adapter == null) {
            return BleEvidence(
                source = "Android BluetoothAdapter",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "hardware_bluetooth_unavailable",
                freshnessMs = null,
                isBluetoothEnabled = false
            )
        }

        if (!adapter.isEnabled) {
            return BleEvidence(
                source = "Android BluetoothAdapter",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "bluetooth_adapter_disabled",
                freshnessMs = null,
                isBluetoothEnabled = false
            )
        }

        if (!hasScanPermission()) {
            return BleEvidence(
                source = "Android BluetoothAdapter",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "runtime_permission_missing",
                freshnessMs = null,
                isBluetoothEnabled = true
            )
        }

        // Add bonded devices
        if (hasConnectPermission()) {
            try {
                adapter.bondedDevices.orEmpty().forEach { device ->
                    val address = device.address
                    if (!discoveredDevices.containsKey(address)) {
                        discoveredDevices[address] = BleDeviceItem(
                            name = device.name?.takeUnless { it.isEmpty() },
                            address = address,
                            rssi = -60, // Nominal paired placeholder
                            bondState = getBondStateLabel(device.bondState),
                            type = getDeviceTypeLabel(device.type),
                            timestampMs = System.currentTimeMillis()
                        )
                    }
                }
            } catch (_: SecurityException) {}
        }

        // Start scanning if not already active
        triggerBleScan(adapter)

        val devicesList = discoveredDevices.values.sortedByDescending { it.timestampMs }
        val status = if (devicesList.isNotEmpty()) EvidenceStatus.ACTIVE else EvidenceStatus.ACTIVE_UNVERIFIED

        return BleEvidence(
            source = "Android BluetoothLeScanner",
            capturedAt = capturedAt,
            status = status,
            provenance = if (devicesList.isNotEmpty()) "device_observed_ble_signals" else "scanning_active_no_devices",
            freshnessMs = 0L,
            isBluetoothEnabled = true,
            isScanning = isCurrentlyScanning,
            devices = devicesList
        )
    }

    private fun triggerBleScan(adapter: BluetoothAdapter) {
        if (isCurrentlyScanning) return
        val scanner = adapter.bluetoothLeScanner ?: return
        if (!hasScanPermission()) return

        try {
            scanner.startScan(scanCallback)
            isCurrentlyScanning = true
        } catch (_: SecurityException) {
            isCurrentlyScanning = false
        } catch (_: Exception) {
            isCurrentlyScanning = false
        }
    }

    fun stopScan() {
        if (!isCurrentlyScanning) return
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val scanner = bm?.adapter?.bluetoothLeScanner ?: return
        try {
            if (hasScanPermission()) {
                scanner.stopScan(scanCallback)
            }
        } catch (_: Exception) {}
        isCurrentlyScanning = false
    }

    private fun hasScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun getBondStateLabel(state: Int): String = when (state) {
        BluetoothDevice.BOND_BONDED -> "BONDED"
        BluetoothDevice.BOND_BONDING -> "BONDING"
        else -> "UNBONDED"
    }

    private fun getDeviceTypeLabel(type: Int): String = when (type) {
        BluetoothDevice.DEVICE_TYPE_LE -> "BLE"
        BluetoothDevice.DEVICE_TYPE_CLASSIC -> "CLASSIC"
        BluetoothDevice.DEVICE_TYPE_DUAL -> "DUAL"
        else -> "UNKNOWN"
    }

    private fun formatUtcTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }
}
