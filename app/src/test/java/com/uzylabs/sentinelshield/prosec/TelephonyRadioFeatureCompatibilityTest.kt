package com.uzylabs.sentinelshield.prosec

import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.uzylabs.sentinelshield.prosec.telemetry.CellularRepository
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class TelephonyRadioFeatureCompatibilityApi32Test {

    @Test
    fun android12UsesLegacyTelephonyFeatureForCellInfoCapability() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        shadowOf(context.packageManager).addSystemFeature(PackageManager.FEATURE_TELEPHONY)

        assertTrue(CellularRepository(context).hasTelephonyRadioAccess())
    }

    @Test
    fun android12WithoutTelephonyFeatureReportsUnsupportedHardware() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        assertFalse(CellularRepository(context).hasTelephonyRadioAccess())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TelephonyRadioFeatureCompatibilityApi33Test {

    @Test
    fun android13RequiresExplicitRadioAccessFeature() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        shadowOf(context.packageManager).addSystemFeature(PackageManager.FEATURE_TELEPHONY)

        assertFalse(CellularRepository(context).hasTelephonyRadioAccess())
    }

    @Test
    fun android13AcceptsRadioAccessFeature() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        shadowOf(context.packageManager).addSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS)

        assertTrue(CellularRepository(context).hasTelephonyRadioAccess())
    }
}
