package com.aistudio.sentinelshield.prosec.repositories

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aistudio.sentinelshield.prosec.model.MapStyleMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val Context.mapPrefsDataStore by preferencesDataStore(name = "sentinel_map_prefs")

/**
 * Clean abstraction for tactical map providers (OSM, Phosphor Dark OSM, Licensed Satellite).
 */
interface MapProvider {
    val providerName: String
    val attributionText: String
    fun buildStyleJson(mode: MapStyleMode, customSatelliteTileUrl: String?): String
}

class OpenStreetMapProvider : MapProvider {
    override val providerName: String = "MapLibre Raster (OpenStreetMap & EOX Sentinel-2)"
    override val attributionText: String = "© OpenStreetMap · Sentinel-2 cloudless by EOX · Cell data © OpenCelliD (CC BY-SA 4.0)"

    override fun buildStyleJson(mode: MapStyleMode, customSatelliteTileUrl: String?): String {
        val satelliteUrl = customSatelliteTileUrl?.trim()?.takeIf { it.startsWith("https://") && it.contains("{z}") }
        return when (mode) {
            MapStyleMode.OPEN_STREET -> buildRasterStyleJson(
                tileUrl = OSM_STANDARD_TILE_URL,
                attribution = "© OpenStreetMap contributors",
                bgHex = "#0A100D",
                maxZoom = 19,
                saturation = 0.0,
                brightnessMax = 1.0,
                contrast = 0.0,
                hueRotate = 0.0
            )
            MapStyleMode.SATELLITE -> if (satelliteUrl != null) {
                buildRasterStyleJson(
                    tileUrl = satelliteUrl,
                    attribution = if (satelliteUrl.contains("arcgisonline.com", ignoreCase = true)) {
                        "Tiles © Esri — Maxar, Earthstar Geographics, GIS User Community"
                    } else if (satelliteUrl.contains("eox.at", ignoreCase = true)) {
                        "Sentinel-2 cloudless by EOX (s2maps.eu) · MapLibre"
                    } else {
                        "Configured Satellite Imagery · MapLibre"
                    },
                    bgHex = "#050806",
                    maxZoom = if (satelliteUrl.contains("eox.at", ignoreCase = true)) 14 else 19,
                    saturation = 0.0,
                    brightnessMax = 1.0,
                    contrast = 0.05,
                    hueRotate = 0.0
                )
            } else {
                // Built-in MapLibre official EOX Sentinel-2 Cloudless satellite raster imagery
                buildRasterStyleJson(
                    tileUrl = MAPLIBRE_EOX_SATELLITE_TILE_URL,
                    attribution = "Sentinel-2 cloudless by EOX (s2maps.eu) · MapLibre",
                    bgHex = "#050806",
                    maxZoom = 14,
                    saturation = 0.0,
                    brightnessMax = 1.0,
                    contrast = 0.06,
                    hueRotate = 0.0
                )
            }
            MapStyleMode.PHOSPHOR_DARK -> buildRasterStyleJson(
                tileUrl = OSM_STANDARD_TILE_URL,
                attribution = "© OpenStreetMap contributors",
                bgHex = "#050806",
                maxZoom = 19,
                saturation = -0.88,
                brightnessMax = 0.42,
                contrast = 0.28,
                hueRotate = 110.0
            )
        }
    }

    private fun buildRasterStyleJson(
        tileUrl: String,
        attribution: String,
        bgHex: String,
        maxZoom: Int,
        saturation: Double,
        brightnessMax: Double,
        contrast: Double,
        hueRotate: Double
    ): String = """
        {
          "version": 8,
          "name": "SentinelPhosphorMap",
          "sources": {
            "base-tiles": {
              "type": "raster",
              "tiles": ["$tileUrl"],
              "tileSize": 256,
              "maxzoom": $maxZoom,
              "attribution": "$attribution"
            }
          },
          "layers": [
            {
              "id": "background",
              "type": "background",
              "paint": {
                "background-color": "$bgHex"
              }
            },
            {
              "id": "base-raster",
              "type": "raster",
              "source": "base-tiles",
              "paint": {
                "raster-opacity": 0.94,
                "raster-saturation": $saturation,
                "raster-brightness-max": $brightnessMax,
                "raster-contrast": $contrast,
                "raster-hue-rotate": $hueRotate
              }
            }
          ]
        }
    """.trimIndent()

    companion object {
        const val OSM_STANDARD_TILE_URL = "https://tile.openstreetmap.org/{z}/{x}/{y}.png"
        const val MAPLIBRE_EOX_SATELLITE_TILE_URL =
            "https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless-2020_3857/default/g/{z}/{y}/{x}.jpg"
        const val ESRI_WORLD_IMAGERY_TILE_URL =
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
    }
}

class MapRepository(
    private val context: Context,
    private val provider: MapProvider = OpenStreetMapProvider()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stylePref = stringPreferencesKey("map_style_mode")
    private val satUrlPref = stringPreferencesKey("custom_satellite_tile_url")

    private val _styleMode = MutableStateFlow(MapStyleMode.PHOSPHOR_DARK)
    val styleMode: StateFlow<MapStyleMode> = _styleMode.asStateFlow()

    private val _customSatelliteUrl = MutableStateFlow("")
    val customSatelliteUrl: StateFlow<String> = _customSatelliteUrl.asStateFlow()

    init {
        scope.launch {
            val prefs = context.mapPrefsDataStore.data.first()
            val savedMode = prefs[stylePref]?.let { name ->
                MapStyleMode.entries.firstOrNull { it.name == name }
            } ?: MapStyleMode.PHOSPHOR_DARK
            _styleMode.value = savedMode
            _customSatelliteUrl.value = prefs[satUrlPref].orEmpty()
        }
    }

    fun setStyleMode(mode: MapStyleMode) {
        _styleMode.value = mode
        scope.launch {
            context.mapPrefsDataStore.edit { it[stylePref] = mode.name }
        }
    }

    fun setSatelliteTileUrl(url: String) {
        val clean = url.trim()
        _customSatelliteUrl.value = clean
        scope.launch {
            context.mapPrefsDataStore.edit {
                if (clean.isEmpty()) it.remove(satUrlPref) else it[satUrlPref] = clean
            }
        }
    }

    fun getCurrentStyleJson(): String =
        provider.buildStyleJson(_styleMode.value, _customSatelliteUrl.value)

    fun isLicensedSatelliteConfigured(): Boolean = true

    fun getAttribution(): String = provider.attributionText
}
