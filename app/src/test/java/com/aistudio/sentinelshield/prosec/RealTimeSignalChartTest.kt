package com.aistudio.sentinelshield.prosec

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.aistudio.sentinelshield.prosec.model.SignalTelemetrySample
import com.aistudio.sentinelshield.prosec.ui.components.RealTimeSignalChartCard
import com.aistudio.sentinelshield.prosec.ui.theme.MyApplicationTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RealTimeSignalChartTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun realTimeSignalChart_rendersExplicitEmptyStateWithoutMockData() {
        composeRule.setContent {
            MyApplicationTheme {
                RealTimeSignalChartCard(
                    samples = emptyList(),
                    isLiveActive = false
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("realtime_signal_chart_card").assertIsDisplayed()
        composeRule.onNodeWithTag("signal_chart_empty_state").assertIsDisplayed()
        listOf(
            "signal_chart_filter_all",
            "signal_chart_filter_cellular",
            "signal_chart_filter_wifi",
            "signal_chart_filter_ble"
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .assertHeightIsAtLeast(48.dp)
                .assertWidthIsAtLeast(48.dp)
        }
    }

    @Test
    fun realTimeSignalChart_plotsIncomingTelemetryAndRespectsDomainFilters() {
        val samples = listOf(
            SignalTelemetrySample(
                timestampMs = 1_700_000_001_000L,
                capturedAt = "2026-11-27T01:15:00Z",
                cellularDbm = -94,
                wifiRssi = -58,
                blePeakRssi = null,
                technology = "LTE"
            ),
            SignalTelemetrySample(
                timestampMs = 1_700_000_004_000L,
                capturedAt = "2026-11-27T01:15:03Z",
                cellularDbm = -88,
                wifiRssi = -54,
                blePeakRssi = null,
                technology = "NR"
            )
        )

        composeRule.setContent {
            MyApplicationTheme {
                RealTimeSignalChartCard(
                    samples = samples,
                    isLiveActive = true
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("signal_chart_canvas").assertIsDisplayed()
        composeRule.onNodeWithText("LIVE · 2").assertIsDisplayed()

        // Switch to WI-FI filter -> real Wi-Fi data is displayed
        composeRule.onNodeWithTag("signal_chart_filter_wifi").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("signal_chart_canvas").assertIsDisplayed()
        composeRule.onNodeWithText("-58 dBm").assertIsDisplayed()
        composeRule.onNodeWithText("-56 dBm").assertIsDisplayed()

        // Switch to BLE filter -> no BLE RSSI exists, so empty state displays cleanly
        composeRule.onNodeWithTag("signal_chart_filter_ble").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("signal_chart_empty_state").assertIsDisplayed()
    }
}
