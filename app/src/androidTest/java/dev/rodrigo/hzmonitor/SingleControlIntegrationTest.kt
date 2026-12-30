package dev.rodrigo.hzmonitor

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import dev.rodrigo.hzmonitor.model.ServicePhase
import dev.rodrigo.hzmonitor.notification.MonitorNotification
import dev.rodrigo.hzmonitor.service.RestoreReceiver
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

class SingleControlIntegrationTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)).around(compose)

    @Test fun notificationBlockPreventsActivationAndRecoveryUsesTheSameSwitch() {
        val graph = compose.activity.appGraph
        val manager = compose.activity.getSystemService(NotificationManager::class.java)
        val original = graph.settings.state.value
        try {
            compose.runOnIdle {
                graph.controller.stop("test_block_setup")
                graph.settings.update { it.copy(autoStart = false) }
            }
            compose.waitUntil(5_000) { graph.runtime.state.value.phase == ServicePhase.STOPPED }
            compose.runOnIdle { graph.notification.createChannel() }
            setChannelEnabled(false)
            assertEquals(NotificationManager.IMPORTANCE_NONE,
                manager.getNotificationChannel(MonitorNotification.CHANNEL).importance)
            compose.runOnIdle {
                graph.controller.start("test_blocked_start")
                assertFalse(graph.diagnostics.state.value.canShowNotification)
                assertEquals(ServicePhase.ERROR, graph.runtime.state.value.phase)
                assertFalse(graph.settings.state.value.monitorRequested)
            }
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(testString(R.string.status_show)))
            compose.onNodeWithText(testString(R.string.status_show)).performScrollTo().assertIsOff()
            compose.onNodeWithText(testString(R.string.open_permissions)).performScrollTo().assertIsDisplayed().assertHasClickAction()
            assertTrue(manager.activeNotifications.none { it.id == MonitorNotification.ID })
            setChannelEnabled(true)
            assertTrue(manager.getNotificationChannel(MonitorNotification.CHANNEL).importance > 0)
            compose.runOnIdle { graph.diagnostics.refresh("test_block_recovered") }
            compose.onNodeWithText(testString(R.string.status_show)).performClick()
            compose.waitUntil(10_000) { graph.runtime.state.value.phase == ServicePhase.RUNNING }
            compose.onNodeWithText(testString(R.string.status_show)).assertIsOn()
            compose.waitUntil(5_000) { manager.activeNotifications.count { it.id == MonitorNotification.ID } == 1 }
        } finally {
            if (manager.getNotificationChannel(MonitorNotification.CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) {
                setChannelEnabled(true)
            }
            compose.runOnIdle { graph.controller.stop("test_block_cleanup") }
            compose.waitUntil(5_000) { graph.runtime.state.value.phase == ServicePhase.STOPPED }
            compose.runOnIdle {
                graph.settings.update { original.copy(monitorRequested = false) }
                graph.diagnostics.refresh("test_block_cleanup")
            }
        }
    }

    @Test fun quickTileAndRestoreShareTheSingleChoiceAndManualStopPreventsRestore() {
        val graph = compose.activity.appGraph
        val original = graph.settings.state.value
        val manager = compose.activity.getSystemService(NotificationManager::class.java)
        val component = "${compose.activity.packageName}/.quicksettings.MonitorTileService"
        fun restore(action: String) {
            compose.runOnIdle { RestoreReceiver().onReceive(compose.activity, Intent(action)) }
        }
        try {
            compose.runOnIdle {
                graph.controller.stop("test_tile_toggle_setup")
                graph.settings.update { it.copy(autoStart = true) }
            }
            compose.waitUntil(5_000) { graph.runtime.state.value.phase == ServicePhase.STOPPED }
            shell("cmd statusbar add-tile $component")
            shell("cmd statusbar expand-settings")
            compose.waitUntil(10_000) { graph.tilePresence.state.value == true }
            shell("cmd statusbar click-tile $component")
            compose.waitUntil(10_000) { graph.runtime.state.value.phase == ServicePhase.RUNNING }
            shell("cmd statusbar collapse")
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(testString(R.string.status_show)))
            compose.onNodeWithText(testString(R.string.status_show)).performScrollTo().assertIsOn()
            assertTrue(graph.settings.state.value.monitorRequested)
            compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("current_reading"))
            TestScreenshots.capture("single-control-on")
            // Simulate a missing service while preserving the saved request. A real
            // reboot is outside this in-process test; exercise its receiver path.
            compose.runOnIdle {
                compose.activity.stopService(Intent(compose.activity,
                    dev.rodrigo.hzmonitor.service.RefreshRateService::class.java))
            }
            compose.waitUntil(5_000) { graph.runtime.state.value.phase == ServicePhase.STOPPED }
            assertTrue(graph.settings.state.value.monitorRequested)
            restore(Intent.ACTION_BOOT_COMPLETED)
            compose.waitUntil(10_000) { graph.runtime.state.value.phase == ServicePhase.RUNNING }
            shell("cmd statusbar expand-settings")
            shell("cmd statusbar click-tile $component")
            compose.waitUntil(5_000) { graph.runtime.state.value.phase == ServicePhase.STOPPED }
            shell("cmd statusbar collapse")
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(testString(R.string.status_show)))
            compose.onNodeWithText(testString(R.string.status_show)).performScrollTo().assertIsOff()
            assertFalse(graph.settings.state.value.monitorRequested)
            restore(Intent.ACTION_BOOT_COMPLETED)
            restore(Intent.ACTION_MY_PACKAGE_REPLACED)
            compose.activityRule.scenario.recreate()
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(testString(R.string.status_show)))
            compose.onNodeWithText(testString(R.string.status_show)).performScrollTo().assertIsOff()
            assertEquals(ServicePhase.STOPPED, graph.runtime.state.value.phase)
            compose.waitUntil(5_000) { manager.activeNotifications.none { it.id == MonitorNotification.ID } }
        } finally {
            shell("cmd statusbar collapse")
            shell("cmd statusbar remove-tile $component")
            compose.runOnIdle { graph.controller.stop("test_tile_toggle_cleanup") }
            compose.waitUntil(5_000) { graph.runtime.state.value.phase == ServicePhase.STOPPED }
            compose.runOnIdle { graph.settings.update { original.copy(monitorRequested = false) } }
        }
    }

    private fun setChannelEnabled(enabled: Boolean) {
        val manager = compose.activity.getSystemService(NotificationManager::class.java)
        if ((manager.getNotificationChannel(MonitorNotification.CHANNEL).importance > 0) == enabled) return
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        compose.runOnIdle {
            compose.activity.startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, compose.activity.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, MonitorNotification.CHANNEL))
        }
        fun channelSwitch(): AccessibilityNodeInfo? {
            val switches = mutableListOf<AccessibilityNodeInfo>()
            fun visit(node: AccessibilityNodeInfo, depth: Int) {
                if (depth > 40) return
                if (node.isVisibleToUser && node.isEnabled && node.isCheckable &&
                    (node.className?.toString()?.contains("Switch") == true ||
                        node.viewIdResourceName?.contains("switch") == true)) switches += node
                for (i in 0 until node.childCount) node.getChild(i)?.let { visit(it, depth + 1) }
            }
            val root = automation.rootInActiveWindow ?: return null
            if (root.packageName?.toString() != "com.android.settings") return null
            visit(root, 0)
            return switches.minByOrNull { node ->
                android.graphics.Rect().also { node.getBoundsInScreen(it) }.top
            }
        }
        try {
            compose.waitUntil(15_000) { channelSwitch() != null }
            val toggle = checkNotNull(channelSwitch())
            assertEquals(!enabled, toggle.isChecked)
            var clickTarget = toggle
            while (!clickTarget.isClickable) clickTarget = clickTarget.parent ?: break
            assertTrue(clickTarget.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            compose.waitUntil(5_000) {
                (manager.getNotificationChannel(MonitorNotification.CHANNEL).importance > 0) == enabled
            }
            compose.activity.appGraph.log.event("TEST_CHANNEL_ENABLED", "enabled=$enabled")
        } finally {
            shell("input keyevent KEYCODE_BACK")
            compose.waitUntil(10_000) {
                automation.rootInActiveWindow?.packageName?.toString() == compose.activity.packageName
            }
        }
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command))
            .bufferedReader().use { it.readText().trim() }
}
