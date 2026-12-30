package dev.rodrigo.hzmonitor

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.rodrigo.hzmonitor.advanced.RefreshRateControlState
import dev.rodrigo.hzmonitor.advanced.ShizukuAccess
import dev.rodrigo.hzmonitor.model.*
import dev.rodrigo.hzmonitor.profiles.*
import dev.rodrigo.hzmonitor.settings.*
import dev.rodrigo.hzmonitor.ui.*
import dev.rodrigo.hzmonitor.util.RateFormat
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AdaptiveLayoutTest {
    @get:Rule val compose = createComposeRule()
    private val rates = listOf(144f, 120f, 119.99f, 90f, 60f, 59.94f, 48f, 30f, 24f, 10f)
    private fun display(values: List<Float>): DisplayState {
        val modes = values.mapIndexed { i, rate -> DisplayModeInfo(i + 1, 1080, 2340, rate) }
        return if (modes.isEmpty()) DisplayState() else DisplayState(
            DisplaySnapshot(0, "Test", values.first(), modes.first(), modes, 2), observing = true)
    }
    private fun capture(name: String) {
        compose.waitForIdle()
        InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(300, 5_000)
        TestScreenshots.capture(name)
    }

    private fun fits(label: String) {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        assertTrue("No layout for $label", results.isNotEmpty())
        results.forEach {
            assertFalse("Clipped $label, size=${it.size}, constraints=${it.layoutInput.constraints}, " +
                "lines=${it.lineCount}, width=${it.didOverflowWidth}, height=${it.didOverflowHeight}",
                it.hasVisualOverflow)
            assertEquals("Unexpected wrapping of $label", 1, it.lineCount)
        }
    }

    @Test fun narrowPhoneLargeTextAndDecimalRates() {
        var selected: Float? = null
        var control by mutableStateOf(RefreshRateControlState(access = ShizukuAccess.READY,
            minSetting = "0", peakSetting = "144"))
        var state by mutableStateOf(display(rates))
        var scale by mutableFloatStateOf(1f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                HzTheme(AppSettings(theme = ThemeMode.DARK, appFont = AppFont.MANROPE)) {
                    Surface(Modifier.fillMaxSize()) {
                        Box(Modifier.safeDrawingPadding(), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
                            ModesScreen(state, control, {}, { selected = it }, {},
                                Modifier.width(320.dp).fillMaxHeight())
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag("adaptive").assertIsSelected()
        capture("rates-320")
        fits(testString(R.string.adaptive))
        compose.runOnIdle { scale = 2f }
        for (rate in rates) {
            val tag = "rate_${RateFormat.number(rate)}"
            compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp).assertIsEnabled()
            fits(RateFormat.hz(rate))
        }
        compose.onNodeWithTag("rate_59.94").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(59.94f, selected!!, 0f) }
        compose.onNodeWithTag("adaptive").performScrollTo().assertIsSelected()
        capture("rates-320-large")
        fits(testString(R.string.adaptive))
        compose.runOnIdle {
            scale = 1f
            control = RefreshRateControlState(access = ShizukuAccess.READY)
            state = display(listOf(60f))
        }
        compose.onNode(hasScrollToNodeAction()).performScrollToIndex(0)
        compose.onAllNodesWithText(testString(R.string.system_default)).assertCountEquals(1)
        compose.onNodeWithTag("rate_60").assertIsEnabled()
        compose.onNodeWithTag("rate_59.94").assertDoesNotExist()
        compose.runOnIdle { control = control.copy(access = ShizukuAccess.PERMISSION_REQUIRED) }
        compose.onNodeWithTag("rate_60").assertIsNotEnabled()
        compose.onAllNodesWithText(testString(R.string.open_permissions)).assertCountEquals(1)
        compose.onNodeWithText(testString(R.string.system_default)).assertDoesNotExist()
        compose.runOnIdle { state = display(emptyList()) }
        compose.onNodeWithTag("adaptive").assertDoesNotExist()
        compose.onNodeWithText(testString(R.string.rates_unavailable)).assertIsDisplayed()
    }

    @Test fun profileShowsExistingIntervalAndKeepsActionsReachable() {
        val app = ProfileApp("com.example.video", "Vídeo e reprodução em segundo plano")
        var saved: AppProfile? = null
        compose.setContent {
            HzTheme(AppSettings(theme = ThemeMode.LIGHT)) {
                Surface(Modifier.fillMaxSize()) {
                    ProfileEditor(app, AppProfile(ProfileMode.RANGE, 59.94f, 120f),
                        rates, false, {}, { saved = it }, {})
                }
            }
        }
        compose.onNodeWithTag("profile_min_59.94").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("profile_max_120").performScrollTo().assertIsSelected()
        capture("profile-interval")
        compose.onNodeWithText(testString(R.string.save)).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(AppProfile(ProfileMode.RANGE, 59.94f, 120f), saved) }
    }
}
