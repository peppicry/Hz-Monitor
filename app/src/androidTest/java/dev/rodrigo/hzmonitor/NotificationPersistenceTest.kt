package dev.rodrigo.hzmonitor

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Notification
import android.app.NotificationManager
import android.graphics.Rect
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.Display
import android.os.Build
import android.hardware.display.DisplayManager
import dev.rodrigo.hzmonitor.model.DisplayModeInfo
import dev.rodrigo.hzmonitor.model.DisplaySnapshot
import android.view.MotionEvent
import android.view.InputDevice
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import dev.rodrigo.hzmonitor.model.ServicePhase
import dev.rodrigo.hzmonitor.notification.MonitorNotification
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import java.io.File

class NotificationPersistenceTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)).around(compose)

    @Test fun notificationTitleDistinguishesDisplayPowerAndMissingReadings() {
        val graph = compose.activity.appGraph
        val mode = DisplayModeInfo(1, 1080, 2340, 120f)
        val snapshot = DisplaySnapshot(0, "Test", 120f, mode, listOf(mode), Display.STATE_ON)
        fun title(value: DisplaySnapshot?): String = graph.notification.build(value,
            graph.settings.state.value).extras.getCharSequence(Notification.EXTRA_TITLE).toString()
        assertEquals("120 Hz", title(snapshot))
        assertEquals(testString(R.string.screen_off), title(snapshot.copy(powerState = Display.STATE_OFF)))
        assertEquals(testString(R.string.screen_idle), title(snapshot.copy(powerState = Display.STATE_DOZE)))
        assertEquals(testString(R.string.rate_unknown), title(snapshot.copy(logicalRefreshRate = null)))
        assertEquals(testString(R.string.rate_unknown), title(null))
    }

    @Test fun repositoryPreservesThePlatformsSeamlessAlternatives() {
        val graph = compose.activity.appGraph
        compose.runOnIdle {
            graph.display.refresh("test_alternative_rates")
            val platform = checkNotNull(compose.activity.getSystemService(DisplayManager::class.java)
                .getDisplay(Display.DEFAULT_DISPLAY))
            val recorded = checkNotNull(graph.display.state.value.snapshot)
            for (mode in platform.supportedModes) {
                val alternatives = if (Build.VERSION.SDK_INT >= 31)
                    mode.alternativeRefreshRates.toList() else emptyList()
                assertEquals(alternatives, recorded.supportedModes.single { it.id == mode.modeId }.alternativeRefreshRates)
            }
        }
    }

    @Test fun singleSwitchStartsAndStopsTheNumericNotificationAndForegroundObservation() {
        val graph = compose.activity.appGraph
        val manager = compose.activity.getSystemService(NotificationManager::class.java)
        val original = graph.settings.state.value
        try {
            compose.runOnIdle {
                graph.controller.stop("test_single_control_setup")
                graph.settings.update { it.copy(autoStart = false) }
            }
            compose.waitUntil(5_000) { graph.runtime.state.value.phase == ServicePhase.STOPPED }
            compose.onNodeWithText("Monitor ativo").assertDoesNotExist()
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(testString(R.string.status_show)))
            compose.onNodeWithText(testString(R.string.status_show)).performScrollTo().assertIsOff().performClick()
            compose.waitUntil(10_000) { graph.runtime.state.value.phase == ServicePhase.RUNNING }
            compose.onNodeWithText(testString(R.string.status_show)).assertIsOn()
            compose.waitUntil(5_000) {
                manager.activeNotifications.singleOrNull { it.id == MonitorNotification.ID }
                    ?.notification?.smallIcon?.resId?.let { it != R.drawable.ic_hz_generic } == true
            }
            compose.waitUntil(5_000) { graph.diagnostics.state.value.notificationPresent }
            assertTrue(graph.settings.state.value.monitorRequested)
            compose.onNodeWithText(testString(R.string.hz_nav_settings)).performClick()
            compose.onNodeWithText(testString(R.string.status_show)).assertDoesNotExist()
            compose.onNodeWithText(testString(R.string.hz_nav_control)).performClick()
            compose.onNodeWithText(testString(R.string.status_show)).assertDoesNotExist()
            compose.onNode(hasText("Monitor") and hasClickAction()).performClick()
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(testString(R.string.status_show)))
            compose.onNodeWithText(testString(R.string.status_show)).performScrollTo().assertIsOn().performClick()
            compose.waitUntil(5_000) { graph.runtime.state.value.phase == ServicePhase.STOPPED }
            compose.waitUntil(5_000) { manager.activeNotifications.none { it.id == MonitorNotification.ID } }
            compose.onNodeWithText(testString(R.string.status_show)).assertIsOff()
            assertFalse(graph.settings.state.value.monitorRequested)
            assertTrue(graph.display.state.value.observing)
            compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            compose.waitUntil(5_000) { !graph.display.state.value.observing }
            compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            compose.waitUntil(5_000) { graph.display.state.value.observing }
            assertEquals(ServicePhase.STOPPED, graph.runtime.state.value.phase)
            compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("current_reading"))
            TestScreenshots.capture("single-control-off")
        } finally {
            compose.runOnIdle { graph.controller.stop("test_home_cleanup") }
            compose.waitUntil(5_000) { graph.runtime.state.value.phase == ServicePhase.STOPPED }
            compose.runOnIdle { graph.settings.update { original.copy(monitorRequested = false) } }
        }
    }

    @Test fun realSwipeRestoresNotificationAndStaleDismissalCannotRestartStoppedMonitor() {
        val graph = compose.activity.appGraph
        val manager = compose.activity.getSystemService(NotificationManager::class.java)
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        fun shell(command: String) {
            ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { it.readBytes() }
        }
        fun logsAfter(marker: String) = runBlocking { graph.log.export() }.substringAfterLast(marker)
        fun systemRoots() = (automation.windows.mapNotNull { it.root } +
            listOfNotNull(automation.rootInActiveWindow)).filter {
                it.packageName?.toString() == "com.android.systemui"
            }
        fun notificationNode(): AccessibilityNodeInfo? {
            // The title can change from the initial unknown value to the first reading.
            // Search the app label in every System UI window, not the app's Compose tree.
            val title = manager.activeNotifications.firstOrNull { it.id == MonitorNotification.ID }
                ?.notification?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            val labels = listOfNotNull(compose.activity.getString(R.string.app_name), title)
            // On this AOSP image the text-search API returns an empty result even
            // while the notification is present in the traversable window tree.
            // Match the actual label/title nodes in that tree, as the failure dump does.
            fun findLabel(node: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
                if (depth > 35) return null
                if (node.isVisibleToUser && node.text?.toString() in labels &&
                    node.viewIdResourceName in listOf("android:id/app_name_text", "android:id/title")) {
                    return node
                }
                for (index in 0 until node.childCount) {
                    val child = node.getChild(index) ?: continue
                    findLabel(child, depth + 1)?.let { return it }
                }
                return null
            }
            return systemRoots().firstNotNullOfOrNull { findLabel(it, 0) }
        }
        fun captureFailure() {
            // Failure evidence is deliberately separate from accepted screenshots.
            runCatching {
                val dir = compose.activity.getExternalFilesDir("screenshots")!!
                val bitmap = automation.takeScreenshot()
                if (bitmap != null) try {
                    File(dir, "notification-failure.png").outputStream().use {
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                } finally { bitmap.recycle() }
                val lines = mutableListOf<String>()
                fun describe(node: AccessibilityNodeInfo, depth: Int) {
                    if (depth > 35) return
                    val bounds = Rect().also { node.getBoundsInScreen(it) }
                    lines += "${node.packageName} ${node.viewIdResourceName} text=${node.text} visible=${node.isVisibleToUser} bounds=$bounds"
                    for (i in 0 until node.childCount) node.getChild(i)?.let { describe(it, depth + 1) }
                }
                systemRoots().forEach { describe(it, 0) }
                File(dir, "notification-failure-windows.txt").writeText(lines.joinToString("\n"))
            }
        }
        try {
            compose.runOnIdle { graph.controller.start("test_swipe") }
            compose.waitUntil(10_000) { graph.runtime.state.value.phase == ServicePhase.RUNNING }
            compose.waitUntil(5_000) { manager.activeNotifications.any { it.id == MonitorNotification.ID } }
            val before = manager.activeNotifications.single { it.id == MonitorNotification.ID }.notification
            val staleDeleteIntent = checkNotNull(before.deleteIntent)
            val startedAt = graph.runtime.state.value.startedAtMillis
            graph.log.event("SWIPE_TEST_BEGIN")
            shell("cmd statusbar expand-notifications")
            // The notification panel is a separate System UI process. A cold launch
            // under emulator load can take more than 15 s to publish the view tree.
            compose.waitUntil(30_000) { notificationNode() != null }
            val node = checkNotNull(notificationNode())
            val bounds = Rect().also { node.getBoundsInScreen(it) }
            graph.log.event("SWIPE_TEST_TARGET", "bounds=$bounds")
            TestScreenshots.capture("notification-before-swipe", expectedPackage = "com.android.systemui")
            val width = compose.activity.resources.displayMetrics.widthPixels.toFloat()
            val startX = width * 0.15f
            val endX = width * 0.98f
            val y = bounds.centerY().toFloat()
            val down = SystemClock.uptimeMillis()
            fun inject(action: Int, x: Float) {
                val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)
                event.source = InputDevice.SOURCE_TOUCHSCREEN
                try { check(automation.injectInputEvent(event, true)) } finally { event.recycle() }
            }
            inject(MotionEvent.ACTION_DOWN, startX)
            for (step in 1..14) {
                SystemClock.sleep(16)
                inject(MotionEvent.ACTION_MOVE, startX + (endX - startX) * step / 14)
            }
            inject(MotionEvent.ACTION_UP, endX)
            compose.waitUntil(8_000) { logsAfter("SWIPE_TEST_BEGIN").contains("NOTIFICATION_RESTORE_POSTED") }
            compose.waitUntil(5_000) { manager.activeNotifications.count { it.id == MonitorNotification.ID } == 1 }
            assertEquals(ServicePhase.RUNNING, graph.runtime.state.value.phase)
            assertEquals(startedAt, graph.runtime.state.value.startedAtMillis)
            assertTrue(graph.settings.state.value.monitorRequested)
            compose.waitUntil(5_000) { graph.diagnostics.state.value.notificationPresent }
            val restored = manager.activeNotifications.single { it.id == MonitorNotification.ID }.notification
            assertTrue(restored.flags and Notification.FLAG_ONGOING_EVENT != 0)
            assertNull(restored.extras.getCharSequence(Notification.EXTRA_TEXT))
            assertTrue(restored.actions.isNullOrEmpty())
            // NotificationManager can confirm the repost before the shade has drawn it.
            compose.waitUntil(15_000) { notificationNode() != null }
            automation.waitForIdle(300, 5_000)
            TestScreenshots.capture("notification-after-swipe", expectedPackage = "com.android.systemui")
            shell("cmd statusbar collapse")
            compose.runOnIdle { graph.controller.stop("test_explicit_stop") }
            compose.waitUntil(5_000) { graph.runtime.state.value.phase == ServicePhase.STOPPED }
            compose.waitUntil(5_000) { manager.activeNotifications.none { it.id == MonitorNotification.ID } }
            graph.log.event("STALE_DISMISS_TEST_BEGIN")
            staleDeleteIntent.send()
            compose.waitUntil(5_000) { logsAfter("STALE_DISMISS_TEST_BEGIN").contains("NOTIFICATION_RESTORE_SKIPPED") }
            assertEquals(ServicePhase.STOPPED, graph.runtime.state.value.phase)
            assertFalse(graph.settings.state.value.monitorRequested)
            assertTrue(manager.activeNotifications.none { it.id == MonitorNotification.ID })
        } catch (failure: Throwable) {
            captureFailure()
            throw failure
        } finally {
            shell("cmd statusbar collapse")
            compose.runOnIdle { graph.controller.stop("test_swipe_cleanup") }
            compose.waitUntil(5_000) { graph.runtime.state.value.phase == ServicePhase.STOPPED }
        }
    }
}
