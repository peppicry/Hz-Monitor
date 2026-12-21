package dev.rodrigo.hzmonitor

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import dev.rodrigo.hzmonitor.screen.*
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Runs ONLY in the disposable test emulator, via UiAutomation's shell identity. */
class ScreenPrivilegedIntegrationTest {
    @Test fun realWindowManagerValuesRoundTripWithIndependentRollback() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val paths = listOf(instrumentation.targetContext.applicationInfo.sourceDir,
            instrumentation.context.applicationInfo.sourceDir).joinToString(":")
        check(paths.none(Char::isWhitespace))
        val command = "/system/bin/env CLASSPATH=$paths /system/bin/app_process /system/bin dev.rodrigo.hzmonitor.ScreenShellProbe"
        val output = ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .bufferedReader().use { it.readText() }
        assertTrue(output, output.contains("SCREEN_PROBE_PASS"))
    }
}

/** Separate OS process: no Activity, UI timer or app lifetime is needed for this rollback. */
object ScreenShellProbe {
    @JvmStatic fun main(args: Array<String>) {
        val currentUser = ProcessBuilder("/system/bin/am", "get-current-user").start()
            .inputStream.bufferedReader().use { it.readText().trim().toInt() }
        val access = WindowScreenAccess(currentUser)
        val before = access.read()
        val scheduler = Executors.newSingleThreadScheduledExecutor()
        val engine = ScreenTransaction(access, SystemClock::elapsedRealtime, ScreenScheduler { delay, action ->
            val future = scheduler.schedule({ action() }, delay, TimeUnit.MILLISECONDS)
            CancelTimeout { future.cancel(false) }
        }, { UUID.randomUUID().toString() })
        try {
            // A small density change, verified and allowed to expire with no UI attached.
            val first = engine.prepare(ScreenRequest(density = before.density + 1)).token!!
            check(engine.apply(first).phase == ScreenPhase.WAITING)
            val deadline = SystemClock.elapsedRealtime() + 30_000L
            while (engine.state().phase == ScreenPhase.WAITING && SystemClock.elapsedRealtime() < deadline) Thread.sleep(100L)
            check(engine.state().phase == ScreenPhase.RESTORED) { engine.state().toString() }
            check(access.read() == before)
            // Resolution-only, followed by explicit revert: density must remain untouched.
            val second = engine.prepare(ScreenRequest(size = ScreenSize(before.size.width - 2, before.size.height - 2))).token!!
            check(engine.apply(second).phase == ScreenPhase.WAITING) { engine.state().toString() }
            check(access.read().density == before.density)
            check(engine.cancel(second).phase == ScreenPhase.RESTORED)
            check(access.read() == before)
            // Confirmation is separate from preview and the values stay applied.
            val third = engine.prepare(ScreenRequest(density = before.density + 2)).token!!
            check(engine.apply(third).phase == ScreenPhase.WAITING)
            check(engine.confirm(third).phase == ScreenPhase.CONFIRMED)
            check(access.read().density == before.density + 2)
        } finally {
            // Attempt every cleanup even if an earlier restoration call fails.
            try { engine.shutdown() } finally {
                try { access.writeSize(before.overrideSize) } finally {
                    try { access.writeDensity(before.overrideDensity) } finally { scheduler.shutdownNow() }
                }
            }
        }
        check(access.read() == before) { "Original emulator configuration was not restored" }
        println("SCREEN_PROBE_PASS")
    }
}
