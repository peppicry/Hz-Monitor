package dev.rodrigo.hzmonitor

import android.Manifest
import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import dev.rodrigo.hzmonitor.model.ServicePhase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TileStartAuthorizationTest {
    @get:Rule val notificationPermission = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    @Test fun launcherIntentCannotImpersonateTheQuickSettingsTile() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val graph = context.appGraph
        val original = graph.settings.state.value
        instrumentation.runOnMainSync {
            graph.controller.stop("test_tile_auth_setup")
            graph.settings.update { it.copy(autoStart = false) }
        }
        try {
            val forged = Intent(context, MainActivity::class.java)
                .putExtra("dev.rodrigo.hzmonitor.START_FROM_TILE", true)
            ActivityScenario.launch<MainActivity>(forged).use {
                instrumentation.waitForIdleSync()
                assertFalse(graph.settings.state.value.monitorRequested)
            }
            ActivityScenario.launch<MainActivity>(MainActivity.tileStartIntent(context)).use {
                runBlocking {
                    withTimeout(10_000L) { graph.runtime.state.first { it.phase == ServicePhase.RUNNING } }
                }
                assertTrue(graph.settings.state.value.monitorRequested)
            }
        } finally {
            instrumentation.runOnMainSync {
                graph.controller.stop("test_tile_auth_cleanup")
                graph.settings.update { original.copy(monitorRequested = false) }
            }
            runBlocking {
                withTimeout(5_000L) { graph.runtime.state.first { it.phase == ServicePhase.STOPPED } }
            }
        }
    }
}
