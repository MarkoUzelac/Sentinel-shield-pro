package com.uzylabs.sentinelshield.prosec.ui.screens

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.uzylabs.sentinelshield.prosec.data.local.CachedCellTowerEntity
import com.uzylabs.sentinelshield.prosec.model.*
import com.uzylabs.sentinelshield.prosec.telemetry.GeospatialEngine
import com.uzylabs.sentinelshield.prosec.ui.components.SignalHistorySparkline
import com.uzylabs.sentinelshield.prosec.ui.components.StatusBadge
import com.uzylabs.sentinelshield.prosec.ui.components.TacticalCard
import com.uzylabs.sentinelshield.prosec.ui.components.TelemetryRow
import com.uzylabs.sentinelshield.prosec.ui.theme.*
import com.uzylabs.sentinelshield.prosec.viewmodel.MapLayerSettings
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import kotlin.math.roundToInt

private const val SRC_GNSS = "sentinel_src_gnss"
private const val SRC_CELLULAR = "sentinel_src_cellular"
private const val SRC_TOWERS_5G = "sentinel_src_towers_5g"
private const val SRC_TOWERS_4G = "sentinel_src_towers_4g"
private const val SRC_TOWERS_LEGACY = "sentinel_src_towers_legacy"
private const val SRC_TOWERS_SELECTED = "sentinel_src_towers_selected"
private const val SRC_TOWER_RANGE = "sentinel_src_tower_range"

private const val LYR_TOWER_RANGE_FILL = "sentinel_lyr_tower_range_fill"
private const val LYR_TOWER_RANGE_LINE = "sentinel_lyr_tower_range_line"
private const val LYR_GNSS_ACCURACY = "sentinel_lyr_gnss_acc"
private const val LYR_GNSS_DOT = "sentinel_lyr_gnss_dot"
private const val LYR_TOWERS_5G = "sentinel_lyr_towers_5g"
private const val LYR_TOWERS_4G = "sentinel_lyr_towers_4g"
private const val LYR_TOWERS_LEGACY = "sentinel_lyr_towers_legacy"
private const val LYR_TOWERS_SELECTED = "sentinel_lyr_towers_selected"
private const val LYR_CELLULAR = "sentinel_lyr_cellular"

