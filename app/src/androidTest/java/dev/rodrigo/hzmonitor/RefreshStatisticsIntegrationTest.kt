package dev.rodrigo.hzmonitor

import android.Manifest
import android.app.NotificationManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.rule.GrantPermissionRule
import dev.rodrigo.hzmonitor.model.ServicePhase
import dev.rodrigo.hzmonitor.notification.MonitorNotification
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

class RefreshStatisticsIntegrationTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)).around(compose)

    @Test fun resetWhileRunningPreservesMonitorSettingsAndNotification() {
        val graph = compose.activity.appGraph
        val manager = compose.activity.getSystemService(NotificationManager::class.java)
        val originalSettings = graph.settings.state.value
        try {
            compose.runOnIdle { graph.controller.start("test_statistics_start") }
            compose.waitUntil(10_000) { graph.runtime.state.value.phase == ServicePhase.RUNNING }
            compose.waitUntil(5_000) { manager.activeNotifications.any { it.id == MonitorNotification.ID } }
            compose.onNodeWithTag("reset_statistics").performScrollTo().assertIsEnabled()
            lateinit var before: dev.rodrigo.hzmonitor.model.ServiceState
            lateinit var settingsBefore: dev.rodrigo.hzmonitor.settings.AppSettings
            compose.runOnIdle {
                before = graph.runtime.state.value
                settingsBefore = graph.settings.state.value
                assertTrue(graph.display.statistics.snapshot().active)
            }
            compose.onNodeWithTag("reset_statistics").performClick()
            compose.runOnIdle {
                assertEquals(before, graph.runtime.state.value)
                assertEquals(settingsBefore, graph.settings.state.value)
                assertTrue(graph.display.state.value.observing)
                assertTrue(graph.display.statistics.snapshot().active)
                assertEquals(1, manager.activeNotifications.count { it.id == MonitorNotification.ID })
            }
            compose.onNodeWithText(testString(R.string.history)).performScrollTo().performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag("refresh_statistics_chart").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("refresh_statistics_chart").performScrollTo().assertIsDisplayed()
            TestScreenshots.capture("refresh-statistics-expanded")
        } finally {
            compose.runOnIdle { graph.controller.stop("test_statistics_cleanup") }
            compose.waitUntil(5_000) { graph.runtime.state.value.phase == ServicePhase.STOPPED }
            compose.runOnIdle { graph.settings.update { originalSettings.copy(monitorRequested = false) } }
        }
    }
}
