package com.uzylabs.sentinelshield.prosec

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ImsiScannerTileServiceManifestTest {

    @Test
    fun quickSettingsTileIsExportedOnlyThroughSystemBindingPermission() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = context.packageManager.getServiceInfo(
            ComponentName(
                context,
                com.uzylabs.sentinelshield.prosec.telemetry.ImsiScannerTileService::class.java
            ),
            0
        )

        assertTrue(info.exported)
        assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE", info.permission)
        assertTrue(TileService::class.java.isAssignableFrom(
            com.uzylabs.sentinelshield.prosec.telemetry.ImsiScannerTileService::class.java
        ))
    }
}
