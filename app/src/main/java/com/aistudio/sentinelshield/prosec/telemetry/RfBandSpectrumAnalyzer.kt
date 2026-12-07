package com.aistudio.sentinelshield.prosec.telemetry

import com.aistudio.sentinelshield.prosec.model.BleEvidence
import com.aistudio.sentinelshield.prosec.model.CellEntity
import com.aistudio.sentinelshield.prosec.model.CellEvidence
import com.aistudio.sentinelshield.prosec.model.CellularSnapshot
import com.aistudio.sentinelshield.prosec.model.EvidenceStatus
import com.aistudio.sentinelshield.prosec.model.RfBandScanSummary
import com.aistudio.sentinelshield.prosec.model.RfFrequencyBandSummary
import com.aistudio.sentinelshield.prosec.model.WifiEvidence

/**
 * Pure-Kotlin RF spectrum and tower-count analyzer leveraging existing
 * Cellular, Wi-Fi, and BLE telemetry models.
 *
 * Strictly computes band allocations and distinct physical tower counts from
 * real modem/radio observations without inventing or extrapolating missing data.
 */
object RfBandSpectrumAnalyzer {

    data class BandDescriptor(
        val bandId: String,
        val bandName: String,
        val frequencyLabel: String
    )

    private data class MutableBandBucket(
        val bandId: String,
        val domain: String,
        val bandName: String,
        val frequencyLabel: String,
        val technology: String,
        var channelNumber: Int? = null,
        var bandwidthKhz: Int? = null,
        val towerKeys: MutableSet<String> = linkedSetOf(),
        var peakSignalDbm: Int? = null,
        var hasServingCell: Boolean = false
    )

    /**
     * Derives a physical tower grouping key so multi-sector LTE eNodeBs sharing
     * the same MCC/MNC/TAC/eNodeB ID are counted as a single detected tower site,
     * while unmapped or non-LTE cells fall back safely to cell/PCI/channel identity.
     */
    fun resolvePhysicalTowerKey(cell: CellEvidence, fallbackIndex: Int): String {
        val tech = cell.technology.uppercase()
        val mcc = cell.mcc ?: "na"
        val mnc = cell.mnc ?: "na"
        val tac = cell.areaCode?.toString() ?: "na"

        if (tech == "LTE" && cell.cellId != null && cell.cellId >= 0L) {
            val eNodeBId = GeospatialEngine.computeLteEnodeBId(tech, cell.cellId)
            return "LTE_${mcc}_${mnc}_${tac}_enb_${eNodeBId}"
        }
        if (cell.cellId != null) {
            return "${tech}_${mcc}_${mnc}_${tac}_ci_${cell.cellId}"
        }
        if (cell.pci != null) {
            return "${tech}_${mcc}_${mnc}_${tac}_pci_${cell.pci}_ch_${cell.channelNumber ?: fallbackIndex}"
        }
        return "${tech}_${mcc}_${mnc}_${tac}_ch_${cell.channelNumber ?: fallbackIndex}"
    }

    fun countDistinctPhysicalTowers(cells: List<CellEvidence>): Int {
        if (cells.isEmpty()) return 0
        return cells.mapIndexed { idx, cell -> resolvePhysicalTowerKey(cell, idx) }.toSet().size
    }

    fun countDistinctPhysicalTowerEntities(entities: List<CellEntity>): Int {
        if (entities.isEmpty()) return 0
        return entities.mapIndexed { idx, entity ->
            resolvePhysicalTowerKey(entity.toCellEvidence(), idx)
        }.toSet().size
    }

    fun resolveCellBandDescriptors(cell: CellEvidence): List<BandDescriptor> {
        val tech = cell.technology.uppercase()
        if (cell.hardwareBands.isNotEmpty()) {
            return cell.hardwareBands.distinct().map { bandNum ->
                describe3gppBandNumber(tech, bandNum)
            }
        }
        val ch = cell.channelNumber ?: return listOf(
            BandDescriptor(
                bandId = "${tech}_UNSPECIFIED",
                bandName = "$tech (Channel Unreported)",
                frequencyLabel = "Modem channel unavailable"
            )
        )
        return listOf(describeChannelNumber(tech, ch))
    }

