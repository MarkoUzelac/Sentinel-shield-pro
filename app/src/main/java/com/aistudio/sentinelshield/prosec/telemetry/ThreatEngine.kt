package com.aistudio.sentinelshield.prosec.telemetry

import com.aistudio.sentinelshield.prosec.model.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Evidence-based Threat and Anomaly Engine.
 * Evaluates real telemetry across cellular, Wi-Fi, and network domains.
 * Never invents threats, IMSI catchers, or arbitrary security scores.
 */
class ThreatEngine {

    fun analyze(
        cellular: CellularSnapshot,
        wifi: WifiEvidence,
        network: NetworkEvidence,
        vpn: VpnEvidence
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

        // 2. Wi-Fi Security Analysis
        if (wifi.status == EvidenceStatus.ACTIVE && wifi.connectedSsid != null) {
            val isUnencrypted = wifi.nearbyScans.find { it.bssid == wifi.bssid }?.capabilities?.contains("WEP") == true ||
                    wifi.nearbyScans.find { it.bssid == wifi.bssid }?.capabilities?.contains("WPA") == false

            if (isUnencrypted) {
                findings += ThreatFinding(
                    id = "WIFI_OPEN_NETWORK",
                    title = "Unencrypted Wi-Fi Connection",
                    classification = ThreatClassification.POTENTIAL_ANOMALY,
                    category = "WIFI",
                    summary = "Connected to an open Wi-Fi network without WPA2/WPA3 link-layer encryption.",
                    evidenceDetails = "SSID: ${wifi.connectedSsid}, BSSID: ${wifi.bssid ?: "N/A"}, Freq: ${wifi.frequencyMhz?.let { "$it MHz" } ?: "N/A"}",
                    provenance = wifi.provenance,
                    timestamp = timestamp,
                    riskLevel = "HIGH"
                )
            }
        }

        // 3. Network Transport & VPN Security Analysis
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
                summary = "Active cellular, network, and radio telemetry match expected operational parameters.",
                evidenceDetails = "Cellular: ${cellular.status}, Network: ${network.status}, Wi-Fi: ${wifi.status}",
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
