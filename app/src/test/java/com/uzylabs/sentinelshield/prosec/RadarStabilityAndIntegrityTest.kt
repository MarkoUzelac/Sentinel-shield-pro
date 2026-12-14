package com.uzylabs.sentinelshield.prosec

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorManager
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.uzylabs.sentinelshield.prosec.data.local.CachedCellTowerEntity
import com.uzylabs.sentinelshield.prosec.data.local.SentinelDatabase
import com.uzylabs.sentinelshield.prosec.model.BleDeviceItem
import com.uzylabs.sentinelshield.prosec.model.BleEvidence
import com.uzylabs.sentinelshield.prosec.model.CellCoordinates
import com.uzylabs.sentinelshield.prosec.model.CellEntity
import com.uzylabs.sentinelshield.prosec.model.CellEvidence
import com.uzylabs.sentinelshield.prosec.model.CellularSnapshot
import com.uzylabs.sentinelshield.prosec.model.CompassEvidence
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.GpsEvidence
import com.uzylabs.sentinelshield.prosec.model.LocationVerificationStatus
import com.uzylabs.sentinelshield.prosec.model.NetworkEvidence
import com.uzylabs.sentinelshield.prosec.model.RfBandScanSummary
import com.uzylabs.sentinelshield.prosec.model.SentinelSystemState
import com.uzylabs.sentinelshield.prosec.model.VpnEvidence
import com.uzylabs.sentinelshield.prosec.model.WifiEvidence
import com.uzylabs.sentinelshield.prosec.model.WifiScanItem
import com.uzylabs.sentinelshield.prosec.repositories.CellTowerRepository
import com.uzylabs.sentinelshield.prosec.telemetry.CellularRepository
import com.uzylabs.sentinelshield.prosec.telemetry.CompassSensorCollector
import com.uzylabs.sentinelshield.prosec.telemetry.GeospatialEngine
import com.uzylabs.sentinelshield.prosec.telemetry.LocationCollector
import com.uzylabs.sentinelshield.prosec.telemetry.RfBandScannerService
import com.uzylabs.sentinelshield.prosec.telemetry.SentinelTelemetryRepository
import com.uzylabs.sentinelshield.prosec.ui.components.RfBandScannerCard
import com.uzylabs.sentinelshield.prosec.ui.components.evaluateRfScanReadiness
import com.uzylabs.sentinelshield.prosec.ui.screens.RadarScreen
import com.uzylabs.sentinelshield.prosec.ui.screens.buildRadarObservations
import com.uzylabs.sentinelshield.prosec.ui.screens.selectPlottedRadarTargets
import com.uzylabs.sentinelshield.prosec.ui.theme.MyApplicationTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.lang.reflect.Constructor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RadarStabilityAndIntegrityTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var sentinelDatabase: SentinelDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        sentinelDatabase = Room.inMemoryDatabaseBuilder(context, SentinelDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        sentinelDatabase.close()
    }

    @Test
    fun geospatialEngine_rejectsNonFiniteAntipodalAndStaleCoordinatesSafely() {
        assertFalse(GeospatialEngine.isValidCoordinate(Double.NaN, 15.98))
        assertFalse(GeospatialEngine.isValidCoordinate(45.8, Double.POSITIVE_INFINITY))
        assertFalse(GeospatialEngine.isValidCoordinate(90.001, 0.0))
        assertFalse(GeospatialEngine.isValidCoordinate(0.0, -180.001))
        assertTrue(GeospatialEngine.isValidCoordinate(45.815, 15.9819))

        // Antipodal points must remain finite (1.0 - a clamped cleanly)
        val antipodalMeters = GeospatialEngine.haversineDistanceMeters(0.0, 0.0, 0.0, 180.0)
        assertTrue(antipodalMeters.isFinite() && antipodalMeters > 20_000_000.0)
        assertEquals(0.0, GeospatialEngine.haversineDistanceMeters(Double.NaN, 0.0, 45.0, 15.0), 0.0)

        // formatDistanceMeters guards NaN, Infinity, and negatives
        assertEquals("UNAVAILABLE", GeospatialEngine.formatDistanceMeters(Double.NaN))
        assertEquals("UNAVAILABLE", GeospatialEngine.formatDistanceMeters(Double.POSITIVE_INFINITY))
        assertEquals("UNAVAILABLE", GeospatialEngine.formatDistanceMeters(-5.0))
        assertEquals("420 m", GeospatialEngine.formatDistanceMeters(420.0))

        val locatedCell = CellEntity(
            id = "LTE_219_01_100_555",
            cellId = 555L,
            technology = "LTE",
            registered = true,
            mcc = "219",
            mnc = "01",
            areaCode = 100,
            pci = 12,
            signalDbm = -78,
            coordinates = CellCoordinates(45.820, 15.990, 500f, "room_cached", "OpenCellID"),
            locationVerificationStatus = LocationVerificationStatus.VERIFIED_EXTERNAL,
            lastObservationTimestamp = "2026-12-14T10:00:00Z",
            provenance = "device_observed_cell_info"
        )

        val staleGps = GpsEvidence(
            capturedAt = "2026-12-14T09:00:00Z",
            status = EvidenceStatus.STALE,
            provenance = "stale_fix",
            freshnessMs = 400_000L,
            latitude = 45.815,
            longitude = 15.9819
        )
        assertNull(GeospatialEngine.distanceAndBearingToCell(staleGps, locatedCell))

        val unavailableGps = staleGps.copy(status = EvidenceStatus.UNAVAILABLE)
        assertNull(GeospatialEngine.distanceAndBearingToCell(unavailableGps, locatedCell))

        val activeGps = staleGps.copy(status = EvidenceStatus.ACTIVE, freshnessMs = 1_000L)
        val geo = GeospatialEngine.distanceAndBearingToCell(activeGps, locatedCell)
        assertNotNull(geo)
        assertTrue(geo!!.first.isFinite() && geo.first > 0.0)
        assertTrue(geo.second.isFinite() && geo.second in 0f..360f)
    }

    @Test
    fun radarObservations_neverSynthesizeCoordinatesOrBearingsForUnlocatedWifiOrBle() {
        val gps = GpsEvidence(
            capturedAt = "2026-12-14T10:00:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "fused",
            freshnessMs = 500L,
            latitude = 45.8150,
            longitude = 15.9819
        )
        val verifiedCell = CellEntity(
            id = "LTE_219_01_10_1001",
            cellId = 1001L,
            technology = "LTE",
            registered = true,
            mcc = "219",
            mnc = "01",
            areaCode = 10,
            pci = 11,
            signalDbm = -80,
            coordinates = CellCoordinates(45.8190, 15.9850, 350f, "verified", "OpenCellID"),
            locationVerificationStatus = LocationVerificationStatus.VERIFIED_EXTERNAL,
            lastObservationTimestamp = "2026-12-14T10:00:00Z",
            provenance = "device_observed_cell_info"
        )
        val unlocatedCell = CellEntity(
            id = "NR_219_01_10_2002",
            cellId = 2002L,
            technology = "NR",
            registered = false,
            mcc = "219",
            mnc = "01",
            areaCode = 10,
            pci = 22,
            signalDbm = -95,
            coordinates = null,
            locationVerificationStatus = LocationVerificationStatus.UNVERIFIED_UNKNOWN,
            lastObservationTimestamp = "2026-12-14T10:00:00Z",
            provenance = "device_observed_cell_info"
        )
        val wifi = WifiEvidence(
            capturedAt = "2026-12-14T10:00:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "wifi_scan",
            freshnessMs = 200L,
            nearbyScans = listOf(WifiScanItem("CorpNet", "00:11:22:33:44:55", -54, 5180, "[WPA2]"))
        )
        val ble = BleEvidence(
            capturedAt = "2026-12-14T10:00:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "ble_scan",
            freshnessMs = 200L,
            isBluetoothEnabled = true,
            devices = listOf(BleDeviceItem("Beacon-A", "AA:BB:CC:DD:EE:FF", -67, "NONE", "LE", 1000L))
        )

        val observations = buildRadarObservations(
            cellEntities = listOf(verifiedCell, unlocatedCell),
            wifi = wifi,
            ble = ble,
            gps = gps
        )
        assertEquals(4, observations.size)

        val plotted = selectPlottedRadarTargets(observations)
        assertEquals(1, plotted.size)
        assertEquals("cell_LTE_219_01_10_1001", plotted.single().id)

        val unlocatedObs = observations.first { it.id == "cell_NR_219_01_10_2002" }
        assertFalse(unlocatedObs.isLocationVerified)
        assertNull(unlocatedObs.angleDegrees)
        assertNull(unlocatedObs.distanceNormalized)
        assertNull(unlocatedObs.distanceMeters)

        val wifiObs = observations.first { it.category == "WIFI" }
        assertFalse(wifiObs.isLocationVerified)
        assertNull(wifiObs.angleDegrees)
        assertNull(wifiObs.distanceNormalized)

        val bleObs = observations.first { it.category == "BLE" }
        assertFalse(bleObs.isLocationVerified)
        assertNull(bleObs.angleDegrees)
        assertNull(bleObs.distanceNormalized)

        // Render RadarScreen with NaN compass azimuth and unlocated entities — must not crash
        val stateWithNanCompass = SentinelSystemState(
            cellular = CellularSnapshot(capturedAt = "2026-12-14T10:00:00Z", status = EvidenceStatus.ACTIVE, provenance = "test", freshnessMs = 0L),
            gps = gps,
            wifi = wifi,
            ble = ble,
            network = NetworkEvidence(capturedAt = "2026-12-14T10:00:00Z", status = EvidenceStatus.ACTIVE, provenance = "test", freshnessMs = 0L),
            vpn = VpnEvidence(capturedAt = "2026-12-14T10:00:00Z", status = EvidenceStatus.UNAVAILABLE, provenance = "test", freshnessMs = null),
            cellEntities = listOf(verifiedCell, unlocatedCell),
            compass = CompassEvidence(azimuthDegrees = Float.NaN, status = EvidenceStatus.UNAVAILABLE, isHardwareSensorAvailable = false)
        )

        composeRule.setContent {
            MyApplicationTheme {
                RadarScreen(
                    state = stateWithNanCompass,
                    selectedCellEntity = verifiedCell,
                    selectedObservation = plotted.single(),
                    activeFilter = "ALL",
                    onSelectCellEntity = {},
                    onSelectObservation = {},
                    onSetFilter = {},
                    onNavigateToMap = {},
                    onRefresh = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("radar_screen_root").assertIsDisplayed()
        composeRule.onNodeWithTag("radar_canvas").assertIsDisplayed()
    }

    @Test
    fun rfBandScannerCard_deniedPermissionCallbackNeverStartsScanAndShowsDiagnostic() {
        val shadowApp = shadowOf(context as Application)
        shadowApp.denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS
        )
        Settings.Secure.putInt(context.contentResolver, Settings.Secure.LOCATION_MODE, Settings.Secure.LOCATION_MODE_HIGH_ACCURACY)

        var startScanCalled = 0
        val deniedRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?
            ) {
                if (contract is ActivityResultContracts.RequestMultiplePermissions) {
                    @Suppress("UNCHECKED_CAST")
                    val perms = input as Array<String>
                    val result = perms.associateWith { false }
                    dispatchResult(requestCode, result)
                }
            }
        }

        val activityWithDeniedRegistry = object : androidx.activity.result.ActivityResultRegistryOwner {
            override val activityResultRegistry: ActivityResultRegistry = deniedRegistry
        }

        composeRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(
                    androidx.activity.compose.LocalActivityResultRegistryOwner provides activityWithDeniedRegistry
                ) {
                    RfBandScannerCard(
                        summary = RfBandScanSummary(status = EvidenceStatus.UNAVAILABLE),
                        onStartScan = { startScanCalled++ },
                        onStopScan = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Tapping SCAN BANDS triggers RequestMultiplePermissions which denies -> onStartScan MUST NOT run
        composeRule.onNodeWithTag("rf_band_scan_button").performClick()
        composeRule.waitForIdle()

        assertEquals(0, startScanCalled)
        composeRule.onNodeWithTag("rf_band_permission_diagnostic").assertIsDisplayed()
        composeRule.onNodeWithText("LOCATION PERMISSION REQUIRED").assertIsDisplayed()
    }

    @Test
    fun rfBandScannerCard_showsLocationDisabledCauseAndRfServiceGuardsMissingPermission() {
        val shadowApp = shadowOf(context as Application)
        shadowApp.grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        Settings.Secure.putInt(context.contentResolver, Settings.Secure.LOCATION_MODE, Settings.Secure.LOCATION_MODE_OFF)

        val readiness = evaluateRfScanReadiness(context)
        assertTrue(readiness.hasLocationPermission)
        assertFalse(readiness.isLocationServicesEnabled)
        assertFalse(readiness.canStartLocationForegroundScan)

        var startScanCalled = 0
        composeRule.setContent {
            MyApplicationTheme {
                RfBandScannerCard(
                    summary = RfBandScanSummary(status = EvidenceStatus.UNAVAILABLE),
                    onStartScan = { startScanCalled++ },
                    onStopScan = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rf_band_scan_button").performClick()
        composeRule.waitForIdle()

        assertEquals(0, startScanCalled)
        composeRule.onNodeWithTag("rf_band_permission_diagnostic").assertIsDisplayed()
        composeRule.onNodeWithText("LOCATION SERVICES DISABLED").assertIsDisplayed()

        // Calling RfBandScannerService.startScan directly with permission denied must never crash and records specific diagnostic
        shadowApp.denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        RfBandScannerService.startScan(context)
        val note = SentinelTelemetryRepository.getInstance(context).rfBandScanSummary.value.diagnosticNote
        assertNotNull(note)
        assertTrue(note!!.contains("ACCESS_FINE_LOCATION"))
    }

    @Test
    fun cellularRepository_decouplesReadPhoneStateAndChecksApiSpecificTelephonyFeatures() {
        val shadowApp = shadowOf(context as Application)
        val shadowPm = shadowOf(context.packageManager)

        // API 24-32 uses FEATURE_TELEPHONY; API 33+ uses FEATURE_TELEPHONY_RADIO_ACCESS
        shadowPm.setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
        shadowPm.setSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS, false)

        val cellularRepo = CellularRepository(context)
        assertTrue(cellularRepo.hasTelephonyHardware(context.packageManager, sdkInt = Build.VERSION_CODES.R))
        assertFalse(cellularRepo.hasTelephonyHardware(context.packageManager, sdkInt = Build.VERSION_CODES.TIRAMISU))

        // Without telephony hardware on API 33+, snapshot returns telephony_hardware_unsupported
        shadowApp.grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowApp.denyPermissions(Manifest.permission.READ_PHONE_STATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val unsupportedSnap = cellularRepo.getCellularSnapshot()
            assertEquals(EvidenceStatus.UNAVAILABLE, unsupportedSnap.status)
            assertEquals("telephony_hardware_unsupported", unsupportedSnap.provenance)
        }

        // Enable API 33+ telephony radio access while READ_PHONE_STATE remains DENIED
        shadowPm.setSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS, true)
        assertTrue(cellularRepo.hasTelephonyHardware(context.packageManager, sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE))
        val cellWithoutPhoneState = cellularRepo.getCellularSnapshot()
        // Should NOT fail with permission error just because READ_PHONE_STATE is denied
        assertTrue(
            cellWithoutPhoneState.provenance == "no_cells_in_range" ||
                cellWithoutPhoneState.provenance == "device_observed_cell_info"
        )
        assertTrue(cellWithoutPhoneState.subscriptions.isEmpty())

        // Without location permission, must report missing location specifically
        shadowApp.denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        val missingLocSnap = cellularRepo.getCellularSnapshot()
        assertEquals("runtime_permission_missing_location", missingLocSnap.provenance)
    }

    @Test
    fun compassAndLocationCollectors_handleMissingHardwareNanEventsAndLocationOffSafely() {
        val repo = SentinelTelemetryRepository.getInstance(context)
        val compass = CompassSensorCollector(context, repo)

        // Idempotent start/stop even when Robolectric has no hardware rotation/mag sensors
        compass.start()
        val initialCompass = repo.compassEvidence.value
        assertEquals(EvidenceStatus.UNAVAILABLE, initialCompass.status)
        assertFalse(initialCompass.isHardwareSensorAvailable)

        // Inject NaN SensorEvent — must be silently ignored without crashing or emitting NaN
        val constructor: Constructor<SensorEvent> = SensorEvent::class.java.getDeclaredConstructor(Int::class.javaPrimitiveType)
        constructor.isAccessible = true
        val nanEvent = constructor.newInstance(3)
        nanEvent.values[0] = Float.NaN
        nanEvent.values[1] = 0f
        nanEvent.values[2] = 0f
        nanEvent.accuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH
        compass.onSensorChanged(nanEvent)
        val afterNan = repo.compassEvidence.value
        assertTrue(afterNan.azimuthDegrees == null || afterNan.azimuthDegrees!!.isFinite())
        compass.stop()
        compass.stop()

        // LocationCollector with denied permission and location OFF emits UNAVAILABLE cleanly
        val shadowApp = shadowOf(context as Application)
        shadowApp.denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        Settings.Secure.putInt(context.contentResolver, Settings.Secure.LOCATION_MODE, Settings.Secure.LOCATION_MODE_OFF)

        val locationCollector = LocationCollector(context)
        locationCollector.startListening()
        assertEquals(EvidenceStatus.UNAVAILABLE, locationCollector.gpsEvidence.value.status)
        assertNull(locationCollector.gpsEvidence.value.latitude)

        shadowApp.grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        locationCollector.startListening()
        assertEquals(EvidenceStatus.UNAVAILABLE, locationCollector.gpsEvidence.value.status)
        assertEquals("location_services_disabled_in_android_settings", locationCollector.gpsEvidence.value.provenance)
        locationCollector.stopListening()
    }

    @Test
    fun cellTowerRepository_externalLookupOptInDisabledByDefaultAndCacheWorksWhenRevoked() = runBlocking {
        val repo = CellTowerRepository(
            context = context,
            cachedTowerDao = sentinelDatabase.cachedCellTowerDao(),
            evidenceLogDao = sentinelDatabase.evidenceLogDao()
        )
        // Ensure explicit consent defaults to false
        assertFalse(repo.isExternalLookupConsentedAsync())

        // Seed Room cache entry
        val cellKey = "LTE_219_01_10_777"
        sentinelDatabase.cachedCellTowerDao().upsertTower(
            CachedCellTowerEntity(
                cellKey = cellKey,
                mcc = "219",
                mnc = "01",
                areaCode = 10,
                cellId = 777L,
                technology = "LTE",
                latitude = 45.812,
                longitude = 15.978,
                rangeMeters = 300f,
                samplesCount = 12,
                confidence = "VERIFIED_DATABASE_LOCATION",
                attribution = "OpenCellID CC BY-SA 4.0",
                fetchedAtMs = System.currentTimeMillis()
            )
        )

        // Toggle consent ON then revoke it -> cache remains readable, external lookup remains blocked
        repo.setExternalLookupConsent(true)
        assertTrue(repo.isExternalLookupConsentedAsync())
        repo.setExternalLookupConsent(false)
        assertFalse(repo.isExternalLookupConsentedAsync())
        assertEquals("OPT_IN_REVOKED", repo.config.value.lastSyncStatus)

        val cachedCoords = repo.findCachedCoordinates(cellKey)
        assertNotNull(cachedCoords)
        assertEquals(45.812, cachedCoords!!.latitude, 0.0001)

        // Uncached tower when consent is revoked must return null and stay OPT_IN_DISABLED
        val uncached = CellEvidence(
            technology = "LTE",
            registered = true,
            mcc = "219",
            mnc = "01",
            cellId = 888999L,
            areaCode = 10,
            pci = 42,
            signalDbm = -85,
            signalLevel = 3
        )
        val resolvedUncached = repo.resolveAndCache("LTE_219_01_10_888999", uncached)
        assertNull(resolvedUncached)
        assertEquals("OPT_IN_DISABLED", repo.config.value.lastSyncStatus)
    }
}