    fun describe3gppBandNumber(technology: String, bandNumber: Int): BandDescriptor {
        val tech = technology.uppercase()
        return when (tech) {
            "LTE" -> {
                val freq = when (bandNumber) {
                    1 -> "2100 MHz"
                    2 -> "1900 MHz PCS"
                    3 -> "1800 MHz"
                    4 -> "1700/2100 MHz AWS-1"
                    5 -> "850 MHz"
                    7 -> "2600 MHz"
                    8 -> "900 MHz"
                    12 -> "700 MHz"
                    13 -> "700 MHz"
                    14 -> "700 MHz FirstNet"
                    17 -> "700 MHz"
                    20 -> "800 MHz DD"
                    25 -> "1900 MHz Extended"
                    26 -> "850 MHz Extended"
                    28 -> "700 MHz APT"
                    30 -> "2300 MHz WCS"
                    38 -> "2600 MHz TDD"
                    40 -> "2300 MHz TDD"
                    41 -> "2500 MHz TDD"
                    48 -> "3500 MHz CBRS"
                    66 -> "1700/2100 MHz AWS-3"
                    71 -> "600 MHz"
                    else -> "3GPP LTE Band $bandNumber"
                }
                BandDescriptor("LTE_B$bandNumber", "Band $bandNumber ($freq)", freq)
            }
            "NR" -> {
                val freq = when (bandNumber) {
                    1 -> "2100 MHz"
                    2 -> "1900 MHz PCS"
                    3 -> "1800 MHz"
                    5 -> "850 MHz"
                    7 -> "2600 MHz"
                    28 -> "700 MHz"
                    41 -> "2500 MHz"
                    66 -> "1700/2100 MHz AWS"
                    71 -> "600 MHz"
                    77 -> "3700 MHz C-Band"
                    78 -> "3500 MHz C-Band"
                    257 -> "28 GHz mmWave"
                    258 -> "26 GHz mmWave"
                    260 -> "39 GHz mmWave"
                    261 -> "28 GHz mmWave"
                    else -> "3GPP NR n$bandNumber"
                }
                BandDescriptor("NR_N$bandNumber", "n$bandNumber ($freq)", freq)
            }
            else -> BandDescriptor("${tech}_B$bandNumber", "$tech Band $bandNumber", "Band $bandNumber")
        }
    }

