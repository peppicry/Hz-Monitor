package dev.rodrigo.hzmonitor

import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import dev.rodrigo.hzmonitor.display.*
import dev.rodrigo.hzmonitor.model.*
import dev.rodrigo.hzmonitor.util.DiagnosticLog
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class DisplayDetailsReadTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun readsAppliedSizeAndObservesBrightnessWithoutWritingEither() = runBlocking {
        val beforeSize = checkNotNull(DisplaySizeParser.parse(shell("wm size -d 0")))
        val beforeBrightness = shell("settings get system screen_brightness_mode")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val reads = AtomicInteger()
        val repo = DisplayDetailsRepository(context, scope, MutableStateFlow(DisplayState()), DiagnosticLog(context)) {
            reads.incrementAndGet()
            withContext(Dispatchers.IO) { shell("wm size -d 0") }
        }
        try {
            // The emulator fixture applies a size; production only executes `wm size -d 0`.
            shell("wm size 1096x2374 -d 0")
            shell("settings put system screen_brightness_mode 1")
            withContext(Dispatchers.Main) { repo.acquire("test"); repo.refresh() }
            await { repo.state.value.resolution?.dimensions == DisplayDimensions(1096, 2374) }
            assertTrue(repo.state.value.resolution!!.forced)
            assertEquals(BrightnessMode.AUTOMATIC, repo.state.value.brightness)
            val metrics = context.resources.displayMetrics
            assertEquals(metrics.densityDpi, repo.state.value.densityDpi)
            assertEquals(context.resources.configuration.smallestScreenWidthDp.takeIf { it > 0 },
                repo.state.value.smallestWidthDp)
            assertNotNull(repo.state.value.hdrFormats)
            assertEquals(1, reads.get())
            shell("settings put system screen_brightness_mode 0")
            await { repo.state.value.brightness == BrightnessMode.MANUAL }
            assertEquals(1, reads.get())
            assertEquals(DisplayDimensions(1096, 2374), DisplaySizeParser.parse(shell("wm size -d 0"))!!.dimensions)
        } finally {
            withContext(Dispatchers.Main) { repo.release("test"); scope.cancel() }
            val overrideSize = beforeSize.overrideSize
            shell(if (overrideSize == null) "wm size reset -d 0"
                else "wm size ${overrideSize.width}x${overrideSize.height} -d 0")
            if (beforeBrightness == "null") shell("settings delete system screen_brightness_mode")
            else {
                check(beforeBrightness.toIntOrNull() != null)
                shell("settings put system screen_brightness_mode $beforeBrightness")
            }
        }
    }

    @Test fun dropsUnconfirmedResolutionAndDoesNotReadShellForHzOrInBackground() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val mode = DisplayModeInfo(1, 1080, 2340, 120f)
        val display = MutableStateFlow(DisplayState(DisplaySnapshot(0, "Test", 120f, mode, listOf(mode), 2)))
        val response = AtomicReference<String?>("Physical size: 1080x2340\nOverride size: 1096x2374")
        val reads = AtomicInteger()
        val repo = DisplayDetailsRepository(context, scope, display, DiagnosticLog(context)) {
            reads.incrementAndGet()
            response.get()
        }
        try {
            withContext(Dispatchers.Main) { repo.refresh() }
            assertEquals(0, reads.get())
            withContext(Dispatchers.Main) { repo.acquire("test"); repo.refresh() }
            await { repo.state.value.resolution?.forced == true }
            withContext(Dispatchers.Main) {
                display.value = display.value.copy(snapshot = display.value.snapshot!!.copy(
                    logicalRefreshRate = 60f, activeMode = mode.copy(id = 2, refreshRate = 60f)))
            }
            delay(200)
            assertEquals(1, reads.get())
            response.set(null)
            withContext(Dispatchers.Main) { repo.refresh(); assertNull(repo.state.value.resolution) }
            await { reads.get() == 2 }
            assertNull(repo.state.value.resolution)
            withContext(Dispatchers.Main) { repo.release("test"); repo.refresh() }
            delay(200)
            assertEquals(2, reads.get())
        } finally {
            withContext(Dispatchers.Main) { repo.release("test"); scope.cancel() }
        }
    }

    private suspend fun await(condition: () -> Boolean) = withTimeout(5_000) {
        while (!condition()) delay(20)
    }

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command))
        .bufferedReader().use { it.readText().trim() }
}
