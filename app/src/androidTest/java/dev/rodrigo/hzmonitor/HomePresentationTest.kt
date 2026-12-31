package dev.rodrigo.hzmonitor

import androidx.compose.runtime.rememberUpdatedState
import android.animation.ValueAnimator
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.platform.app.InstrumentationRegistry
import dev.rodrigo.hzmonitor.settings.ColorPalette
import dev.rodrigo.hzmonitor.display.RefreshMode
import dev.rodrigo.hzmonitor.display.RefreshModeRepository
import dev.rodrigo.hzmonitor.display.DisplayDetails
import dev.rodrigo.hzmonitor.display.DisplaySizeParser
import dev.rodrigo.hzmonitor.display.BrightnessMode
import dev.rodrigo.hzmonitor.model.*
import dev.rodrigo.hzmonitor.settings.AppSettings
import dev.rodrigo.hzmonitor.settings.ThemeMode
import dev.rodrigo.hzmonitor.ui.*
import dev.rodrigo.hzmonitor.util.DiagnosticLog
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class HomePresentationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun unifiedInformationShowsAppliedResolutionAndAnExplicitFallback() {
        var scale by mutableFloatStateOf(1f)
        var details by mutableStateOf(DisplayDetails(
            resolution = DisplaySizeParser.parse("Physical size: 1080x2340\nOverride size: 1096x2374"),
            hdrFormats = listOf("Dolby Vision", "HDR10", "HDR10+", "HLG"),
            densityDpi = 480, smallestWidthDp = 455,
            brightness = BrightnessMode.AUTOMATIC))
        val mode = DisplayModeInfo(1, 1080, 2340, 120f)
        val display = DisplayState(DisplaySnapshot(0, "Test", 120f, mode, listOf(mode), 2))
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) {
                HzTheme(AppSettings(theme = ThemeMode.DARK, palette = ColorPalette.ORIGINAL)) {
                    Surface {
                        HomeScreen(rememberUpdatedState(display), ServiceState(), AppSettings(showHistory = false),
                            DiagnosticState(notificationPermission = true, notificationsEnabled = true), {},
                            Modifier.fillMaxSize().safeDrawingPadding(), refreshMode = RefreshMode.ADAPTIVE, details = details)
                    }
                }
            }
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(testString(R.string.brightness)))
        compose.onAllNodesWithText(testString(R.string.screen_info)).assertCountEquals(1)
        compose.onNodeWithText("1096 × 2374 px").assertIsDisplayed()
        compose.onNodeWithText(testString(R.string.resolution_forced)).assertIsDisplayed()
        compose.onNodeWithText("1080 × 2340 px").assertDoesNotExist()
        compose.onNodeWithText("480 dpi").assertIsDisplayed()
        compose.onNodeWithText("455 dp").assertIsDisplayed()
        compose.onNodeWithText(testString(R.string.automatic)).assertIsDisplayed()
        TestScreenshots.capture("display-info-forced", expectedDark = true)
        compose.runOnIdle { scale = 1.7f }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(testString(R.string.brightness)))
        compose.onNodeWithText(testString(R.string.automatic)).assertIsDisplayed()
        TestScreenshots.capture("display-info-large-font", expectedDark = true)
        compose.runOnIdle { scale = 1f; details = DisplayDetails() }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(testString(R.string.brightness)))
        compose.onNodeWithText("1080 × 2340 px").assertIsDisplayed()
        compose.onNodeWithText(testString(R.string.resolution_mode)).assertIsDisplayed()
        compose.onNodeWithText(testString(R.string.resolution_forced)).assertDoesNotExist()
        TestScreenshots.capture("display-info-fallback", expectedDark = true)
    }

    private fun shell(command: String): String {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        return ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
            .bufferedReader().use { it.readText().trim() }
    }

    private fun restore(namespace: String, key: String, value: String) {
        if (value == "null" || value.isBlank()) shell("settings delete $namespace $key")
        else {
            check(value.toFloatOrNull() != null)
            shell("settings put $namespace $key $value")
        }
    }

    @Test fun selectedModeTracksTheSettingAndDoesNotFollowInstantaneousHz() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val repo = RefreshModeRepository(context, scope, DiagnosticLog(context), { null })
        val original = shell("settings get secure refresh_rate_mode")
        var rate by mutableFloatStateOf(120f)
        try {
            shell("settings put secure refresh_rate_mode 1")
            compose.setContent {
                val selected by repo.state.collectAsState()
                val mode = DisplayModeInfo(1, 1080, 2340, rate)
                val display = DisplayState(DisplaySnapshot(0, "Test display", rate, mode, listOf(mode), 2), observing = true)
                HzTheme(AppSettings(palette = ColorPalette.ORIGINAL)) {
                    Surface {
                        HomeScreen(rememberUpdatedState(display), ServiceState(), AppSettings(showHistory = false),
                            DiagnosticState(notificationPermission = true, notificationsEnabled = true), {},
                            Modifier.fillMaxSize().safeDrawingPadding(), refreshMode = selected)
                    }
                }
            }
            compose.runOnIdle { repo.acquire("test") }
            compose.waitUntil(5_000) { repo.state.value == RefreshMode.ADAPTIVE }
            compose.onNodeWithText("Reportado pelo Android").assertDoesNotExist()
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(testString(R.string.system_adaptive)))
            compose.onNodeWithText(testString(R.string.system_adaptive)).assertIsDisplayed()
            TestScreenshots.capture("home-adaptable", expectedDark = false)
            compose.runOnIdle { rate = 60f }
            compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("current_reading"))
            compose.onNodeWithContentDescription("60 hertz").assertIsDisplayed()
            assertEquals(RefreshMode.ADAPTIVE, repo.state.value)
            shell("settings put secure refresh_rate_mode 0")
            compose.waitUntil(5_000) { repo.state.value == RefreshMode.STANDARD }
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(testString(R.string.standard)))
            compose.onNodeWithText(testString(R.string.standard)).assertIsDisplayed()
            // Legacy high mode is not silently relabeled adaptive.
            shell("settings put secure refresh_rate_mode 2")
            compose.waitUntil(5_000) { repo.state.value == RefreshMode.UNKNOWN }
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(testString(R.string.unknown_mode)))
            compose.onNodeWithText(testString(R.string.unknown_mode)).assertIsDisplayed()
            shell("settings put secure refresh_rate_mode 0")
            compose.waitUntil(5_000) { repo.state.value == RefreshMode.STANDARD }
            shell("settings delete secure refresh_rate_mode")
            compose.waitUntil(5_000) { repo.state.value == RefreshMode.UNKNOWN }
        } finally {
            compose.runOnUiThread { repo.release("test"); scope.cancel() }
            restore("secure", "refresh_rate_mode", original)
        }
    }

    @Test fun indicatorUpdatesImmediatelyAndSettlesWithoutIdleFrames() {
        val originalScale = shell("settings get global animator_duration_scale")
        var number by mutableStateOf("120")
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this)
        }
        try {
            shell("settings put global animator_duration_scale 1")
            compose.waitUntil(5_000) { ValueAnimator.areAnimatorsEnabled() }
            compose.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
            compose.mainClock.autoAdvance = false
            compose.setContent {
                CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                    HzTheme(AppSettings(theme = ThemeMode.LIGHT, palette = ColorPalette.ORIGINAL)) {
                        Surface(Modifier.fillMaxSize().safeDrawingPadding()) {
                            Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
                                RateHero(number, Modifier.testTag("orbit"))
                            }
                        }
                    }
                }
            }
            compose.mainClock.advanceTimeBy(100)
            fun frame() = compose.onNodeWithTag("orbit").captureToImage()
            val first = frame()
            TestScreenshots.capture("orbit-start", expectedDark = false)
            compose.mainClock.advanceTimeBy(2_000)
            assertEquals("The indicator must stay still with system animations enabled",
                0, differentPixels(first, frame()))
            var previous = first
            for (value in listOf("60", "24", "120", "—")) {
                compose.runOnUiThread { number = value }
                compose.mainClock.advanceTimeByFrame()
                compose.waitForIdle()
                val description = if (value == "—") testString(R.string.rate_unknown) else "$value hertz"
                compose.onNodeWithContentDescription(description).assertIsDisplayed()
                val immediate = frame()
                assertTrue("The new reading must be drawn on the next frame",
                    differentPixels(previous, immediate) > 40)
                compose.mainClock.advanceTimeBy(180)
                val settled = frame()
                compose.mainClock.advanceTimeBy(250)
                assertEquals("The arc must settle and stay idle",
                    0, differentPixels(settled, frame()))
                previous = settled
            }
            TestScreenshots.capture("indicator-direct-reading", expectedDark = false)
            compose.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.STARTED }
            compose.mainClock.advanceTimeBy(100)
            val paused = frame()
            compose.mainClock.advanceTimeBy(2_000)
            assertEquals("A paused activity must not animate", 0, differentPixels(paused, frame()))
            compose.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
            compose.mainClock.advanceTimeBy(1_700)
            assertEquals("Resuming must not start an animation", 0, differentPixels(paused, frame()))
            shell("settings put global animator_duration_scale 0")
            compose.waitUntil(5_000) { !ValueAnimator.areAnimatorsEnabled() }
            compose.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.STARTED }
            compose.mainClock.advanceTimeBy(100)
            compose.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
            compose.mainClock.advanceTimeBy(100)
            val reduced = frame()
            compose.mainClock.advanceTimeBy(2_000)
            assertEquals("Respect disabled system animations", 0, differentPixels(reduced, frame()))
        } finally {
            compose.mainClock.autoAdvance = true
            compose.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.DESTROYED }
            restore("global", "animator_duration_scale", originalScale)
        }
    }

    private fun differentPixels(first: ImageBitmap, second: ImageBitmap): Int {
        assertEquals(first.width, second.width)
        assertEquals(first.height, second.height)
        val a = first.toPixelMap()
        val b = second.toPixelMap()
        var changed = 0
        for (y in 0 until first.height) for (x in 0 until first.width) {
            if (a[x, y] != b[x, y]) changed++
        }
        return changed
    }
}
