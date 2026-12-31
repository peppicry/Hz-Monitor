package dev.rodrigo.hzmonitor

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import dev.rodrigo.hzmonitor.settings.ThemeMode
import dev.rodrigo.hzmonitor.ui.Facet
import dev.rodrigo.hzmonitor.ui.RateHero
import dev.rodrigo.hzmonitor.ui.tones
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.junit4.createComposeRule
import dev.rodrigo.hzmonitor.display.RefreshRateSpan
import dev.rodrigo.hzmonitor.display.RefreshStatisticsSnapshot
import dev.rodrigo.hzmonitor.settings.AppSettings
import dev.rodrigo.hzmonitor.ui.HzTheme
import dev.rodrigo.hzmonitor.ui.RefreshStatisticsCard
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class RefreshStatisticsUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun gaugeKeepsTheReadingImmediateAndStopsMovingAtRest() {
        val value = mutableStateOf("10")
        val enabled = mutableStateOf(true)
        val modes = listOf(10f, 60f, 119.99f, 120f)
        compose.setContent {
            HzTheme(AppSettings(theme = ThemeMode.AMOLED, motion = enabled.value)) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding()) {
                        RateHero(value.value, availableRates = modes, maxGaugeHz = 120f)
                    }
                }
            }
        }
        compose.waitForIdle()
        val gauge = compose.onNodeWithTag("current_reading")
        val bounds = gauge.fetchSemanticsNode().boundsInRoot
        compose.mainClock.autoAdvance = false
        try {
            for (motion in listOf(true, false)) {
                compose.runOnIdle { enabled.value = motion }
                for (reading in listOf("60", "120", "119.99", "10")) {
                    compose.runOnIdle { value.value = reading }
                    compose.mainClock.advanceTimeByFrame()
                    gauge.assertContentDescriptionEquals("$reading hertz")
                    assertEquals(bounds, gauge.fetchSemanticsNode().boundsInRoot)
                    compose.mainClock.advanceTimeBy(if (motion) 350L else 32L)
                    val settled = gauge.captureToImage().asAndroidBitmap()
                    compose.mainClock.advanceTimeBy(600)
                    val later = gauge.captureToImage().asAndroidBitmap()
                    assertTrue("Unexpected motion at rest for $reading", settled.sameAs(later))
                }
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun emptyStateDoesNotDisplayInventedZeroHzAndCannotReset() {
        compose.setContent { HzTheme(AppSettings()) {
            RefreshStatisticsCard(RefreshStatisticsSnapshot(), onReset = {})
        } }
        compose.onNodeWithText(testString(R.string.session_stats)).assertIsDisplayed()
        compose.onNodeWithText(testString(R.string.history)).performClick()
        compose.onNodeWithText(testString(R.string.history_empty)).assertIsDisplayed()
        compose.onNodeWithTag("refresh_statistics_chart").assertDoesNotExist()
        compose.onAllNodesWithText("—", useUnmergedTree = true).assertCountEquals(3)
        compose.onNodeWithTag("reset_statistics").assertIsNotEnabled()
        compose.onNodeWithText("0 Hz").assertDoesNotExist()
    }

    @Test fun historyIsCollapsedInitiallyAndCanBeExpandedWithoutAnOverlay() {
        compose.setContent { HzTheme(AppSettings()) {
            RefreshStatisticsCard(RefreshStatisticsSnapshot(
                minimumHz = 60f, averageHz = 90.0, maximumHz = 120f, active = true,
                windowStartMillis = 0, windowEndMillis = 60_000L,
                history = listOf(RefreshRateSpan(0, 30_000L, 60f),
                    RefreshRateSpan(40_000L, 60_000L, 120f))), onReset = {})
        } }
        compose.onNodeWithTag("refresh_statistics_chart").assertDoesNotExist()
        compose.onNodeWithText(testString(R.string.history)).performClick()
        compose.onNodeWithTag("refresh_statistics_chart").assertIsDisplayed()
        compose.onNodeWithText("−60 s").assertIsDisplayed()
        compose.onNodeWithText(testString(R.string.now)).assertIsDisplayed()
        compose.onNodeWithText(testString(R.string.hide_history)).performClick()
        compose.onNodeWithTag("refresh_statistics_chart").assertDoesNotExist()
    }

    @Test fun chartRendersStepsAndLeavesMissingSamplesBlank() {
        val history = listOf(
            RefreshRateSpan(0, 7_000, 60f),
            RefreshRateSpan(7_000, 15_000, 120f),
            RefreshRateSpan(15_000, 22_000, 90f),
            RefreshRateSpan(22_000, 27_000, 60f),
            RefreshRateSpan(33_000, 39_000, 120f),
            RefreshRateSpan(39_000, 47_000, 60f),
            RefreshRateSpan(47_000, 53_000, 90f),
            RefreshRateSpan(53_000, 60_000, 119.88f),
        )
        val mean = history.sumOf { (it.endMillis - it.startMillis) * it.hz.toDouble() } / 54_000
        val snapshot = RefreshStatisticsSnapshot(60f, mean, 120f, 54_000, true, 0, 60_000, history)
        var stroke = Color.Unspecified
        compose.setContent {
            HzTheme(AppSettings(theme = ThemeMode.AMOLED)) {
                stroke = tones(Facet.MONITOR).accent
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
                        RateHero("119.88", maxGaugeHz = 120f, availableRates = listOf(60f, 90f, 119.88f, 120f))
                        RefreshStatisticsCard(snapshot, onReset = {})
                    }
                }
            }
        }
        compose.onNodeWithText(testString(R.string.history)).performScrollTo().performClick()
        val chart = compose.onNodeWithTag("refresh_statistics_chart").performScrollTo().assertIsDisplayed()
        val pixels = chart.captureToImage().toPixelMap()
        val pad = with(compose.density) { 4.dp.toPx() }
        fun inkAt(second: Int): List<Int> {
            val x = (pad + (pixels.width - 2 * pad) * second / 60f).toInt()
            return (0 until pixels.height).filter { pixels[x, it].toArgb() == stroke.toArgb() }
        }
        // Check the rendered line, including a discontinuity and a vertical transition.
        assertTrue(inkAt(30).isEmpty())
        assertTrue(inkAt(7).size > pixels.height / 3)
        for ((second, ratio) in listOf(4 to .5f, 11 to 0f, 17 to .25f, 55 to .001f)) {
            val row = pad + (pixels.height - 2 * pad) * ratio
            val painted = inkAt(second)
            assertTrue(painted.isNotEmpty() && painted.all { kotlin.math.abs(it - row) <= pad })
        }
        TestScreenshots.capture("chart-sample-amoled", expectedDark = true)
    }

    @Test fun resetActionCallsOnlyTheProvidedStatisticsCallback() {
        var resets = 0
        compose.setContent { HzTheme(AppSettings()) {
            RefreshStatisticsCard(RefreshStatisticsSnapshot(minimumHz = 60f,
                averageHz = 60.0, maximumHz = 60f, active = true), onReset = { resets++ })
        } }
        compose.onNodeWithContentDescription(testString(R.string.reset_stats)).performClick()
        compose.runOnIdle { assertEquals(1, resets) }
    }
}