@Composable
fun TacticalMapScreen(
    state: SentinelSystemState,
    gnss: GnssEvidence,
    mapLayers: MapLayerSettings,
    mapStyleMode: MapStyleMode,
    styleJson: String,
    openCellIdConfig: OpenCellIdConfig,
    verifiedTowers: List<CachedCellTowerEntity>,
    selectedCellEntity: CellEntity?,
    onSelectCellEntity: (String?) -> Unit,
    onToggleLayer: ((MapLayerSettings) -> MapLayerSettings) -> Unit,
    onSelectMapStyle: (MapStyleMode) -> Unit,
    onNavigateToRadar: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Initialize MapLibre once before instantiating MapView
    remember(context) {
        MapLibre.getInstance(context.applicationContext)
        true
    }

    var mapLibreRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var loadedStyleRef by remember { mutableStateOf<Style?>(null) }
    var showLayerSheet by remember { mutableStateOf(false) }
    var selectedTower by remember { mutableStateOf<CachedCellTowerEntity?>(null) }

    val mapView = remember(context) {
        MapView(context).apply {
            onCreate(null)
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    // Load or switch MapLibre style cleanly
    LaunchedEffect(mapLibreRef, styleJson) {
        val map = mapLibreRef ?: return@LaunchedEffect
        try {
            map.setStyle(Style.Builder().fromJson(styleJson)) { style ->
                if (style.isFullyLoaded) {
                    ensureOverlaySourcesAndLayers(style)
                    loadedStyleRef = style
                    syncOverlayGeoJson(
                        style = style,
                        state = state,
                        verifiedTowers = verifiedTowers,
                        layers = mapLayers,
                        selectedCellId = selectedCellEntity?.id,
                        selectedTower = selectedTower
                    )
                }
            }
        } catch (_: Exception) {
        }
    }

    // Update GeoJSON sources & visibility whenever live telemetry, layer toggles, or selection changes
    LaunchedEffect(loadedStyleRef, state.gps, state.cellEntities, verifiedTowers, mapLayers, selectedCellEntity, selectedTower) {
        val style = loadedStyleRef ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        try {
            syncOverlayGeoJson(
                style = style,
                state = state,
                verifiedTowers = verifiedTowers,
                layers = mapLayers,
                selectedCellId = selectedCellEntity?.id,
                selectedTower = selectedTower
            )
        } catch (_: Exception) {
        }
    }

    // Radar -> Map Synchronization: smoothly fly camera when user taps a located cell
    LaunchedEffect(mapLibreRef, selectedCellEntity?.id) {
        val map = mapLibreRef ?: return@LaunchedEffect
        val coords = selectedCellEntity?.coordinates ?: return@LaunchedEffect
        if (!GeospatialEngine.isValidCoordinate(coords.latitude, coords.longitude)) return@LaunchedEffect
        selectedTower = null
        map.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(coords.latitude, coords.longitude))
                    .zoom(14.5)
                    .build()
            ),
            650
        )
    }

    // Initial center when first GPS fix arrives if no cell selected
    var didInitialCenter by remember { mutableStateOf(false) }
    LaunchedEffect(mapLibreRef, state.gps.latitude, state.gps.longitude) {
        val map = mapLibreRef ?: return@LaunchedEffect
        val lat = state.gps.latitude
        val lon = state.gps.longitude
        if (!didInitialCenter && lat != null && lon != null && GeospatialEngine.isValidCoordinate(lat, lon)) {
            didInitialCenter = true
            map.moveCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder().target(LatLng(lat, lon)).zoom(14.5).build()
                )
            )
        }
    }

    val locatedCells = remember(state.cellEntities, mapLayers) {
        state.cellEntities.filter { cell ->
            val c = cell.coordinates
            c != null &&
                GeospatialEngine.isValidCoordinate(c.latitude, c.longitude) &&
                isCellVisibleByLayer(cell, mapLayers)
        }
    }
    val unlocatedCells = remember(state.cellEntities) {
        state.cellEntities.filter { cell ->
            val c = cell.coordinates
            c == null || !GeospatialEngine.isValidCoordinate(c.latitude, c.longitude)
        }
    }

    val count5g = remember(verifiedTowers) { verifiedTowers.count { it.technology.uppercase() in listOf("NR", "5G") } }
    val count4g = remember(verifiedTowers) { verifiedTowers.count { it.technology.uppercase() in listOf("LTE", "4G") } }
    val countLegacy = remember(verifiedTowers) { verifiedTowers.count { it.technology.uppercase() !in listOf("NR", "5G", "LTE", "4G") } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header + Style Switcher + Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp)
            ) {
                Text(
                    text = "MAPLIBRE TACTICAL MAP",
                    style = MaterialTheme.typography.titleLarge,
                    color = PhosphorTextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val hdg = state.compass.azimuthDegrees?.let { "${it.roundToInt()}°" } ?: "N/A"
                Text(
                    text = "GPS ${if (state.gps.latitude != null) "LOCKED" else "NO FIX"} · SATS ${gnss.satellitesUsedInFix}/${gnss.satellitesInView} · HDG $hdg",
                    style = MaterialTheme.typography.labelSmall,
                    color = PhosphorCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = { showLayerSheet = !showLayerSheet },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("map_layers_toggle_button")
                ) {
                    Icon(Icons.Default.Layers, contentDescription = "Toggle Layers", tint = PhosphorPrimary)
                }
                IconButton(
                    onClick = {
                        val lat = state.gps.latitude
                        val lon = state.gps.longitude
                        if (lat != null && lon != null && GeospatialEngine.isValidCoordinate(lat, lon)) {
                            mapLibreRef?.animateCamera(
                                CameraUpdateFactory.newCameraPosition(
                                    CameraPosition.Builder().target(LatLng(lat, lon)).zoom(15.0).bearing(0.0).build()
                                )
                            )
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("map_recenter_button")
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "Center on GPS", tint = PhosphorCyan)
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("map_refresh_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Telemetry", tint = PhosphorPrimary)
                }
            }
        }

        // Style Switcher + Domain Layer Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MapStyleMode.entries.forEach { mode ->
                FilterChip(
                    selected = mapStyleMode == mode,
                    onClick = { onSelectMapStyle(mode) },
                    label = { Text(mode.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PhosphorCyan.copy(alpha = 0.22f),
                        selectedLabelColor = PhosphorCyan
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("map_style_${mode.name.lowercase()}")
                )
            }
            FilterChip(
                selected = mapLayers.showCellularLayer,
                onClick = { onToggleLayer { it.copy(showCellularLayer = !it.showCellularLayer) } },
                label = { Text("CELL", fontSize = 10.sp, maxLines = 1, softWrap = false) },
                modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 48.dp)
            )
            FilterChip(
                selected = mapLayers.showVerifiedTowersLayer,
                onClick = { onToggleLayer { it.copy(showVerifiedTowersLayer = !it.showVerifiedTowersLayer) } },
                label = { Text("TOWERS (${verifiedTowers.size})", fontSize = 10.sp, maxLines = 1, softWrap = false) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PhosphorSecondaryGreen.copy(alpha = 0.22f),
                    selectedLabelColor = PhosphorSecondaryGreen
                ),
                modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 48.dp)
            )
            FilterChip(
                selected = mapLayers.showGnssLayer,
                onClick = { onToggleLayer { it.copy(showGnssLayer = !it.showGnssLayer) } },
                label = { Text("GNSS", fontSize = 10.sp, maxLines = 1, softWrap = false) },
                modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 48.dp)
            )
            FilterChip(
                selected = mapLayers.showBleLayer,
                onClick = { onToggleLayer { it.copy(showBleLayer = !it.showBleLayer) } },
                label = { Text("BLE", fontSize = 10.sp, maxLines = 1, softWrap = false) },
                modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 48.dp)
            )
            FilterChip(
                selected = mapLayers.showWifiLayer,
                onClick = { onToggleLayer { it.copy(showWifiLayer = !it.showWifiLayer) } },
                label = { Text("WI-FI", fontSize = 10.sp, maxLines = 1, softWrap = false) },
                modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 48.dp)
            )
        }

        if (showLayerSheet) {
            TacticalCard(title = "Radio Tech & Base Station Overlays", icon = Icons.Default.Tune) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = mapLayers.showNr5g,
                        onClick = { onToggleLayer { it.copy(showNr5g = !it.showNr5g) } },
                        label = { Text("5G NR ($count5g)", fontSize = 10.sp, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PhosphorCyan.copy(alpha = 0.22f),
                            selectedLabelColor = PhosphorCyan
                        ),
                        modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = mapLayers.showLte4g,
                        onClick = { onToggleLayer { it.copy(showLte4g = !it.showLte4g) } },
                        label = { Text("4G LTE ($count4g)", fontSize = 10.sp, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PhosphorPrimary.copy(alpha = 0.22f),
                            selectedLabelColor = PhosphorPrimary
                        ),
                        modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = mapLayers.showLegacy2g3g,
                        onClick = { onToggleLayer { it.copy(showLegacy2g3g = !it.showLegacy2g3g) } },
                        label = { Text("2G/3G ($countLegacy)", fontSize = 10.sp, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PhosphorAmber.copy(alpha = 0.22f),
                            selectedLabelColor = PhosphorAmber
                        ),
                        modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = mapLayers.showGpsAccuracyRing,
                        onClick = { onToggleLayer { it.copy(showGpsAccuracyRing = !it.showGpsAccuracyRing) } },
                        label = { Text("GPS RING", fontSize = 10.sp, maxLines = 1, softWrap = false) },
                        modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 48.dp)
                    )
                }
            }
        }

        // Native MapLibre Interactive Viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, PhosphorBorder, RoundedCornerShape(10.dp))
        ) {
            AndroidView(
                factory = {
                    mapView.apply {
                        getMapAsync { map ->
                            mapLibreRef = map
                            map.uiSettings.isCompassEnabled = true
                            map.uiSettings.isRotateGesturesEnabled = true
                            map.uiSettings.isZoomGesturesEnabled = true
                            map.uiSettings.isTiltGesturesEnabled = false
                            map.addOnMapClickListener { point ->
                                // 1. Check if user tapped close to a cached OpenCellID tower
                                val clickedTower = if (mapLayers.showVerifiedTowersLayer) {
                                    verifiedTowers.filter { tower ->
                                        when (tower.technology.uppercase()) {
                                            "NR", "5G" -> mapLayers.showNr5g
                                            "LTE", "4G" -> mapLayers.showLte4g
                                            else -> mapLayers.showLegacy2g3g
                                        }
                                    }.minByOrNull { tower ->
                                        val tLat = tower.latitude ?: return@minByOrNull Double.MAX_VALUE
                                        val tLon = tower.longitude ?: return@minByOrNull Double.MAX_VALUE
                                        GeospatialEngine.haversineDistanceMeters(point.latitude, point.longitude, tLat, tLon)
                                    }
                                } else null

                                // 2. Check if user tapped close to a live located CellEntity
                                val clickedCell = if (mapLayers.showCellularLayer) {
                                    locatedCells.minByOrNull { cell ->
                                        val c = cell.coordinates ?: return@minByOrNull Double.MAX_VALUE
                                        GeospatialEngine.haversineDistanceMeters(point.latitude, point.longitude, c.latitude, c.longitude)
                                    }
                                } else null

                                val towerDist = clickedTower?.let { t ->
                                    if (t.latitude != null && t.longitude != null) {
                                        GeospatialEngine.haversineDistanceMeters(point.latitude, point.longitude, t.latitude, t.longitude)
                                    } else Double.MAX_VALUE
                                } ?: Double.MAX_VALUE

                                val cellDist = clickedCell?.coordinates?.let { c ->
                                    GeospatialEngine.haversineDistanceMeters(point.latitude, point.longitude, c.latitude, c.longitude)
                                } ?: Double.MAX_VALUE

                                if (towerDist <= 650.0 || cellDist <= 650.0) {
                                    if (towerDist <= cellDist && clickedTower != null) {
                                        selectedTower = clickedTower
                                        onSelectCellEntity(null)
                                        clickedTower.latitude?.let { lat ->
                                            clickedTower.longitude?.let { lon ->
                                                map.animateCamera(CameraUpdateFactory.newLatLng(LatLng(lat, lon)), 400)
                                            }
                                        }
                                        return@addOnMapClickListener true
                                    } else if (clickedCell != null) {
                                        selectedTower = null
                                        onSelectCellEntity(clickedCell.id)
                                        return@addOnMapClickListener true
                                    }
                                }
                                selectedTower = null
                                onSelectCellEntity(null)
                                false
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Zoom +/- Floating Controls
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = { mapLibreRef?.animateCamera(CameraUpdateFactory.zoomIn()) },
                    containerColor = PhosphorSurface.copy(alpha = 0.9f),
                    contentColor = PhosphorPrimary,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("map_zoom_in_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Zoom In")
                }
                SmallFloatingActionButton(
                    onClick = { mapLibreRef?.animateCamera(CameraUpdateFactory.zoomOut()) },
                    containerColor = PhosphorSurface.copy(alpha = 0.9f),
                    contentColor = PhosphorPrimary,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("map_zoom_out_button")
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Zoom Out")
                }
            }

            // Live Layer Status HUD
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(PhosphorBgPrimary.copy(alpha = 0.88f))
                    .border(0.6.dp, PhosphorBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text(
                    text = buildString {
                        if (mapLayers.showVerifiedTowersLayer) append("TOWERS:${verifiedTowers.size} (5G:$count5g 4G:$count4g 2G:$countLegacy)  ")
                        if (mapLayers.showCellularLayer) append("CELL:${locatedCells.size} loc/${unlocatedCells.size} RF  ")
                        if (mapLayers.showBleLayer) append("BLE:${state.ble.devices.count { it.rssi != null }}  ")
                        if (mapLayers.showWifiLayer) append("WIFI:${state.wifi.nearbyScans.size}")
                    }.ifBlank { "ALL LAYERS HIDDEN" },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    color = PhosphorPrimary
                )
                if (!openCellIdConfig.apiKeyConfigured) {
                    Text(
                        text = "OpenCellID key unset in Settings · only local cached/device coords plotted",
                        fontSize = 8.sp,
                        color = PhosphorAmber
                    )
                }
            }

            // Attribution Footer (OSM + OpenCellID CC BY-SA 4.0)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(PhosphorBgPrimary.copy(alpha = 0.85f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = openCellIdConfig.attribution,
                    fontSize = 8.sp,
                    color = PhosphorTextSecondary
                )
            }
        }

        // Selected OpenCellID Base Station Tower Detail Card
        if (selectedTower != null) {
            val tower = selectedTower!!
            val geo = GeospatialEngine.distanceAndBearingToCoordinates(state.gps, tower.latitude, tower.longitude)
            val techColor = when (tower.technology.uppercase()) {
                "NR", "5G" -> PhosphorCyan
                "LTE", "4G" -> PhosphorPrimary
                else -> PhosphorAmber
            }
            TacticalCard(
                title = "${tower.technology.uppercase()} BASE STATION · CI ${tower.cellId}",
                icon = Icons.Default.CellTower,
                status = EvidenceStatus.ACTIVE,
                modifier = Modifier.testTag("map_tower_detail_card"),
                action = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                tower.latitude?.let { lat ->
                                    tower.longitude?.let { lon ->
                                        mapLibreRef?.animateCamera(
                                            CameraUpdateFactory.newCameraPosition(
                                                CameraPosition.Builder().target(LatLng(lat, lon)).zoom(15.5).build()
                                            ),
                                            500
                                        )
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("map_tower_center_button")
                        ) {
                            Text("CENTER", color = techColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = { selectedTower = null },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("map_tower_close_button")
                        ) {
                            Text("CLOSE", color = PhosphorAmber, fontSize = 10.sp)
                        }
                    }
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = techColor.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.border(0.5.dp, techColor, RoundedCornerShape(4.dp))
                    ) {
                        Text(
                            text = "${tower.technology.uppercase()} CELL TOWER",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = techColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = "Confidence: ${tower.confidence}",
                        fontSize = 9.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = PhosphorSecondaryGreen
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                TelemetryRow(
                    "Coordinates",
                    if (tower.latitude != null && tower.longitude != null) {
                        "%.5f, %.5f".format(tower.latitude, tower.longitude)
                    } else "UNVERIFIED",
                    accentColor = PhosphorPrimary
                )
                TelemetryRow(
                    "Coverage Range",
                    tower.rangeMeters?.let { "±%.0fm estimated radius (highlighted circle)".format(it) } ?: "UNKNOWN DOMAIN",
                    accentColor = techColor
                )
                TelemetryRow(
                    "Identity Codes",
                    "MCC ${tower.mcc} · MNC ${tower.mnc} · TAC/LAC ${tower.areaCode}${if (tower.technology.uppercase() == "LTE") " · eNodeB ${tower.cellId shr 8}" else ""}"
                )
                TelemetryRow(
                    "Distance & Bearing",
                    geo?.let { "${GeospatialEngine.formatDistanceMeters(it.first)} @ ${it.second.roundToInt()}°" } ?: "AWAITING GPS FIX"
                )
                TelemetryRow(
                    "Measurements",
                    "${tower.samplesCount ?: "--"} verified samples · ${tower.attribution}"
                )
            }
        } else if (selectedCellEntity != null) {
            val geo = GeospatialEngine.distanceAndBearingToCell(state.gps, selectedCellEntity)
            TacticalCard(
                title = "${selectedCellEntity.technology} · Cell ${selectedCellEntity.cellId ?: selectedCellEntity.pci ?: "N/A"}",
                icon = Icons.Default.CellTower,
                status = if (selectedCellEntity.coordinates != null) EvidenceStatus.ACTIVE else EvidenceStatus.ACTIVE_UNVERIFIED,
                action = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = onNavigateToRadar,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("map_focus_radar_button")
                        ) {
                            Text("RADAR", color = PhosphorCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = { onSelectCellEntity(null) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("map_close_detail_button")
                        ) {
                            Text("CLOSE", color = PhosphorAmber, fontSize = 10.sp)
                        }
                    }
                }
            ) {
                TelemetryRow(
                    "Tower Location",
                    selectedCellEntity.coordinates?.let {
                        "%.5f, %.5f (±%.0fm)".format(it.latitude, it.longitude, it.accuracyMeters ?: 0f)
                    } ?: "UNLOCATED RF OBSERVATION (NO FABRICATED COORDS)",
                    accentColor = if (selectedCellEntity.coordinates != null) PhosphorPrimary else PhosphorAmber
                )
                TelemetryRow(
                    "Distance & Bearing",
                    geo?.let { "${GeospatialEngine.formatDistanceMeters(it.first)} @ ${it.second.roundToInt()}°" } ?: "UNAVAILABLE"
                )
                TelemetryRow(
                    "RSRP / RSRQ / SINR",
                    "${selectedCellEntity.rsrp ?: "--"} dBm · ${selectedCellEntity.rsrq ?: "--"} dB · ${selectedCellEntity.sinr ?: "--"} dB"
                )
                SignalHistorySparkline(samples = selectedCellEntity.signalHistory)
            }
        } else if (unlocatedCells.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(PhosphorSurface)
                    .border(0.6.dp, PhosphorBorder, RoundedCornerShape(6.dp))
                    .clickable { onSelectCellEntity(unlocatedCells.first().id) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${unlocatedCells.size} live RF cells observed (tap to inspect unlocated telemetry)",
                    fontSize = 10.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = PhosphorTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                StatusBadge(status = EvidenceStatus.ACTIVE_UNVERIFIED)
            }
        }
    }
}

