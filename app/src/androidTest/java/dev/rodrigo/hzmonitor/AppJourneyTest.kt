package dev.rodrigo.hzmonitor

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.rule.GrantPermissionRule
import dev.rodrigo.hzmonitor.settings.ColorPalette
import dev.rodrigo.hzmonitor.model.ServicePhase
import dev.rodrigo.hzmonitor.notification.MonitorNotification
import dev.rodrigo.hzmonitor.settings.ThemeMode
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

class AppJourneyTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)).around(compose)

    @Test fun navigationThemesAndPermissionOptions() {
        compose.runOnIdle { compose.activity.appGraph.settings.update { it.copy(theme = ThemeMode.LIGHT, palette = ColorPalette.ORIGINAL) } }
        compose.onNodeWithTag("current_reading").assertIsDisplayed()
        val appBar = compose.onNodeWithTag("app_top_bar")
        appBar.assertIsDisplayed()
        compose.onNodeWithText("Hz Monitor").assertIsDisplayed()
        listOf("Monitor", testString(R.string.hz_nav_control), testString(R.string.hz_nav_settings)).forEach { title ->
            compose.onNode(hasText(title) and hasClickAction()).assertIsDisplayed()
        }
        compose.onNode(hasText("Monitor") and hasClickAction()).assertIsSelected()
        compose.onNodeWithText("Monitoramento inteligente").assertDoesNotExist()
        compose.onNodeWithText("Lab").assertDoesNotExist()
        screenshot("home-light")
        compose.runOnIdle { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        compose.waitUntil(10_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
        compose.onNodeWithTag("current_reading").assertIsDisplayed()
        compose.onNodeWithText("Hz Monitor").assertIsDisplayed()
        compose.onNodeWithText(testString(R.string.session_stats)).assertIsDisplayed()
        screenshot("home-landscape")
        // Read after the orientation change has settled, including the cutout and status bar.
        val barBounds = appBar.getBoundsInRoot()
        val gaugeBounds = compose.onNodeWithTag("current_reading").getBoundsInRoot()
        assertTrue(gaugeBounds.bottom <= compose.onNodeWithTag("app_screen_content").getBoundsInRoot().bottom)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(testString(R.string.status_show)))
        compose.onNodeWithText(testString(R.string.status_show)).assertIsDisplayed()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(testString(R.string.screen_info)))
        assertEquals(barBounds, appBar.getBoundsInRoot())
        compose.runOnIdle { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        compose.waitUntil(10_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT }
        compose.onNodeWithText(testString(R.string.hz_nav_control)).performClick()
        compose.onNodeWithText(testString(R.string.screen_info)).assertDoesNotExist()
        compose.onNodeWithText("Taxa reportada").assertDoesNotExist()
        compose.onNodeWithText("Shizuku").assertDoesNotExist()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("open_app_profiles"))
        compose.onNodeWithTag("open_app_profiles").assertIsDisplayed()
        compose.onNodeWithText("Modos do painel").assertDoesNotExist()
        compose.onNode(hasScrollToNodeAction()).performScrollToIndex(0)
        screenshot("control-light")
        compose.runOnIdle { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        compose.waitUntil(10_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
        compose.onNodeWithText(testString(R.string.screen_info)).assertDoesNotExist()
        compose.onNodeWithText("Shizuku").assertDoesNotExist()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("open_app_profiles"))
        compose.onNodeWithTag("open_app_profiles").assertIsDisplayed()
        compose.onNodeWithText(testString(R.string.display_controls)).assertIsDisplayed()
        screenshot("control-landscape")
        compose.runOnIdle { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        compose.waitUntil(10_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("open_app_profiles"))
        compose.onNodeWithTag("open_app_profiles").performClick()
        compose.onNodeWithText(testString(R.string.search_apps)).assertIsDisplayed()
        compose.onNodeWithText("Acesso").assertDoesNotExist()
        screenshot("apps-light")
        compose.onNodeWithContentDescription(testString(R.string.hz_back_to_control)).performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("open_app_profiles"))
        compose.onNodeWithTag("open_app_profiles").assertIsDisplayed()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("open_screen_configuration"))
        compose.onNodeWithTag("open_screen_configuration").performClick()
        compose.onNodeWithText(testString(R.string.current_config)).assertIsDisplayed()
        screenshot("resolution-light")
        compose.onNodeWithContentDescription(testString(R.string.hz_back_to_control)).performClick()
        compose.onNodeWithText(testString(R.string.hz_nav_settings)).performClick()
        compose.onNodeWithText(testString(R.string.x_shortcuts)).assertIsDisplayed()
        screenshot("preferences-light")
        compose.onNodeWithText("Monitor ativo").assertDoesNotExist()
        compose.onNodeWithText(testString(R.string.status_show)).assertDoesNotExist()
        compose.openCategory("PALETTE")
        compose.onNodeWithText(testString(R.string.font_app)).assertIsDisplayed()
        compose.onNodeWithText("Manrope").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("status_font_selector").performScrollTo().assertIsDisplayed()
        screenshot("appearance-light")
        compose.openCategory("ACCESS")
        compose.onNodeWithText(testString(R.string.notifications)).performScrollTo().assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithText(testString(R.string.battery)).performScrollTo().assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithText(testString(R.string.usage_access)).performScrollTo().assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithText("Shizuku").performScrollTo().assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithText(testString(R.string.app_profiles)).assertDoesNotExist()
        compose.onNodeWithText("Diagnóstico").assertDoesNotExist()
        screenshot("settings-light")
        compose.runOnIdle { compose.activity.appGraph.settings.update { it.copy(theme = ThemeMode.DARK) } }
        compose.runOnIdle {
            val window = compose.activity.window
            assertFalse(androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                .isAppearanceLightStatusBars)
        }
        screenshot("settings-dark")
        compose.onNodeWithTag("close_category").performClick()
        compose.onNode(hasText("Monitor") and hasClickAction()).performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToIndex(0)
        screenshot("home-dark")
        compose.onNodeWithText(testString(R.string.hz_nav_control)).performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToIndex(0)
        screenshot("control-dark")
    }

    @Test fun foregroundLifecycleAndRapidRestartKeepOneMinimalNotification() {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(testString(R.string.status_show)))
        compose.onNodeWithText(testString(R.string.status_show)).performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.activity.appGraph.runtime.state.value.phase == ServicePhase.RUNNING }
        val manager = compose.activity.getSystemService(NotificationManager::class.java)
        compose.waitUntil(5_000) { manager.activeNotifications.count { it.id == MonitorNotification.ID } == 1 }
        val notification = manager.activeNotifications.single { it.id == MonitorNotification.ID }.notification
        assertTrue(notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString().endsWith(" Hz"))
        assertNull(notification.extras.getCharSequence(Notification.EXTRA_TEXT))
        assertTrue(notification.actions.isNullOrEmpty())
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertEquals(ServicePhase.RUNNING, compose.activity.appGraph.runtime.state.value.phase)
        assertEquals(1, manager.activeNotifications.count { it.id == MonitorNotification.ID })
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        repeat(3) {
            compose.runOnIdle {
                compose.activity.appGraph.controller.stop("instrumented_stop")
                compose.activity.appGraph.controller.start("instrumented_rapid_start")
            }
            compose.waitUntil(5_000) { compose.activity.appGraph.runtime.state.value.phase == ServicePhase.STOPPED }
            // NotificationManager processes cancellation asynchronously after Service.onDestroy.
            compose.waitUntil(5_000) { manager.activeNotifications.none { it.id == MonitorNotification.ID } }
            if (it < 2) {
                compose.runOnIdle { compose.activity.appGraph.controller.start("instrumented_start") }
                compose.waitUntil(5_000) { compose.activity.appGraph.runtime.state.value.phase == ServicePhase.RUNNING }
            }
        }
    }

    private fun screenshot(name: String) {
        compose.waitForIdle()
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(300, 5_000)
        TestScreenshots.capture(name, expectedDark = name.endsWith("dark"),
            sheet = name.startsWith("settings-") || name.startsWith("appearance-"))
    }
}
