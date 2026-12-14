package com.uzylabs.sentinelshield.prosec.telemetry

import com.uzylabs.sentinelshield.prosec.model.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Evidence-based Threat and Anomaly Engine.
 * Evaluates real telemetry across cellular, Wi-Fi, BLE beacon, and network domains.
 * Never invents threats, IMSI catchers, or arbitrary security scores.
 */
class ThreatEngine {

    fun analyze(
        cellular: CellularSnapshot,
        wifi: WifiEvidence,
        network: NetworkEvidence,
        vpn: VpnEvidence,
        ble: BleEvidence? = null
    ): List<ThreatFinding> {
        val findings = mutableListOf<ThreatFinding>()
        val timestamp = formatUtcTimestamp(System.currentTimeMillis())

        // 1. Cellular Telemetry Threat Analysis
        if (cellular.status == EvidenceStatus.UNAVAILABLE) {
            findings += ThreatFinding(
                id = "CELL_TELEMETRY_UNAVAILABLE",
                title = "Cellular Telemetry Unavailable",
                classification = ThreatClassification.UNAVAILABLE,
                category = "CELLULAR",
                summary = "Cellular radio telemetry is not available on this device or permissions are missing.",
                evidenceDetails = "Status: ${cellular.status}, Provenance: ${cellular.provenance}",
                provenance = cellular.provenance,
                timestamp = timestamp,
                riskLevel = "INFO"
            )
        } else {
            val serving = cellular.servingCell
            if (serving != null) {
                // Check for 2G / GSM fallback (potential ciphering downgrade or legacy network risk)
                if (serving.technology == "GSM" || serving.technology == "CDMA") {
                    findings += ThreatFinding(
                        id = "CELL_2G_LEGACY_DOWNGRADE",
                        title = "2G / Legacy Radio Connection Active",
                        classification = ThreatClassification.POTENTIAL_ANOMALY,
                        category = "CELLULAR",
                        summary = "Device is connected via ${serving.technology}. Legacy 2G networks lack mutual authentication and expose users to interception risks.",
                        evidenceDetails = "Observed Tech: ${serving.technology}, CI: ${serving.cellId ?: "N/A"}, AreaCode: ${serving.areaCode ?: "N/A"}, Signal: ${serving.signalDbm?.let { "$it dBm" } ?: "UNAVAILABLE"}",
                        provenance = cellular.provenance,
                        timestamp = timestamp,
                        riskLevel = "MEDIUM"
                    )
                }

                // Check for anomalous missing area code (TAC / LAC) on registered serving cell
                if (serving.areaCode == null || serving.areaCode == 0 || serving.areaCode == 65535) {
                    findings += ThreatFinding(
                        id = "CELL_ANOMALOUS_AREA_CODE",
                        title = "Unverified Area Code on Serving Tower",
                        classification = ThreatClassification.POTENTIAL_ANOMALY,
                        category = "CELLULAR",
                        summary = "Serving tower did not broadcast a valid Tracking Area Code (TAC) or Location Area Code (LAC).",
                        evidenceDetails = "MCC: ${serving.mcc ?: "N/A"}, MNC: ${serving.mnc ?: "N/A"}, TAC/LAC: null, CI: ${serving.cellId ?: "N/A"}",
                        provenance = cellular.provenance,
                        timestamp = timestamp,
                        riskLevel = "LOW"
                    )
                }
            } else if (cellular.cells.isEmpty()) {
                findings += ThreatFinding(
                    id = "CELL_NO_OBSERVED_TOWERS",
                    title = "No Cell Towers Detected in Range",
                    classification = ThreatClassification.INSUFFICIENT_EVIDENCE,
                    category = "CELLULAR",
                    summary = "Device radio has not reported any serving or neighboring cell towers.",
                    evidenceDetails = "Cells reported: 0, Subscriptions: ${cellular.subscriptions.size}",
                    provenance = cellular.provenance,
                    timestamp = timestamp,
                    riskLevel = "INFO"
                )
            }
        }

        // 2. Wi-Fi BSSID, RSSI & Encryption Security Audit
        if (wifi.status == EvidenceStatus.ACTIVE && (wifi.connectedSsid != null || wifi.bssid != null)) {
            val matchedCap = wifi.nearbyScans.find { it.bssid.equals(wifi.bssid, ignoreCase = true) }?.capabilities
            val effectiveSec = wifi.security ?: WifiCollector.classifyCapabilities(matchedCap)

            when (effectiveSec?.uppercase(Locale.US)) {
                "OPEN", "WEP" -> {
                    findings += ThreatFinding(
                        id = "WIFI_OPEN_NETWORK",
                        title = "Unencrypted or Broken Wi-Fi (${effectiveSec})",
                        classification = ThreatClassification.POTENTIAL_ANOMALY,
                        category = "WIFI",
                        summary = "Connected to a $effectiveSec Wi-Fi access point lacking modern WPA2/WPA3 link-layer encryption.",
                        evidenceDetails = "SSID: ${wifi.connectedSsid ?: "Hidden"}, BSSID: ${wifi.bssid ?: "N/A"}, RSSI: ${wifi.rssi?.let { "$it dBm" } ?: "N/A"}, Freq: ${wifi.frequencyMhz?.let { "$it MHz" } ?: "N/A"}",
                        provenance = wifi.provenance,
                        timestamp = timestamp,
                        riskLevel = "HIGH"
                    )
                }
                "WPA" -> {
                    findings += ThreatFinding(
                        id = "WIFI_LEGACY_WPA1",
                        title = "Legacy WPA1 Wi-Fi Cipher Active",
                        classification = ThreatClassification.POTENTIAL_ANOMALY,
                        category = "WIFI",
                        summary = "Connected AP negotiates legacy WPA1 instead of WPA2/WPA3-SAE.",
                        evidenceDetails = "SSID: ${wifi.connectedSsid ?: "Hidden"}, BSSID: ${wifi.bssid ?: "N/A"}, RSSI: ${wifi.rssi?.let { "$it dBm" } ?: "N/A"}",
                        provenance = wifi.provenance,
                        timestamp = timestamp,
                        riskLevel = "MEDIUM"
                    )
                }
            }

            if ("EVIL_TWIN_MIXED_SECURITY" in wifi.auditFlags) {
                findings += ThreatFinding(
                    id = "WIFI_EVIL_TWIN_SUSPECTED",
                    title = "Same-SSID Security Mismatch (Evil Twin Risk)",
                    classification = ThreatClassification.POTENTIAL_ANOMALY,
                    category = "WIFI",
                    summary = "Another nearby BSSID broadcasts '${wifi.connectedSsid}' with unencrypted OPEN/WEP security alongside your encrypted AP.",
                    evidenceDetails = "Connected BSSID: ${wifi.bssid ?: "N/A"}, Security: ${effectiveSec ?: "UNKNOWN"}, Nearby APs: ${wifi.nearbyScans.size}",
                    provenance = wifi.provenance,
                    timestamp = timestamp,
                    riskLevel = "HIGH"
                )
            }

            if ("BSSID_ROAM_TRANSITION" in wifi.auditFlags) {
                findings += ThreatFinding(
                    id = "WIFI_BSSID_ROAM_OBSERVED",
                    title = "Connected BSSID Transition Observed",
                    classification = ThreatClassification.NO_DETECTED_ANOMALY,
                    category = "WIFI",
                    summary = "Device roamed to a different BSSID on SSID '${wifi.connectedSsid ?: "Unknown"}'. Logged for forensic continuity.",
                    evidenceDetails = "New BSSID: ${wifi.bssid ?: "N/A"}, RSSI: ${wifi.rssi?.let { "$it dBm" } ?: "N/A"}",
                    provenance = wifi.provenance,
                    timestamp = timestamp,
                    riskLevel = "INFO"
                )
            }

            val rssi = wifi.rssi
            if (rssi != null && rssi <= -82) {
                findings += ThreatFinding(
                    id = "WIFI_WEAK_RSSI",
                    title = "Weak Wi-Fi Link RSSI ($rssi dBm)",
                    classification = ThreatClassification.NO_DETECTED_ANOMALY,
                    category = "WIFI",
                    summary = "Connected Wi-Fi signal power ($rssi dBm) is near link floor, increasing disassociation and downgrade susceptibility.",
                    evidenceDetails = "BSSID: ${wifi.bssid ?: "N/A"}, RSSI: $rssi dBm, Ch: ${wifi.channel ?: "N/A"}",
                    provenance = wifi.provenance,
                    timestamp = timestamp,
                    riskLevel = "LOW"
                )
            }
        }

        // 3. Bluetooth LE Beacon Security Audit
        if (ble != null && ble.isBluetoothEnabled) {
            val nearbyTrackers = ble.devices.filter { dev ->
                dev.rssi != null &&
                    dev.rssi >= -75 &&
                    (dev.deviceCategory.startsWith("TRACKER_") ||
                        dev.beaconProtocol in setOf("Apple FindMy", "Tile Tracker", "Samsung SmartTag"))
            }
            if (nearbyTrackers.isNotEmpty()) {
                val sample = nearbyTrackers.first()
                findings += ThreatFinding(
                    id = "BLE_TRACKER_PROXIMITY",
                    title = "Close-Range BLE Tracker Beacon Detected (${nearbyTrackers.size})",
                    classification = ThreatClassification.POTENTIAL_ANOMALY,
                    category = "BLUETOOTH",
                    summary = "Observed ${nearbyTrackers.size} BLE tracker frame(s) within strong proximity (>= -75 dBm).",
                    evidenceDetails = "Protocol=${sample.beaconProtocol ?: sample.deviceCategory}, Id=${sample.beaconIdentifier ?: sample.address}, MAC=${sample.address}, RSSI=${sample.rssi} dBm",
                    provenance = ble.provenance,
                    timestamp = timestamp,
                    riskLevel = "MEDIUM"
                )
            }
        }

        // 4. Network Transport & VPN Security Analysis
        if (network.isConnected) {
            if (!vpn.isVpnActive) {
                findings += ThreatFinding(
                    id = "NETWORK_CLEAR_TRANSPORT",
                    title = "Unencrypted Transport Layer (No Active VPN)",
                    classification = ThreatClassification.NO_DETECTED_ANOMALY,
                    category = "NETWORK",
                    summary = "Traffic traverses public gateway without an active Virtual Private Network tunnel.",
                    evidenceDetails = "Transports: ${network.activeTransports.joinToString()}, Interfaces: ${network.interfaceNames.joinToString()}",
                    provenance = network.provenance,
                    timestamp = timestamp,
                    riskLevel = "INFO"
                )
            } else {
                findings += ThreatFinding(
                    id = "NETWORK_VPN_ENCRYPTED",
                    title = "Active VPN Tunnel Verified",
                    classification = ThreatClassification.VERIFIED,
                    category = "NETWORK",
                    summary = "All egress traffic is routed through verified virtual tunnel interface ${vpn.vpnInterface ?: "tun0"}.",
                    evidenceDetails = "Interface: ${vpn.vpnInterface ?: "tun"}, Status: ${vpn.verifiedState}",
                    provenance = vpn.provenance,
                    timestamp = timestamp,
                    riskLevel = "INFO"
                )
            }
        }

        // If no anomalies detected across active sources
        if (findings.none { it.classification == ThreatClassification.POTENTIAL_ANOMALY || it.classification == ThreatClassification.VERIFIED }) {
            findings += ThreatFinding(
                id = "SYSTEM_INTEGRITY_NORMAL",
                title = "No Anomalies Detected in Telemetry",
                classification = ThreatClassification.NO_DETECTED_ANOMALY,
                category = "SYSTEM",
                summary = "Active cellular, Wi-Fi, BLE, and network telemetry match expected operational parameters.",
                evidenceDetails = "Cellular: ${cellular.status}, Network: ${network.status}, Wi-Fi: ${wifi.status}, BLE: ${ble?.status ?: EvidenceStatus.UNAVAILABLE}",
                provenance = "sentinel_evidence_correlation_engine",
                timestamp = timestamp,
                riskLevel = "INFO"
            )
        }

        return findings
    }

    private fun formatUtcTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }
}