private fun ensureOverlaySourcesAndLayers(style: Style) {
    if (style.getSource(SRC_GNSS) == null) {
        style.addSource(GeoJsonSource(SRC_GNSS))
    }
    if (style.getSource(SRC_TOWERS_5G) == null) {
        style.addSource(GeoJsonSource(SRC_TOWERS_5G))
    }
    if (style.getSource(SRC_TOWERS_4G) == null) {
        style.addSource(GeoJsonSource(SRC_TOWERS_4G))
    }
    if (style.getSource(SRC_TOWERS_LEGACY) == null) {
        style.addSource(GeoJsonSource(SRC_TOWERS_LEGACY))
    }
    if (style.getSource(SRC_TOWERS_SELECTED) == null) {
        style.addSource(GeoJsonSource(SRC_TOWERS_SELECTED))
    }
    if (style.getSource(SRC_TOWER_RANGE) == null) {
        style.addSource(GeoJsonSource(SRC_TOWER_RANGE))
    }
    if (style.getSource(SRC_CELLULAR) == null) {
        style.addSource(GeoJsonSource(SRC_CELLULAR))
    }

    // 1. Coverage Range Circle (Polygon Fill + Border Line beneath markers)
    if (style.getLayer(LYR_TOWER_RANGE_FILL) == null) {
        style.addLayer(
            FillLayer(LYR_TOWER_RANGE_FILL, SRC_TOWER_RANGE).withProperties(
                PropertyFactory.fillColor(AndroidColor.argb(35, 0, 229, 255)),
                PropertyFactory.fillOpacity(0.35f)
            )
        )
    }
    if (style.getLayer(LYR_TOWER_RANGE_LINE) == null) {
        style.addLayer(
            LineLayer(LYR_TOWER_RANGE_LINE, SRC_TOWER_RANGE).withProperties(
                PropertyFactory.lineColor(AndroidColor.rgb(0, 229, 255)),
                PropertyFactory.lineWidth(1.8f)
            )
        )
    }

    // 2. GNSS Layers
    if (style.getLayer(LYR_GNSS_ACCURACY) == null) {
        style.addLayer(
            CircleLayer(LYR_GNSS_ACCURACY, SRC_GNSS).withProperties(
                PropertyFactory.circleRadius(20f),
                PropertyFactory.circleColor(AndroidColor.argb(45, 0, 217, 255)),
                PropertyFactory.circleStrokeColor(AndroidColor.rgb(0, 217, 255)),
                PropertyFactory.circleStrokeWidth(1.2f)
            )
        )
    }
    if (style.getLayer(LYR_GNSS_DOT) == null) {
        style.addLayer(
            CircleLayer(LYR_GNSS_DOT, SRC_GNSS).withProperties(
                PropertyFactory.circleRadius(6.5f),
                PropertyFactory.circleColor(AndroidColor.rgb(0, 217, 255)),
                PropertyFactory.circleStrokeColor(AndroidColor.WHITE),
                PropertyFactory.circleStrokeWidth(2f)
            )
        )
    }

    // 3. Base Station Tower Marker Layers (5G NR, 4G LTE, Legacy 2G/3G)
    if (style.getLayer(LYR_TOWERS_5G) == null) {
        style.addLayer(
            CircleLayer(LYR_TOWERS_5G, SRC_TOWERS_5G).withProperties(
                PropertyFactory.circleRadius(7.5f),
                PropertyFactory.circleColor(AndroidColor.rgb(0, 229, 255)), // Cyan 5G
                PropertyFactory.circleStrokeColor(AndroidColor.rgb(5, 8, 6)),
                PropertyFactory.circleStrokeWidth(2.0f)
            )
        )
    }
    if (style.getLayer(LYR_TOWERS_4G) == null) {
        style.addLayer(
            CircleLayer(LYR_TOWERS_4G, SRC_TOWERS_4G).withProperties(
                PropertyFactory.circleRadius(7.0f),
                PropertyFactory.circleColor(AndroidColor.rgb(0, 255, 102)), // Phosphor Green 4G
                PropertyFactory.circleStrokeColor(AndroidColor.rgb(5, 8, 6)),
                PropertyFactory.circleStrokeWidth(1.8f)
            )
        )
    }
    if (style.getLayer(LYR_TOWERS_LEGACY) == null) {
        style.addLayer(
            CircleLayer(LYR_TOWERS_LEGACY, SRC_TOWERS_LEGACY).withProperties(
                PropertyFactory.circleRadius(6.5f),
                PropertyFactory.circleColor(AndroidColor.rgb(255, 179, 0)), // Amber 2G/3G
                PropertyFactory.circleStrokeColor(AndroidColor.rgb(5, 8, 6)),
                PropertyFactory.circleStrokeWidth(1.6f)
            )
        )
    }
    if (style.getLayer(LYR_TOWERS_SELECTED) == null) {
        style.addLayer(
            CircleLayer(LYR_TOWERS_SELECTED, SRC_TOWERS_SELECTED).withProperties(
                PropertyFactory.circleRadius(13.0f),
                PropertyFactory.circleColor(AndroidColor.argb(55, 0, 229, 255)),
                PropertyFactory.circleStrokeColor(AndroidColor.rgb(0, 229, 255)),
                PropertyFactory.circleStrokeWidth(2.5f)
            )
        )
    }

    // 4. Live Located Cellular Observations Layer
    if (style.getLayer(LYR_CELLULAR) == null) {
        style.addLayer(
            CircleLayer(LYR_CELLULAR, SRC_CELLULAR).withProperties(
                PropertyFactory.circleRadius(8.5f),
                PropertyFactory.circleColor(AndroidColor.rgb(183, 255, 0)),
                PropertyFactory.circleStrokeColor(AndroidColor.rgb(5, 8, 6)),
                PropertyFactory.circleStrokeWidth(2f)
            )
        )
    }
}