    fun describeChannelNumber(technology: String, channelNumber: Int): BandDescriptor {
        val tech = technology.uppercase()
        return when (tech) {
            "LTE" -> when (channelNumber) {
                in 0..599 -> BandDescriptor("LTE_B1", "Band 1 (2100 MHz)", "2100 MHz")
                in 600..1199 -> BandDescriptor("LTE_B2", "Band 2 (1900 MHz)", "1900 MHz")
                in 1200..1949 -> BandDescriptor("LTE_B3", "Band 3 (1800 MHz)", "1800 MHz")
                in 1950..2399 -> BandDescriptor("LTE_B4", "Band 4 (AWS-1 1700/2100 MHz)", "1700/2100 MHz")
                in 2400..2649 -> BandDescriptor("LTE_B5", "Band 5 (850 MHz)", "850 MHz")
                in 2750..3449 -> BandDescriptor("LTE_B7", "Band 7 (2600 MHz)", "2600 MHz")
                in 3450..3799 -> BandDescriptor("LTE_B8", "Band 8 (900 MHz)", "900 MHz")
                in 5010..5179 -> BandDescriptor("LTE_B12", "Band 12 (700 MHz)", "700 MHz")
                in 5180..5279 -> BandDescriptor("LTE_B13", "Band 13 (700 MHz)", "700 MHz")
                in 5280..5379 -> BandDescriptor("LTE_B14", "Band 14 (700 MHz FirstNet)", "700 MHz")
                in 5730..5849 -> BandDescriptor("LTE_B17", "Band 17 (700 MHz)", "700 MHz")
                in 6150..6449 -> BandDescriptor("LTE_B20", "Band 20 (800 MHz DD)", "800 MHz DD")
                in 8040..8689 -> BandDescriptor("LTE_B25", "Band 25 (1900 MHz)", "1900 MHz")
                in 8690..9039 -> BandDescriptor("LTE_B26", "Band 26 (850 MHz)", "850 MHz")
                in 9210..9659 -> BandDescriptor("LTE_B28", "Band 28 (700 MHz APT)", "700 MHz")
                in 9770..9869 -> BandDescriptor("LTE_B30", "Band 30 (2300 MHz WCS)", "2300 MHz")
                in 37750..38249 -> BandDescriptor("LTE_B38", "Band 38 (TDD 2600 MHz)", "2600 MHz TDD")
                in 38650..39649 -> BandDescriptor("LTE_B40", "Band 40 (TDD 2300 MHz)", "2300 MHz TDD")
                in 39650..41589 -> BandDescriptor("LTE_B41", "Band 41 (TDD 2500 MHz)", "2500 MHz TDD")
                in 55240..56739 -> BandDescriptor("LTE_B48", "Band 48 (3500 MHz CBRS)", "3500 MHz")
                in 66436..67335 -> BandDescriptor("LTE_B66", "Band 66 (1700/2100 MHz AWS-3)", "1700/2100 MHz")
                in 68586..68935 -> BandDescriptor("LTE_B71", "Band 71 (600 MHz)", "600 MHz")
                else -> BandDescriptor("LTE_CH_$channelNumber", "LTE EARFCN $channelNumber", "EARFCN $channelNumber")
            }
            "NR" -> when (channelNumber) {
                in 422000..434000 -> BandDescriptor("NR_N1", "n1 (2100 MHz)", "2100 MHz")
                in 386000..398000 -> BandDescriptor("NR_N2", "n2 (1900 MHz)", "1900 MHz")
                in 361000..376000, in 356000..360999 -> BandDescriptor("NR_N3", "n3 (1800 MHz)", "1800 MHz")
                in 173800..178800 -> BandDescriptor("NR_N5", "n5 (850 MHz)", "850 MHz")
                in 151600..160600 -> BandDescriptor("NR_N28", "n28 (700 MHz)", "700 MHz")
                in 499200..537999 -> BandDescriptor("NR_N41", "n41 (2500 MHz)", "2500 MHz")
                in 422001..440000 -> BandDescriptor("NR_N66", "n66 (1700/2100 MHz)", "1700/2100 MHz")
                in 123400..130400 -> BandDescriptor("NR_N71", "n71 (600 MHz)", "600 MHz")
                in 620000..680000 -> BandDescriptor("NR_N78", "n78 (3500 MHz C-Band)", "3500 MHz")
                in 693334..733333 -> BandDescriptor("NR_N77", "n77 (3700 MHz)", "3700 MHz")
                in 2054166..2104165 -> BandDescriptor("NR_N257", "n257 (28 GHz mmWave)", "28 GHz")
                in 2016667..2054165 -> BandDescriptor("NR_N258", "n258 (26 GHz mmWave)", "26 GHz")
                in 2229166..2279165 -> BandDescriptor("NR_N260", "n260 (39 GHz mmWave)", "39 GHz")
                in 2070833..2084999 -> BandDescriptor("NR_N261", "n261 (28 GHz mmWave)", "28 GHz")
                else -> BandDescriptor("NR_CH_$channelNumber", "5G NR-ARFCN $channelNumber", "NR-ARFCN $channelNumber")
            }
            "WCDMA" -> when (channelNumber) {
                in 10562..10838 -> BandDescriptor("WCDMA_B1", "WCDMA Band I (2100 MHz)", "2100 MHz")
                in 9662..9938 -> BandDescriptor("WCDMA_B2", "WCDMA Band II (1900 MHz)", "1900 MHz")
                in 4357..4458 -> BandDescriptor("WCDMA_B5", "WCDMA Band V (850 MHz)", "850 MHz")
                in 2937..3088 -> BandDescriptor("WCDMA_B8", "WCDMA Band VIII (900 MHz)", "900 MHz")
                else -> BandDescriptor("WCDMA_CH_$channelNumber", "WCDMA UARFCN $channelNumber", "UARFCN $channelNumber")
            }
            "GSM" -> when (channelNumber) {
                in 128..251 -> BandDescriptor("GSM_850", "GSM-850", "850 MHz")
                in 0..124, in 955..1023 -> BandDescriptor("GSM_900", "E-GSM 900", "900 MHz")
                in 512..885 -> BandDescriptor("GSM_1800", "DCS 1800", "1800 MHz")
                else -> BandDescriptor("GSM_CH_$channelNumber", "GSM ARFCN $channelNumber", "ARFCN $channelNumber")
            }
            else -> BandDescriptor("${tech}_CH_$channelNumber", "$tech Channel $channelNumber", "Ch $channelNumber")
        }
    }

