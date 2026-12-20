package com.uzylabs.sentinelshield.prosec

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import com.uzylabs.sentinelshield.prosec.data.local.ForensicDataExporter
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.telemetry.CellInfoIngestionEngine
import com.uzylabs.sentinelshield.prosec.telemetry.CellularRepository
import com.uzylabs.sentinelshield.prosec.telemetry.SubscriptionIngestionManager
import com.uzylabs.sentinelshield.prosec.telemetry.SubscriptionReadResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TelephonyIngestionAndHardeningTest {

    private lateinit var context: Context
    private lateinit var subscriptionManager: SubscriptionIngestionManager
    private lateinit var engine: CellInfoIngestionEngine
    private lateinit var repository: CellularRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        subscriptionManager = SubscriptionIngestionManager(context)
        engine = CellInfoIngestionEngine(context, subscriptionManager)
        repository = CellularRepository(context, subscriptionManager, engine)
    }

    @Test
    fun subscriptionIngestionManager_enforcesHardwareAndPhoneStatePermissionsWithoutMockData() {
        val shadowApp = shadowOf(context as Application)
        val shadowPm = shadowOf(context.packageManager)

        shadowPm.setSystemFeature(PackageManager.FEATURE_TELEPHONY, false)
        shadowPm.setSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS, false)
        val unsupported = subscriptionManager.readActiveSubscriptions()
        assertTrue(unsupported is SubscriptionReadResult.Unavailable)
        assertEquals(
            SubscriptionIngestionManager.PROVENANCE_HARDWARE_UNSUPPORTED,
            (unsupported as SubscriptionReadResult.Unavailable).provenance
        )
        assertFalse(subscriptionManager.registerSubscriptionsChangedListener {})

        shadowPm.setSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS, true)
        shadowApp.denyPermissions(Manifest.permission.READ_PHONE_STATE)
        val missingPerm = subscriptionManager.readActiveSubscriptions()
        assertTrue(missingPerm is SubscriptionReadResult.Unavailable)
        assertEquals(
            SubscriptionIngestionManager.PROVENANCE_MISSING_PHONE_STATE,
            (missingPerm as SubscriptionReadResult.Unavailable).provenance
        )
        assertFalse(subscriptionManager.registerSubscriptionsChangedListener {})

        shadowApp.grantPermissions(Manifest.permission.READ_PHONE_STATE)
        val noSims = subscriptionManager.readActiveSubscriptions()
        assertTrue(noSims is SubscriptionReadResult.Unavailable)
        assertEquals(
            SubscriptionIngestionManager.PROVENANCE_NO_ACTIVE_SUBSCRIPTIONS,
            (noSims as SubscriptionReadResult.Unavailable).provenance
        )
        subscriptionManager.unregisterSubscriptionsChangedListener()
        subscriptionManager.unregisterSubscriptionsChangedListener()
    }

    @Test
    fun cellInfoIngestionEngine_tracksStrictPermissionLocationAndErrorProvenance() {
        val shadowApp = shadowOf(context as Application)
        val shadowPm = shadowOf(context.packageManager)

        shadowPm.setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
        shadowPm.setSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS, true)
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.LOCATION_MODE,
            Settings.Secure.LOCATION_MODE_HIGH_ACCURACY
        )

        // API 29+ requires ACCESS_FINE_LOCATION; COARSE alone must NOT unlock CellInfo
        shadowApp.denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowApp.grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        assertFalse(engine.hasLocationPermissionForCellInfo(sdkInt = Build.VERSION_CODES.Q))
        assertTrue(engine.hasLocationPermissionForCellInfo(sdkInt = Build.VERSION_CODES.P))

        val missingLocSnapshot = repository.getCellularSnapshot()
        assertEquals(EvidenceStatus.UNAVAILABLE, missingLocSnapshot.status)
        assertEquals(CellInfoIngestionEngine.PROVENANCE_MISSING_LOCATION, missingLocSnapshot.provenance)
        assertTrue(missingLocSnapshot.cells.isEmpty())

        // Grant FINE_LOCATION while Location Services are OFF -> location_services_disabled
        shadowApp.grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowApp.denyPermissions(Manifest.permission.READ_PHONE_STATE)
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.LOCATION_MODE,
            Settings.Secure.LOCATION_MODE_OFF
        )
        val readinessOff = engine.evaluateReadiness()
        assertTrue(readinessOff.hasLocationPermissionForCellInfo)
        assertFalse(readinessOff.isLocationServicesEnabled)
        assertEquals(CellInfoIngestionEngine.PROVENANCE_LOCATION_DISABLED, readinessOff.blockingProvenance)

        val locOffSnapshot = repository.getCellularSnapshot()
        assertEquals(EvidenceStatus.UNAVAILABLE, locOffSnapshot.status)
        assertEquals(CellInfoIngestionEngine.PROVENANCE_LOCATION_DISABLED, locOffSnapshot.provenance)
        assertTrue(locOffSnapshot.cells.isEmpty())

        // Turn Location ON with READ_PHONE_STATE still denied -> reads cleanly without mock cells
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.LOCATION_MODE,
            Settings.Secure.LOCATION_MODE_HIGH_ACCURACY
        )
        val readinessOn = engine.evaluateReadiness()
        assertNull(readinessOn.blockingProvenance)
        assertTrue(readinessOn.canRequestActiveModemScan)

        val cleanSnapshot = repository.getCellularSnapshot()
        assertEquals(EvidenceStatus.UNAVAILABLE, cleanSnapshot.status)
        assertEquals(CellInfoIngestionEngine.PROVENANCE_NO_CELLS_IN_RANGE, cleanSnapshot.provenance)
        assertTrue(cleanSnapshot.subscriptions.isEmpty())
        assertTrue(cleanSnapshot.cells.isEmpty())

        // Error-code provenance mapping
        assertEquals(
            "cell_info_update_timeout",
            CellInfoIngestionEngine.mapCellInfoUpdateErrorProvenance(TelephonyManager.CellInfoCallback.ERROR_TIMEOUT)
        )
        assertEquals(
            "cell_info_update_modem_error",
            CellInfoIngestionEngine.mapCellInfoUpdateErrorProvenance(TelephonyManager.CellInfoCallback.ERROR_MODEM_ERROR)
        )
        assertEquals(
            "cell_info_update_error_99",
            CellInfoIngestionEngine.mapCellInfoUpdateErrorProvenance(99)
        )
    }

    @Test
    fun manifest_disablesCleartextTraffic() {
        val flags = context.applicationInfo.flags
        assertEquals(0, flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC)
    }

    @Test
    fun forensicDataExporter_writesCompanionSha256ManifestAndVerifiedNonCircularMetadata() = runBlocking {
        val exporter = ForensicDataExporter(context)
        val csv = exporter.exportCsv(emptyList(), emptyList())
        assertTrue(csv.verified)
        assertTrue(csv.fileSizeBytes > 0L)
        val csvShaFile = checkNotNull(csv.sha256File)
        assertTrue(csvShaFile.exists())
        val csvManifestLine = csvShaFile.readText().trim()
        assertEquals("${csv.sha256Checksum}  ${csv.file.name}", csvManifestLine)

        val json = exporter.exportJson(emptyList(), emptyList())
        assertTrue(json.verified)
        assertTrue(json.fileSizeBytes > 0L)
        val jsonShaFile = checkNotNull(json.sha256File)
        assertTrue(jsonShaFile.exists())
        val jsonManifestLine = jsonShaFile.readText().trim()
        assertEquals("${json.sha256Checksum}  ${json.file.name}", jsonManifestLine)
        assertFalse(json.file.readText().contains("\"sha256Checksum\""))
    }
}