private fun syncOverlayGeoJson(
    style: Style,
    state: SentinelSystemState,
    verifiedTowers: List<CachedCellTowerEntity>,
    layers: MapLayerSettings,
    selectedCellId: String?,
    selectedTower: CachedCellTowerEntity?
) {
    // 1. GNSS Layer
    val gpsLat = state.gps.latitude
    val gpsLon = state.gps.longitude
    val gnssFeatures = if (
        layers.showGnssLayer &&
        gpsLat != null &&
        gpsLon != null &&
        GeospatialEngine.isValidCoordinate(gpsLat, gpsLon)
    ) {
        listOf(Feature.fromGeometry(Point.fromLngLat(gpsLon, gpsLat)))
    } else emptyList()
    style.getSourceAs<GeoJsonSource>(SRC_GNSS)?.setGeoJson(FeatureCollection.fromFeatures(gnssFeatures))
    style.getLayer(LYR_GNSS_ACCURACY)?.setProperties(
        PropertyFactory.visibility(if (layers.showGnssLayer && layers.showGpsAccuracyRing) Property.VISIBLE else Property.NONE)
    )
    style.getLayer(LYR_GNSS_DOT)?.setProperties(
        PropertyFactory.visibility(if (layers.showGnssLayer) Property.VISIBLE else Property.NONE)
    )

    // 2. Selected Coverage Range Circle (Geodesic Polygon)
    val centerLat = selectedTower?.latitude ?: state.cellEntities.find { it.id == selectedCellId }?.coordinates?.latitude
    val centerLon = selectedTower?.longitude ?: state.cellEntities.find { it.id == selectedCellId }?.coordinates?.longitude
    val radiusMeters = (selectedTower?.rangeMeters ?: state.cellEntities.find { it.id == selectedCellId }?.coordinates?.accuracyMeters ?: 400f).toDouble()

    val rangeFeatures = if (centerLat != null && centerLon != null && radiusMeters > 0.0 && GeospatialEngine.isValidCoordinate(centerLat, centerLon)) {
        val ringCoords = GeospatialEngine.generateGeodesicCirclePolygon(centerLat, centerLon, radiusMeters)
        if (ringCoords.isNotEmpty()) {
            val pts = ringCoords.map { (lon, lat) -> Point.fromLngLat(lon, lat) }
            val polygon = Polygon.fromLngLats(listOf(pts))
            listOf(Feature.fromGeometry(polygon))
        } else emptyList()
    } else emptyList()
    style.getSourceAs<GeoJsonSource>(SRC_TOWER_RANGE)?.setGeoJson(FeatureCollection.fromFeatures(rangeFeatures))
    val showRange = rangeFeatures.isNotEmpty()
    style.getLayer(LYR_TOWER_RANGE_FILL)?.setProperties(
        PropertyFactory.visibility(if (showRange) Property.VISIBLE else Property.NONE)
    )
    style.getLayer(LYR_TOWER_RANGE_LINE)?.setProperties(
        PropertyFactory.visibility(if (showRange) Property.VISIBLE else Property.NONE)
    )

    // 3. Cached Verified Cell Towers by Technology Layer
    if (layers.showVerifiedTowersLayer) {
        val validTowers = verifiedTowers.filter {
            val lat = it.latitude
            val lon = it.longitude
            lat != null && lon != null && GeospatialEngine.isValidCoordinate(lat, lon)
        }

        // 5G NR Towers
        val features5g = if (layers.showNr5g) {
            validTowers.filter { it.technology.uppercase() in listOf("NR", "5G") }
                .map { Feature.fromGeometry(Point.fromLngLat(it.longitude!!, it.latitude!!)) }
        } else emptyList()
        style.getSourceAs<GeoJsonSource>(SRC_TOWERS_5G)?.setGeoJson(FeatureCollection.fromFeatures(features5g))

        // 4G LTE Towers
        val features4g = if (layers.showLte4g) {
            validTowers.filter { it.technology.uppercase() in listOf("LTE", "4G") }
                .map { Feature.fromGeometry(Point.fromLngLat(it.longitude!!, it.latitude!!)) }
        } else emptyList()
        style.getSourceAs<GeoJsonSource>(SRC_TOWERS_4G)?.setGeoJson(FeatureCollection.fromFeatures(features4g))

        // 2G / 3G Legacy Towers
        val featuresLegacy = if (layers.showLegacy2g3g) {
            validTowers.filter { it.technology.uppercase() !in listOf("NR", "5G", "LTE", "4G") }
                .map { Feature.fromGeometry(Point.fromLngLat(it.longitude!!, it.latitude!!)) }
        } else emptyList()
        style.getSourceAs<GeoJsonSource>(SRC_TOWERS_LEGACY)?.setGeoJson(FeatureCollection.fromFeatures(featuresLegacy))
    } else {
        style.getSourceAs<GeoJsonSource>(SRC_TOWERS_5G)?.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
        style.getSourceAs<GeoJsonSource>(SRC_TOWERS_4G)?.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
        style.getSourceAs<GeoJsonSource>(SRC_TOWERS_LEGACY)?.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
    }

    // Selected Tower Halo Ring
    val selectedTowerFeature = if (selectedTower?.latitude != null && selectedTower.longitude != null) {
        listOf(Feature.fromGeometry(Point.fromLngLat(selectedTower.longitude!!, selectedTower.latitude!!)))
    } else emptyList()
    style.getSourceAs<GeoJsonSource>(SRC_TOWERS_SELECTED)?.setGeoJson(FeatureCollection.fromFeatures(selectedTowerFeature))
    style.getLayer(LYR_TOWERS_SELECTED)?.setProperties(
        PropertyFactory.visibility(if (selectedTowerFeature.isNotEmpty()) Property.VISIBLE else Property.NONE)
    )

    // 4. Live Located Cellular Observations Layer
    val cellFeatures = if (layers.showCellularLayer) {
        state.cellEntities.filter { isCellVisibleByLayer(it, layers) }.mapNotNull { cell ->
            val c = cell.coordinates ?: return@mapNotNull null
            if (!GeospatialEngine.isValidCoordinate(c.latitude, c.longitude)) return@mapNotNull null
            Feature.fromGeometry(Point.fromLngLat(c.longitude, c.latitude)).apply {
                addStringProperty("id", cell.id)
                addBooleanProperty("selected", cell.id == selectedCellId)
            }
        }
    } else emptyList()
    style.getSourceAs<GeoJsonSource>(SRC_CELLULAR)?.setGeoJson(FeatureCollection.fromFeatures(cellFeatures))
}

private fun isCellVisibleByLayer(cell: CellEntity, layers: MapLayerSettings): Boolean {
    if (!layers.showCellularLayer) return false
    if (cell.registered && !layers.showServingCell) return false
    if (!cell.registered && !layers.showNeighbors) return false
    return when (cell.technology) {
        "NR" -> layers.showNr5g
        "LTE" -> layers.showLte4g
        else -> layers.showLegacy2g3g
    }
}
