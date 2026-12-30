package dev.rodrigo.hzmonitor

import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import dev.rodrigo.hzmonitor.advanced.RefreshRateControlState
import dev.rodrigo.hzmonitor.advanced.ShizukuAccess
import dev.rodrigo.hzmonitor.model.*
import dev.rodrigo.hzmonitor.settings.*
import dev.rodrigo.hzmonitor.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ControlUiTest {
    @get:Rule val compose = createComposeRule()
    private val mode = DisplayModeInfo(8, 1080, 2340, 120.00001f)
    private val display = DisplayState(snapshot = DisplaySnapshot(0, "Display", 120.00001f, mode,
        listOf(mode, mode.copy(id = 9, refreshRate = 60f), mode.copy(id = 10, refreshRate = 24f)), 2), observing = true)

    @Test fun minimumAndMaximumCardsUseBottomSheetsAndConfigureOnlyTheirOwnLimit() {
        var appliedMinimum: Float? = null
        var appliedMaximum: Float? = 999f
        var minimumCalls = 0
        var maximumCalls = 0
        compose.setContent {
            HzTheme(AppSettings(palette = ColorPalette.ORIGINAL)) {
                Surface {
                    ModesScreen(
                        display,
                        RefreshRateControlState(access = ShizukuAccess.READY, minSetting = "0", peakSetting = "120"),
                        {}, {}, {}, Modifier.fillMaxSize().safeDrawingPadding(),
                        onMinimum = { appliedMinimum = it; minimumCalls++ },
                        onMaximum = { appliedMaximum = it; maximumCalls++ },
                    )
                }
            }
        }

        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("minimum_summary"))
        compose.onNodeWithTag("manual_minimum_editor").assertDoesNotExist()
        compose.onNodeWithTag("minimum_summary").performClick()
        compose.onNodeWithTag("manual_minimum_editor").assertExists()
        compose.onNodeWithTag("manual_maximum_editor").assertDoesNotExist()
        compose.onNodeWithTag("minimum_no_limit").assertExists()
        compose.onNodeWithTag("minimum_120").assertExists()
        compose.waitForIdle()
        TestScreenshots.capture("limit-minimum")
        compose.onNodeWithTag("minimum_24").performClick()
        compose.onNodeWithTag("minimum_apply").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(1, minimumCalls)
            assertEquals(24f, appliedMinimum!!, 0f)
            assertEquals(0, maximumCalls)
        }
        compose.onNodeWithTag("manual_minimum_editor").assertDoesNotExist()

        compose.onNodeWithTag("maximum_summary").performClick()
        compose.onNodeWithTag("manual_maximum_editor").assertExists()
        compose.onNodeWithTag("maximum_no_limit").assertIsSelected()
        compose.onNodeWithTag("maximum_120").assertExists()
        compose.onNodeWithTag("maximum_no_limit").performClick()
        compose.onNodeWithTag("maximum_apply").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(1, maximumCalls)
            assertNull(appliedMaximum)
        }

        compose.onNodeWithTag("maximum_summary").performClick()
        compose.onNodeWithTag("maximum_60").performClick()
        compose.onNodeWithTag("maximum_apply").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(2, maximumCalls)
            assertEquals(60f, appliedMaximum!!, 0f)
        }
    }

    @Test fun redesignedControlShowsCurrentModeAndUnifiedIntervalCard() {
        compose.setContent {
            HzTheme(AppSettings(palette = ColorPalette.ORIGINAL)) {
                Surface {
                    ModesScreen(display, RefreshRateControlState(access = ShizukuAccess.READY, minSetting = "0", peakSetting = "120"),
                        {}, {}, {}, Modifier.fillMaxSize().safeDrawingPadding())
                }
            }
        }
        compose.onNodeWithTag("refresh_rate_control_card").assertExists()
        compose.onNodeWithText(testString(R.string.refresh_rate)).assertExists()
        compose.onNodeWithTag("rate_summary").assertTextEquals(testString(R.string.adaptive_summary, "120 Hz"))
        compose.onNodeWithTag("adaptive").assertIsSelected()
        compose.onNodeWithText("Modo atual").assertDoesNotExist()
        compose.onNodeWithText("Faixa ativa").assertDoesNotExist()
        compose.onNodeWithText(testString(R.string.available_rates)).assertExists()
        compose.onNodeWithText(testString(R.string.manual_range)).assertExists()
        compose.onNodeWithTag("minimum_summary").assertExists()
        compose.onNodeWithTag("maximum_summary").assertExists()
        compose.onNodeWithText(testString(R.string.no_minimum)).assertExists()
        compose.onNode(hasText(testString(R.string.no_maximum)) and hasAnyAncestor(hasTestTag("maximum_summary")),
            useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("manual_minimum_editor").assertDoesNotExist()
        compose.onNodeWithTag("manual_maximum_editor").assertDoesNotExist()
        compose.onNodeWithText("Configurar intervalo").assertDoesNotExist()
        compose.onNodeWithText("Limites manuais").assertDoesNotExist()
    }

    @Test fun fixedHighestRateKeepsMaximumExplicit() {
        compose.setContent {
            HzTheme(AppSettings(palette = ColorPalette.ORIGINAL)) {
                Surface {
                    ModesScreen(display,
                        RefreshRateControlState(access = ShizukuAccess.READY,
                            minSetting = "120.00001", peakSetting = "120.00001"),
                        {}, {}, {}, Modifier.fillMaxSize().safeDrawingPadding())
                }
            }
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("maximum_summary"))
        compose.onNode(hasText("120 Hz") and hasAnyAncestor(hasTestTag("maximum_summary")),
            useUnmergedTree = true).assertExists()
        compose.onNode(hasText("Sem limite") and hasAnyAncestor(hasTestTag("maximum_summary")),
            useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun manualSelectorsUseDeviceRatesAndDisableInvalidCombinations() {
        val mode140 = DisplayModeInfo(20, 1080, 2340, 140f)
        val dynamicDisplay = DisplayState(snapshot = DisplaySnapshot(
            0, "Dynamic", 140f, mode140,
            listOf(mode140, mode140.copy(id = 21, refreshRate = 120f),
                mode140.copy(id = 22, refreshRate = 80f),
                mode140.copy(id = 23, refreshRate = 60f)), 2), observing = true)
        compose.setContent {
            HzTheme(AppSettings()) {
                Surface {
                    ModesScreen(dynamicDisplay,
                        RefreshRateControlState(access = ShizukuAccess.READY, minSetting = "80", peakSetting = null),
                        {}, {}, {}, Modifier.fillMaxSize().safeDrawingPadding())
                }
            }
        }

        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("maximum_summary"))
        compose.onNodeWithTag("maximum_summary").performClick()
        compose.onNodeWithTag("maximum_140").assertExists().assertIsEnabled()
        compose.onNodeWithTag("maximum_120").assertExists().assertIsEnabled()
        compose.onNodeWithTag("maximum_80").assertExists().assertIsEnabled()
        compose.onNodeWithTag("maximum_60").assertExists().assertIsNotEnabled()
        compose.onNodeWithTag("maximum_no_limit").assertExists().assertIsEnabled()
        compose.onNodeWithTag("maximum_no_limit").performClick()
        compose.onNodeWithTag("maximum_apply").performClick()

        compose.onNodeWithTag("minimum_summary").performClick()
        compose.onNodeWithTag("minimum_140").assertExists()
        compose.onNodeWithTag("minimum_120").assertExists()
        compose.onNodeWithTag("minimum_no_limit").assertExists()
    }

    @Test fun largeFontKeepsTheReadingAndMonitorControlAccessible() {
        var toggled = false
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                HzTheme(AppSettings(theme = ThemeMode.DARK, palette = ColorPalette.ORIGINAL)) {
                    Surface {
                        HomeScreen(display, ServiceState(), AppSettings(showHistory = false),
                            DiagnosticState(notificationPermission = true, notificationsEnabled = true),
                            { toggled = it }, Modifier.fillMaxSize().safeDrawingPadding())
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("120 hertz").assertIsDisplayed()
        compose.onNodeWithText("Reportado pelo Android").assertDoesNotExist()
        screenshot("home-large-font")
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(testString(R.string.status_show)))
        compose.onNodeWithText(testString(R.string.status_show)).performClick()
        compose.runOnIdle { assertTrue(toggled) }
    }

    @Test fun singleSwitchShowsActiveOnlyAfterTheServiceActuallyStarts() {
        var phase by mutableStateOf(ServicePhase.STOPPED)
        var requested: Boolean? = null
        compose.setContent {
            HzTheme(AppSettings()) {
                Surface {
                    HomeScreen(display, ServiceState(phase), AppSettings(showHistory = false),
                        DiagnosticState(notificationPermission = true, notificationsEnabled = true),
                        { requested = it }, Modifier.fillMaxSize().safeDrawingPadding())
                }
            }
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(testString(R.string.status_show)))
        compose.onNodeWithText("Monitor ativo").assertDoesNotExist()
        compose.onNodeWithText(testString(R.string.status_show)).assertIsOff().performClick()
        compose.runOnIdle { assertEquals(true, requested); phase = ServicePhase.STARTING }
        compose.onNodeWithText(testString(R.string.status_show)).assertIsOff().assertIsNotEnabled()
        compose.runOnIdle { phase = ServicePhase.ERROR }
        compose.onNodeWithText(testString(R.string.status_show)).assertIsOff().assertIsEnabled()
        compose.onNodeWithText(testString(R.string.start_failed)).assertIsDisplayed()
        compose.runOnIdle { phase = ServicePhase.RUNNING }
        compose.onNodeWithText(testString(R.string.status_show)).assertIsOn().performClick()
        compose.runOnIdle { assertEquals(false, requested); phase = ServicePhase.STOPPING }
        compose.onNodeWithText(testString(R.string.status_show)).assertIsOff().assertIsNotEnabled()
        compose.runOnIdle { phase = ServicePhase.STOPPED }
        compose.onNodeWithText(testString(R.string.status_show)).assertIsOff().assertIsEnabled()
    }

    private fun screenshot(name: String) {
        compose.waitForIdle()
        TestScreenshots.capture(name, expectedDark = true)
    }
}
