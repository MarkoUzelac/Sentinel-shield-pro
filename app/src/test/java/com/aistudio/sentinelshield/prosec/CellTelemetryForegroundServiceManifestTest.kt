package com.aistudio.sentinelshield.prosec

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CellTelemetryForegroundServiceManifestTest {

    @Test
    fun cellularTelemetryServiceUsesLocationOnlyForegroundType() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES
        )
        val permissions = packageInfo.requestedPermissions?.toSet().orEmpty()

        assertTrue(Manifest.permission.ACCESS_FINE_LOCATION in permissions)
        assertTrue(Manifest.permission.READ_PHONE_NUMBERS in permissions)
        assertTrue(Manifest.permission.ACCESS_COARSE_LOCATION in permissions)
        assertTrue(Manifest.permission.READ_PHONE_STATE in permissions)
        assertTrue(Manifest.permission.FOREGROUND_SERVICE_LOCATION in permissions)
        assertFalse(Manifest.permission.FOREGROUND_SERVICE_DATA_SYNC in permissions)

        val serviceInfo = context.packageManager.getServiceInfo(
            ComponentName(context, com.aistudio.sentinelshield.prosec.telemetry.CellTelemetryService::class.java),
            0
        )
        assertFalse(serviceInfo.exported)
        assertTrue(
            serviceInfo.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION != 0
        )
        assertEquals(
            0,
            serviceInfo.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
    }
}
