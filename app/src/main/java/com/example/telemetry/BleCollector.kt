package com.example.telemetry

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.local.NearbyDeviceEntity
import com.example.data.local.SentinelDatabase
import com.example.model.BleDeviceItem
import com.example.model.BleEvidence
import com.example.model.EvidenceStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/**
 * Repaired Native Android Bluetooth & BLE Collector.
 * - Uses reactive StateFlow so ScanCallback discoveries immediately reach UI/repositories.
 * - Parses ScanRecord service UUIDs, manufacturer IDs, and locally-administered randomized MAC flags.
 * - Never fabricates RSSI (-60 removed); bonded-only devices without active RF observation retain rssi = null.
 * - Persists observed BLE devices with timestamps & signal strength to the Room 'nearby_devices' entity.
 */
class BleCollector(private val context: Context) {

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val database by lazy { SentinelDatabase.getInstance(context) }
    private val lastPersistMap = ConcurrentHashMap<String, Long>()

    private val discoveredDevices = ConcurrentHashMap<String, BleDeviceItem>()
    @Volatile
    private var isCurrentlyScanning = false

    private val _bleEvidence = MutableStateFlow(
        BleEvidence(
            source = "Android BluetoothLeScanner",
            capturedAt = formatUtcTimestamp(System.currentTimeMillis()),
            status = EvidenceStatus.UNAVAILABLE,
            provenance = "not_started",
            freshnessMs = null
        )
    )
    val bleEvidence: StateFlow<BleEvidence> = _bleEvidence.asStateFlow()

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            processScanResult(result)
            emitSnapshot()
        }

        override fun onBatchScanResults(results: List<ScanResult>) {
            results.forEach { processScanResult(it) }
            emitSnapshot()
        }

        override fun onScanFailed(errorCode: Int) {
            isCurrentlyScanning = false
            _bleEvidence.value = _bleEvidence.value.copy(
                status = EvidenceStatus.ERROR,
                isScanning = false,
                provenance = "ble_scan_failed_code_$errorCode",
                capturedAt = formatUtcTimestamp(System.currentTimeMillis())
            )
        }
    }

    private fun processScanResult(result: ScanResult) {
        val device = result.device ?: return
        val address = try {
            device.address
        } catch (_: SecurityException) {
            null
        } ?: return
        val nowMs = System.currentTimeMillis()
        val existing = discoveredDevices[address]

        val recordName = result.scanRecord?.deviceName?.takeUnless { it.isBlank() }
        val deviceName = try {
            if (hasConnectPermission()) device.name?.takeUnless { it.isBlank() } else null
        } catch (_: SecurityException) {
            null
        }
        val resolvedName = recordName ?: deviceName ?: existing?.name

        val serviceUuids = result.scanRecord?.serviceUuids
            ?.map { it.uuid.toString().uppercase(Locale.US) }
            .orEmpty()
            .ifEmpty { existing?.serviceUuids.orEmpty() }

        val mfgData = result.scanRecord?.manufacturerSpecificData
        val manufacturerIds = buildList {
            if (mfgData != null) {
                for (i in 0 until mfgData.size()) {
                    add(mfgData.keyAt(i))
                }
            }
        }.ifEmpty { existing?.manufacturerIds.orEmpty() }

        val history = ((existing?.signalHistory ?: emptyList()) + (nowMs to result.rssi)).takeLast(25)
        val isRandomized = isRandomizedMac(address)
        val category = classifyBleDevice(resolvedName, serviceUuids, manufacturerIds)

        discoveredDevices[address] = BleDeviceItem(
            name = resolvedName,
            address = address,
            rssi = result.rssi,
            bondState = getBondStateLabel(safeBondState(device)),
            type = getDeviceTypeLabel(safeDeviceType(device)),
            timestampMs = nowMs,
            firstSeenMs = existing?.firstSeenMs ?: nowMs,
            isRandomizedAddress = isRandomized,
            serviceUuids = serviceUuids,
            manufacturerIds = manufacturerIds,
            deviceCategory = category,
            signalHistory = history
        )

        // Persist to Room nearby_devices entity (debounced to 3 seconds per address to protect battery & flash)
        val lastPersist = lastPersistMap[address] ?: 0L
        if (nowMs - lastPersist >= 3_000L) {
            lastPersistMap[address] = nowMs
            val capturedAtUtc = formatUtcTimestamp(nowMs)
            ioScope.launch {
                try {
                    database.nearbyDeviceDao().insertDevice(
                        NearbyDeviceEntity(
                            address = address,
                            name = resolvedName,
                            rssi = result.rssi,
                            timestampMs = nowMs,
                            capturedAt = capturedAtUtc,
                            deviceType = getDeviceTypeLabel(safeDeviceType(device)),
                            bondState = getBondStateLabel(safeBondState(device)),
                            category = category,
                            isRandomized = isRandomized,
                            serviceUuids = if (serviceUuids.isNotEmpty()) serviceUuids.joinToString(",") else null
                        )
                    )
                } catch (_: Exception) {
                }
            }
        }
    }

    fun collect(): BleEvidence {
        val capturedAt = formatUtcTimestamp(System.currentTimeMillis())
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = try { bm?.adapter } catch (_: SecurityException) { null }

        if (adapter == null) {
            val ev = BleEvidence(
                source = "Android BluetoothAdapter",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "hardware_bluetooth_unavailable",
                freshnessMs = null,
                isBluetoothEnabled = false
            )
            _bleEvidence.value = ev
            return ev
        }

        if (!hasScanPermission()) {
            isCurrentlyScanning = false
            val ev = BleEvidence(
                source = "Android BluetoothLeScanner",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "runtime_permission_missing",
                freshnessMs = null,
                isBluetoothEnabled = false
            )
            _bleEvidence.value = ev
            return ev
        }

        // BluetoothAdapter.isEnabled requires BLUETOOTH_CONNECT on Android 12+.
        // Use the scanner capability instead so scan-only permission remains sufficient.
        val scanner = try {
            adapter.bluetoothLeScanner
        } catch (_: SecurityException) {
            null
        } ?: run {
            isCurrentlyScanning = false
            val ev = BleEvidence(
                source = "Android BluetoothLeScanner",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "bluetooth_scanner_unavailable_or_radio_disabled",
                freshnessMs = null,
                isBluetoothEnabled = false
            )
            _bleEvidence.value = ev
            return ev
        }

        // Add bonded devices WITHOUT fabricating an RSSI when not actively observed over RF
        if (hasConnectPermission()) {
            try {
                adapter.bondedDevices.orEmpty().forEach { device ->
                    val address = device.address ?: return@forEach
                    if (!discoveredDevices.containsKey(address)) {
                        val nowMs = System.currentTimeMillis()
                        discoveredDevices[address] = BleDeviceItem(
                            name = try { device.name?.takeUnless { it.isEmpty() } } catch (_: SecurityException) { null },
                            address = address,
                            rssi = null,
                            bondState = getBondStateLabel(safeBondState(device)),
                            type = getDeviceTypeLabel(safeDeviceType(device)),
                            timestampMs = nowMs,
                            firstSeenMs = nowMs,
                            isRandomizedAddress = isRandomizedMac(address),
                            deviceCategory = "BONDED_SYSTEM"
                        )
                    }
                }
            } catch (_: SecurityException) {
            }
        }

        triggerBleScan(scanner)
        return emitSnapshot()
    }

    private fun emitSnapshot(): BleEvidence {
        val nowMs = System.currentTimeMillis()
        val capturedAt = formatUtcTimestamp(nowMs)
        val devicesList = discoveredDevices.values
            .sortedWith(compareByDescending<BleDeviceItem> { it.rssi ?: Int.MIN_VALUE }.thenByDescending { it.timestampMs })
        val activeCount = devicesList.count { it.rssi != null }
        val status = when {
            activeCount > 0 -> EvidenceStatus.ACTIVE
            devicesList.isNotEmpty() || isCurrentlyScanning -> EvidenceStatus.ACTIVE_UNVERIFIED
            else -> EvidenceStatus.UNAVAILABLE
        }
        val ev = BleEvidence(
            source = "Android BluetoothLeScanner",
            capturedAt = capturedAt,
            status = status,
            provenance = if (activeCount > 0) "device_observed_ble_signals" else if (isCurrentlyScanning) "scanning_active_awaiting_frames" else "idle",
            freshnessMs = 0L,
            isBluetoothEnabled = true,
            isScanning = isCurrentlyScanning,
            devices = devicesList
        )
        _bleEvidence.value = ev
        return ev
    }

    private fun triggerBleScan(scanner: BluetoothLeScanner) {
        if (isCurrentlyScanning || !hasScanPermission()) return

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
            .build()
        try {
            scanner.startScan(null, settings, scanCallback)
            isCurrentlyScanning = true
        } catch (_: SecurityException) {
            isCurrentlyScanning = false
            _bleEvidence.value = _bleEvidence.value.copy(
                status = EvidenceStatus.UNAVAILABLE,
                isScanning = false,
                provenance = "ble_permission_revoked",
                capturedAt = formatUtcTimestamp(System.currentTimeMillis())
            )
        } catch (_: IllegalStateException) {
            isCurrentlyScanning = false
            _bleEvidence.value = _bleEvidence.value.copy(
                status = EvidenceStatus.ERROR,
                isScanning = false,
                provenance = "ble_scanner_illegal_state",
                capturedAt = formatUtcTimestamp(System.currentTimeMillis())
            )
        } catch (failure: Exception) {
            isCurrentlyScanning = false
            _bleEvidence.value = _bleEvidence.value.copy(
                status = EvidenceStatus.ERROR,
                isScanning = false,
                provenance = "ble_scanner_error_" + failure.javaClass.simpleName,
                capturedAt = formatUtcTimestamp(System.currentTimeMillis())
            )
        }
    }

    // Runtime permission is checked before the platform call; revocation is handled below.
    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (!isCurrentlyScanning) return
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val scanner = try {
            bm?.adapter?.bluetoothLeScanner
        } catch (_: SecurityException) {
            null
        } ?: run {
            isCurrentlyScanning = false
            emitSnapshot()
            return
        }
        try {
            if (hasScanPermission()) {
                scanner.stopScan(scanCallback)
            }
        } catch (_: Exception) {
        }
        isCurrentlyScanning = false
        emitSnapshot()
    }

    fun clearDiscovered() {
        discoveredDevices.clear()
        emitSnapshot()
    }

    private fun isRandomizedMac(address: String): Boolean {
        val firstOctet = address.split(":").firstOrNull()?.toIntOrNull(16) ?: return false
        return (firstOctet and 0x02) != 0
    }

    private fun classifyBleDevice(name: String?, uuids: List<String>, manufacturerIds: List<Int>): String {
        val uuidJoined = uuids.joinToString(",")
        return when {
            uuidJoined.contains("180D") -> "HEART_RATE"
            uuidJoined.contains("180F") -> "BATTERY_SERVICE"
            uuidJoined.contains("FEAA") || uuidJoined.contains("FE9F") -> "BEACON"
            uuidJoined.contains("FD6F") -> "EXPOSURE_BEACON"
            manufacturerIds.contains(0x004C) -> "APPLE_BLE"
            manufacturerIds.contains(0x0006) -> "MICROSOFT_BLE"
            manufacturerIds.contains(0x00E0) -> "GOOGLE_BLE"
            !name.isNullOrBlank() -> "NAMED_PERIPHERAL"
            else -> "UNCLASSIFIED"
        }
    }

    private fun hasScanPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }

    private fun hasConnectPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    private fun safeBondState(device: BluetoothDevice): Int = try {
        device.bondState
    } catch (_: SecurityException) {
        BluetoothDevice.BOND_NONE
    }

    private fun safeDeviceType(device: BluetoothDevice): Int = try {
        device.type
    } catch (_: SecurityException) {
        BluetoothDevice.DEVICE_TYPE_UNKNOWN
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
