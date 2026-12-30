package dev.rodrigo.hzmonitor

import androidx.compose.ui.test.*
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
