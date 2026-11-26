package com.example.repositories

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.MapStyleMode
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
    override val providerName: String = "OpenStreetMap / MapLibre Raster"
    override val attributionText: String = "© OpenStreetMap contributors · Cell data © OpenCelliD (CC BY-SA 4.0)"

    override fun buildStyleJson(mode: MapStyleMode, customSatelliteTileUrl: String?): String {
        val satelliteUrl = customSatelliteTileUrl?.trim()?.takeIf { it.startsWith("https://") && it.contains("{z}") }
        return when (mode) {
            MapStyleMode.OPEN_STREET -> buildRasterStyleJson(
                tileUrl = "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
                attribution = "© OpenStreetMap contributors",
                bgHex = "#0A100D",
                saturation = 0.0,
                brightnessMax = 1.0,
                contrast = 0.0,
                hueRotate = 0.0
            )
            MapStyleMode.SATELLITE -> if (satelliteUrl != null) {
                buildRasterStyleJson(
                    tileUrl = satelliteUrl,
                    attribution = "Licensed Satellite Imagery",
                    bgHex = "#050806",
                    saturation = 0.0,
                    brightnessMax = 1.0,
                    contrast = 0.05,
                    hueRotate = 0.0
                )
            } else {
                // Honest fallback: uses dark OSM grid if user has not configured a licensed satellite endpoint
                buildRasterStyleJson(
                    tileUrl = "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
                    attribution = "© OpenStreetMap (Configure licensed satellite URL in Settings)",
                    bgHex = "#050806",
                    saturation = -0.9,
                    brightnessMax = 0.36,
                    contrast = 0.25,
                    hueRotate = 115.0
                )
            }
            MapStyleMode.PHOSPHOR_DARK -> buildRasterStyleJson(
                tileUrl = "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
                attribution = "© OpenStreetMap contributors",
                bgHex = "#050806",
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
                "raster-opacity": 0.92,
                "raster-saturation": $saturation,
                "raster-brightness-max": $brightnessMax,
                "raster-contrast": $contrast,
                "raster-hue-rotate": $hueRotate
              }
            }
          ]
        }
    """.trimIndent()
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

    fun isLicensedSatelliteConfigured(): Boolean =
        _customSatelliteUrl.value.startsWith("https://") && _customSatelliteUrl.value.contains("{z}")

    fun getAttribution(): String = provider.attributionText
}
