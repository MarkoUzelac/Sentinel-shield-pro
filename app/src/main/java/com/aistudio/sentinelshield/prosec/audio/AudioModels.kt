package com.aistudio.sentinelshield.prosec.audio

import androidx.annotation.RawRes
import com.aistudio.sentinelshield.prosec.R

/**
 * Enumeration of all synthesized sound effects available in the Sentinel Shield PRO audio library.
 */
enum class SentinelSoundEffect(
    val title: String,
    val category: AudioCategory,
    @RawRes val rawResId: Int,
    val speechPhrase: String? = null,
    val isCritical: Boolean = false
) {
    UI_CLICK("Button Click", AudioCategory.UI, R.raw.ui_click),
    UI_OPEN("Menu Open", AudioCategory.UI, R.raw.ui_open),
    UI_CLOSE("Menu Close", AudioCategory.UI, R.raw.ui_close),
    SCAN_START("Scan Started", AudioCategory.UI, R.raw.scan_start, "Telemetry scan initiated"),
    SCAN_COMPLETE("Scan Completed", AudioCategory.UI, R.raw.scan_complete, "Telemetry scan complete"),

    DETECTION_INFO("Informational Notice", AudioCategory.DETECTION, R.raw.detection_info),
    DETECTION_LOW("Low Severity Advisory", AudioCategory.DETECTION, R.raw.detection_low),
    DETECTION_HIGH("High Threat Detected", AudioCategory.DETECTION, R.raw.detection_high, "High threat detected", isCritical = true),
    DETECTION_CRITICAL("Critical Security Alert", AudioCategory.DETECTION, R.raw.detection_critical, "Critical security alert. Immediate review recommended.", isCritical = true),

    CELLULAR_ANOMALY("Cellular Anomaly", AudioCategory.CELLULAR, R.raw.cellular_anomaly, "Cellular radio anomaly detected"),
    IMSI_WARNING("IMSI Catcher Warning", AudioCategory.CELLULAR, R.raw.imsi_warning, "Warning. Tracking area mutation or rogue base station signature detected.", isCritical = true),

    NETWORK_ANOMALY("Network Anomaly", AudioCategory.NETWORK, R.raw.network_anomaly, "Network routing anomaly detected"),
    DNS_THREAT("DNS Threat Blocked", AudioCategory.NETWORK, R.raw.dns_threat, "Malicious DNS query blocked"),
    FIREWALL_BLOCK("Firewall Egress Blocked", AudioCategory.NETWORK, R.raw.firewall_block),

    BLE_DEVICE_DETECTED("BLE Device Discovered", AudioCategory.BLUETOOTH, R.raw.ble_device_detected),
    TRACKER_WARNING("Suspicious Tracker Alert", AudioCategory.BLUETOOTH, R.raw.tracker_warning, "Warning. Unidentified BLE tracking beacon in proximity.", isCritical = true),

    PRIVACY_PROTECTED("Privacy Shield Active", AudioCategory.PRIVACY, R.raw.privacy_protected, "Privacy shield enabled"),
    EVIDENCE_CAPTURED("Evidence Record Logged", AudioCategory.PRIVACY, R.raw.evidence_captured),
    INTEGRITY_VERIFIED("Integrity Verified", AudioCategory.PRIVACY, R.raw.integrity_verified, "System integrity verified"),
    INTEGRITY_FAILED("Integrity Check Failed", AudioCategory.PRIVACY, R.raw.integrity_failed, "Warning. System integrity check failed.", isCritical = true),
    REPORT_GENERATED("Forensic Report Exported", AudioCategory.PRIVACY, R.raw.report_generated)
}

/**
 * Functional categories for audio notifications and haptic alerts.
 */
enum class AudioCategory(val displayName: String) {
    UI("User Interface"),
    DETECTION("Security Detections"),
    CELLULAR("Cellular Radio Alerts"),
    NETWORK("Network & DNS Threats"),
    BLUETOOTH("Bluetooth & BLE Beacons"),
    PRIVACY("Privacy & Evidence")
}

/**
 * Persistent user audio preferences.
 */
data class AudioPreferences(
    val masterAudioEnabled: Boolean = false,
    val uiSoundsEnabled: Boolean = false,
    val detectionSoundsEnabled: Boolean = true,
    val cellularAlertsEnabled: Boolean = true,
    val networkAlertsEnabled: Boolean = true,
    val bluetoothAlertsEnabled: Boolean = true,
    val privacyAlertsEnabled: Boolean = true,
    val criticalAlarmOverride: Boolean = false,
    val voiceAlertsEnabled: Boolean = false,
    val vibrationEnabled: Boolean = true,
    val volumeLevel: Float = 0.85f
)