    fun describeWifiBand(frequencyMhz: Int): BandDescriptor? = when (frequencyMhz) {
        in 2400..2500 -> BandDescriptor("WIFI_2_4GHZ", "Wi-Fi 2.4 GHz ISM", "2412–2484 MHz")
        in 5150..5895 -> BandDescriptor("WIFI_5GHZ", "Wi-Fi 5 GHz UNII", "5150–5895 MHz")
        in 5925..7125 -> BandDescriptor("WIFI_6GHZ", "Wi-Fi 6E / 6 GHz", "5925–7125 MHz")
        else -> null
    }

    /**
     * Aggregates real observed Cellular, Wi-Fi, and BLE telemetry into RF band buckets
     * and computes the distinct detected tower count.
     */
    fun analyze(
        cellular: CellularSnapshot,
        wifi: WifiEvidence? = null,
        ble: BleEvidence? = null,
        cumulativeEntities: List<CellEntity> = emptyList(),
        scanCount: Long = 0L,
        isScanning: Boolean = false,
        source: String = "RfBandScannerService",
        diagnosticNote: String? = null
    ): RfBandScanSummary {
        val buckets = linkedMapOf<String, MutableBandBucket>()

        // 1. Cellular frequency bands & physical tower grouping
        cellular.cells.forEachIndexed { idx, cell ->
            val towerKey = resolvePhysicalTowerKey(cell, idx)
            val descriptors = resolveCellBandDescriptors(cell)
            val dbm = cell.signalDbm ?: cell.rsrp
            descriptors.forEach { desc ->
                val bucket = buckets.getOrPut(desc.bandId) {
                    MutableBandBucket(
                        bandId = desc.bandId,
                        domain = "CELLULAR",
                        bandName = desc.bandName,
                        frequencyLabel = desc.frequencyLabel,
                        technology = cell.technology,
                        channelNumber = cell.channelNumber,
                        bandwidthKhz = cell.bandwidthKhz
                    )
                }
                bucket.towerKeys.add(towerKey)
                if (cell.registered) bucket.hasServingCell = true
                if (bucket.channelNumber == null) bucket.channelNumber = cell.channelNumber
                if (bucket.bandwidthKhz == null) bucket.bandwidthKhz = cell.bandwidthKhz
                if (dbm != null) {
                    bucket.peakSignalDbm = bucket.peakSignalDbm?.let { maxOf(it, dbm) } ?: dbm
                }
            }
        }

        // 2. Wi-Fi RF spectrum bands (2.4 GHz / 5 GHz / 6 GHz)
        if (wifi != null && wifi.status != EvidenceStatus.UNAVAILABLE) {
            val connectedFreq = wifi.frequencyMhz
            val connectedBssid = wifi.bssid
            if (connectedFreq != null) {
                describeWifiBand(connectedFreq)?.let { desc ->
                    val bucket = buckets.getOrPut(desc.bandId) {
                        MutableBandBucket(
                            bandId = desc.bandId,
                            domain = "WIFI",
                            bandName = desc.bandName,
                            frequencyLabel = desc.frequencyLabel,
                            technology = "WI-FI",
                            channelNumber = wifi.channel
                        )
                    }
                    bucket.towerKeys.add(connectedBssid ?: "connected_ap")
                    wifi.rssi?.let { r ->
                        bucket.peakSignalDbm = bucket.peakSignalDbm?.let { maxOf(it, r) } ?: r
                    }
                }
            }
            wifi.nearbyScans.forEachIndexed { idx, scan ->
                val desc = describeWifiBand(scan.frequencyMhz) ?: return@forEachIndexed
                val bucket = buckets.getOrPut(desc.bandId) {
                    MutableBandBucket(
                        bandId = desc.bandId,
                        domain = "WIFI",
                        bandName = desc.bandName,
                        frequencyLabel = desc.frequencyLabel,
                        technology = "WI-FI"
                    )
                }
                bucket.towerKeys.add(scan.bssid.ifBlank { "ap_$idx" })
                bucket.peakSignalDbm = bucket.peakSignalDbm?.let { maxOf(it, scan.rssi) } ?: scan.rssi
            }
        }

        // 3. BLE 2.4 GHz ISM band (only when active RSSI-bearing BLE advertisements are observed)
        if (ble != null) {
            val activeBleDevices = ble.devices.filter { it.rssi != null }
            if (activeBleDevices.isNotEmpty()) {
                val peakBle = activeBleDevices.mapNotNull { it.rssi }.maxOrNull()
                buckets["BLE_2_4GHZ"] = MutableBandBucket(
                    bandId = "BLE_2_4GHZ",
                    domain = "BLE",
                    bandName = "BLE 2.4 GHz ISM",
                    frequencyLabel = "2402–2480 MHz",
                    technology = "BLE",
                    towerKeys = activeBleDevices.map { it.address }.toMutableSet(),
                    peakSignalDbm = peakBle
                )
            }
        }

        val sortedBands = buckets.values
            .map { b ->
                RfFrequencyBandSummary(
                    bandId = b.bandId,
                    domain = b.domain,
                    bandName = b.bandName,
                    frequencyLabel = b.frequencyLabel,
                    technology = b.technology,
                    channelNumber = b.channelNumber,
                    bandwidthKhz = b.bandwidthKhz,
                    detectedCount = b.towerKeys.size,
                    peakSignalDbm = b.peakSignalDbm,
                    hasServingCell = b.hasServingCell
                )
            }
            .sortedWith(
                compareByDescending<RfFrequencyBandSummary> { it.hasServingCell }
                    .thenBy {
                        when (it.domain) {
                            "CELLULAR" -> 0
                            "WIFI" -> 1
                            else -> 2
                        }
                    }
                    .thenByDescending { it.detectedCount }
                    .thenByDescending { it.peakSignalDbm ?: Int.MIN_VALUE }
            )

        val detectedTowerCount = countDistinctPhysicalTowers(cellular.cells)
        val cumulativeTowers = maxOf(
            detectedTowerCount,
            countDistinctPhysicalTowerEntities(cumulativeEntities)
        )
        val servingBand = cellular.servingCell?.let { resolveCellBandDescriptors(it).firstOrNull()?.bandName }

        val overallStatus = when {
            sortedBands.isNotEmpty() && cellular.status == EvidenceStatus.ACTIVE -> EvidenceStatus.ACTIVE
            sortedBands.isNotEmpty() -> EvidenceStatus.ACTIVE_UNVERIFIED
            cellular.status == EvidenceStatus.UNAVAILABLE &&
                (wifi == null || wifi.status == EvidenceStatus.UNAVAILABLE) -> EvidenceStatus.UNAVAILABLE
            else -> cellular.status
        }

        val provenance = when {
            diagnosticNote != null && cellular.status == EvidenceStatus.UNAVAILABLE -> cellular.provenance
            detectedTowerCount > 0 -> "rf_modem_and_radio_bands_observed"
            sortedBands.isNotEmpty() -> "non_cellular_rf_bands_observed"
            else -> cellular.provenance
        }

        return RfBandScanSummary(
            status = overallStatus,
            isScanning = isScanning,
            detectedTowerCount = detectedTowerCount,
            totalObservedCells = cellular.cells.size,
            cumulativeObservedTowers = cumulativeTowers,
            servingBandLabel = servingBand,
            activeBandCount = sortedBands.size,
            bands = sortedBands,
            lastScanAt = cellular.capturedAt,
            scanCount = scanCount,
            source = source,
            provenance = provenance,
            diagnosticNote = diagnosticNote
        )
    }
}
