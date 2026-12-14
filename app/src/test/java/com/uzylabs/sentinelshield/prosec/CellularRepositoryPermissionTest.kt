package com.uzylabs.sentinelshield.prosec

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.uzylabs.sentinelshield.prosec.telemetry.CellularRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CellularRepositoryPermissionTest {

    @Test
    fun cellInfoRequestIsNotRejectedSolelyForMissingPhoneState() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        shadowOf(context.packageManager).addSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS)
        val app = shadowOf(context as Application)
        app.grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        app.denyPermissions(Manifest.permission.READ_PHONE_STATE)

        // Robolectric does not emulate a real modem. This verifies that the request
        // reaches the hardware/API result path instead of being rejected for phone state.
        val snapshot = CellularRepository(context).getCellularSnapshot()

        assertNotEquals("fine_location_permission_missing", snapshot.provenance)
        assertNotEquals("runtime_permission_missing", snapshot.provenance)
        assertTrue("SIM metadata must remain unavailable without READ_PHONE_STATE", snapshot.subscriptions.isEmpty())
    }

    @Test
    fun fineLocationPermissionRemainsRequiredForCellInfo() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        shadowOf(context.packageManager).addSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS)
        val app = shadowOf(context as Application)
        app.grantPermissions(Manifest.permission.READ_PHONE_STATE)
        app.denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

        val snapshot = CellularRepository(context).getCellularSnapshot()

        assertEquals("fine_location_permission_missing", snapshot.provenance)
        assertTrue(snapshot.cells.isEmpty())
        assertTrue(snapshot.subscriptions.isEmpty())
    }
}
