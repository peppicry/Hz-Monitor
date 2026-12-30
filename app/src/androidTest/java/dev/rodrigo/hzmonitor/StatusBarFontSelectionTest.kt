package dev.rodrigo.hzmonitor

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.graphics.drawable.Icon
import android.view.Display
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import dev.rodrigo.hzmonitor.model.ServicePhase
import dev.rodrigo.hzmonitor.notification.MonitorNotification
import dev.rodrigo.hzmonitor.notification.StatusBarIcons
import dev.rodrigo.hzmonitor.settings.*
import dev.rodrigo.hzmonitor.util.RateFormat
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.RuleChain

class StatusBarFontSelectionTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)).around(compose)

    @Test fun selectingFontsUpdatesTheRunningNotificationAndSurvivesActivityRecreation() {
        val graph = compose.activity.appGraph
        val original = graph.settings.state.value
        val manager = compose.activity.getSystemService(NotificationManager::class.java)
        fun capture(name: String) {
            compose.waitForIdle()
            InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(300, 5_000)
            TestScreenshots.capture(name)
        }
        fun openPicker() {
            compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("status_font_selector"))
            compose.onNodeWithTag("status_font_selector").performScrollTo().performClick()
            compose.onNodeWithTag("status_font_options").assertIsDisplayed()
        }
        fun choose(font: StatusBarFont) {
            openPicker()
            compose.onNodeWithTag("status_font_option_${font.name}").performScrollTo().performClick()
            compose.onNodeWithTag("status_font_options").assertDoesNotExist()
            compose.waitUntil(5_000) {
                val rate = graph.display.state.value.snapshot?.logicalRefreshRate
                val icon = manager.activeNotifications.singleOrNull { it.id == MonitorNotification.ID }
                    ?.notification?.smallIcon ?: return@waitUntil false
                val integerRate = RateFormat.number(rate).toIntOrNull()?.let { it in 1..999 } == true
                val dynamic = integerRate &&
                    (font == StatusBarFont.ANTON || RateFormat.iconRate(rate) == null)
                if (dynamic) icon.type == Icon.TYPE_BITMAP
                else icon.type == Icon.TYPE_RESOURCE &&
                    icon.resId == StatusBarIcons.resourceFor(rate, font)
            }
            assertEquals(font, graph.settings.state.value.statusBarFont)
            assertEquals(graph.settings.state.value, SettingsStore(compose.activity).state.value)
        }
        try {
            compose.runOnIdle { graph.controller.stop("font_test_setup") }
            compose.waitUntil(5_000) { graph.runtime.state.value.phase == ServicePhase.STOPPED }
            compose.runOnIdle {
                graph.settings.update { it.copy(autoStart = false, theme = ThemeMode.LIGHT,
                    statusBarFont = StatusBarFont.CURRENT) }
                graph.controller.start("font_test")
            }
            compose.waitUntil(10_000) { graph.runtime.state.value.phase == ServicePhase.RUNNING &&
                graph.display.state.value.snapshot?.powerState == Display.STATE_ON }
            val startedAt = graph.runtime.state.value.startedAtMillis
            compose.onNodeWithText(testString(R.string.hz_nav_settings)).performClick()
            for (theme in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                compose.runOnIdle { graph.settings.update { it.copy(theme = theme) } }
                openPicker()
                capture("font-picker-${theme.name.lowercase()}")
                compose.onNodeWithText(testString(R.string.close)).performClick()
                for (font in StatusBarFont.entries) {
                    choose(font)
                    val notification = manager.activeNotifications.single { it.id == MonitorNotification.ID }.notification
                    assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
                    assertTrue(graph.settings.state.value.monitorRequested)
                    assertEquals(ServicePhase.RUNNING, graph.runtime.state.value.phase)
                    assertEquals(startedAt, graph.runtime.state.value.startedAtMillis)
                    capture("font-${font.storageKey}-${theme.name.lowercase()}")
                }
            }
            choose(StatusBarFont.KALAM_BOLD)
            compose.activityRule.scenario.recreate()
            openPicker()
            compose.onNodeWithTag("status_font_option_KALAM_BOLD").performScrollTo().assertIsSelected()
            compose.onNodeWithText(testString(R.string.close)).performClick()
            assertEquals(startedAt, graph.runtime.state.value.startedAtMillis)
            choose(StatusBarFont.CURRENT)
        } finally {
            compose.runOnIdle { graph.controller.stop("font_test_cleanup") }
            compose.waitUntil(5_000) { graph.runtime.state.value.phase == ServicePhase.STOPPED }
            compose.runOnIdle { graph.settings.update { original.copy(monitorRequested = false) } }
        }
    }
}
