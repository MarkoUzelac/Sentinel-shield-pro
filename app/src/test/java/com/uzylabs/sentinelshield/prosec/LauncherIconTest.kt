package com.uzylabs.sentinelshield.prosec

import android.content.Context
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.VectorDrawable
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LauncherIconTest {
    private fun launcherIcons(): List<AdaptiveIconDrawable> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round).map {
            context.getDrawable(it) as AdaptiveIconDrawable
        }
    }

    @Test
    @Config(qualifiers = "night-xxxhdpi")
    fun darkModeUsesRadarEvenAtExactBitmapDensity() {
        for (icon in launcherIcons()) {
            assertTrue(icon.foreground is VectorDrawable)
            assertTrue(icon.monochrome is VectorDrawable)
        }
    }

    @Test
    @Config(qualifiers = "notnight-mdpi")
    fun lightModeKeepsShieldButProvidesThemedRadar() {
        for (icon in launcherIcons()) {
            assertTrue(icon.foreground is BitmapDrawable)
            assertTrue(icon.monochrome is VectorDrawable)
        }
    }
}
