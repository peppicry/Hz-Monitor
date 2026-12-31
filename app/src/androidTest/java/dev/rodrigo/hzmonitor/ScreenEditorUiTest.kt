package dev.rodrigo.hzmonitor

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.rodrigo.hzmonitor.screen.*
import dev.rodrigo.hzmonitor.settings.*
import dev.rodrigo.hzmonitor.ui.HzTheme
import dev.rodrigo.hzmonitor.ui.ScreenConfigurationScreen
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Only in-memory snapshots and callbacks. No controller, ADB settings or WindowManager writes. */
class ScreenEditorUiTest {
    @get:Rule val compose = createComposeRule()
    private val initial = ScreenSnapshot(ScreenSize(1440, 3120), ScreenSize(1080, 2340), 450, 384)
    private val reading = ScreenPreset("read", "Leitura", "Mais espaço", ScreenRequest(density = 384))
    private val travel = ScreenPreset("travel", "Viagem", "", ScreenRequest(ScreenSize(720, 1560), 330))
    private val saved = ScreenSavedData(listOf(reading, travel), previous = ScreenBackup(initial, true, false))
    private var data by mutableStateOf(ScreenControlState(session = ScreenSession(snapshot = initial),
        saved = saved, connected = true))
    private var now by mutableLongStateOf(11_000L)
    private val writes = mutableListOf<String>()
    private val presets = mutableListOf<ScreenPreset>()

    @Composable
    private fun Editor(modifier: Modifier = Modifier) {
        ScreenConfigurationScreen(data, now, onApply = { writes += "test" },
            onSave = { id, name, note, values -> presets += ScreenPreset(id ?: "new", name, note, values) },
            onDelete = { writes += it }, onRefresh = {}, onPrevious = { writes += "previous" },
            onDefault = { writes += "default" }, onConfirm = { writes += "confirm" },
            onCancel = { writes += "cancel" }, onOpenPermissions = {},
            modifier = modifier, physicalModes = listOf(initial.size, initial.size, initial.defaultSize))
    }

    @Composable
    private fun Content() {
        HzTheme(AppSettings(theme = ThemeMode.LIGHT, appFont = AppFont.MANROPE, motion = false)) {
            Surface(Modifier.fillMaxSize()) { Editor(Modifier.fillMaxSize().safeDrawingPadding()) }
        }
    }

    private fun reach(tag: String): SemanticsNodeInteraction {
        compose.onNodeWithTag("screen_list").performScrollToNode(hasTestTag(tag))
        return compose.onNodeWithTag(tag).performScrollTo()
    }
    private fun capture(name: String) {
        compose.waitForIdle()
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(300, 5000)
        TestScreenshots.capture(name)
    }

    @Test fun sliderTypingResetAndRatioRemainLocalAcrossRecreation() {
        val restore = StateRestorationTester(compose)
        restore.setContent { Content() }
        reach("screen_ratio").performClick()
        reach("screen_width").performTextReplacement("720")
        reach("screen_height").assertTextContains("1560")
        reach("screen_size_toggle").performClick()
        compose.onNodeWithTag("screen_width").assertDoesNotExist()
        reach("screen_size_toggle").performClick()
        reach("screen_width").assertTextContains("720")
        reach("size_1440x3120").performClick().assertIsSelected()
        reach("screen_height").assertTextContains("3120")
        reach("size_1080x2340").performClick()
        reach("screen_slider").performSemanticsAction(SemanticsActions.SetProgress) { it(400.3f) }
        reach("screen_density").assertTextContains("400")
        reach("dpi_plus").performClick()
        reach("screen_density").assertTextContains("401")
        reach("dpi_minus").performClick()
        reach("screen_density").assertTextContains("400")
        reach("screen_default_dpi").performClick()
        reach("screen_density").assertTextContains("450").performTextReplacement("384")
        reach("screen_smallest").assertTextContains("≈ 450 dp")
        reach("screen_preview").performClick()
        compose.onNodeWithTag("mini_proposed").assertDoesNotExist()
        restore.emulateSavedInstanceStateRestore()
        reach("screen_preview").performClick()
        reach("mini_proposed").assertIsDisplayed()
        reach("screen_density").assertTextContains("384")
        reach("screen_ratio").assertIsOn()
        compose.runOnIdle { assertTrue(writes.isEmpty()); assertTrue(presets.isEmpty()) }
    }

    @Test fun disabledTargetsAndDisconnectCannotApplyButAllowOfflineSave() {
        compose.setContent { Content() }
        reach("screen_density").performTextReplacement("1201")
        reach("screen_apply").assertIsNotEnabled()
        reach("screen_save").assertIsNotEnabled()
        reach("screen_density_toggle").performClick()
        reach("screen_apply").assertIsEnabled()
        reach("screen_size_toggle").performClick()
        reach("screen_apply").assertIsNotEnabled()
        reach("screen_density_toggle").performClick()
        reach("screen_density").assertTextContains("1201").performTextReplacement("72")
        reach("dpi_minus").assertIsNotEnabled()
        compose.runOnIdle { data = data.copy(connected = false) }
        reach("screen_apply").assertIsNotEnabled()
        reach("screen_save").assertIsEnabled()
        reach("screen_access").assertIsDisplayed()
        compose.runOnIdle { data = data.copy(connected = true, busy = true) }
        reach("screen_slider").assertIsNotEnabled()
        reach("screen_save").assertIsNotEnabled()
        reach("screen_apply").assertIsNotEnabled()
        compose.runOnIdle { assertTrue(writes.isEmpty()) }
    }

    @Test fun renameCopyAndLoadPreserveOnlyTheOriginalTargets() {
        compose.setContent { Content() }
        reach("match_read").assertIsDisplayed()
        reach("menu_read").performClick()
        compose.onNodeWithTag("preset_RENAME").performClick()
        compose.onNodeWithTag("screen_preset_name").performTextReplacement("Diário")
        compose.onNodeWithText(testString(R.string.save)).performClick()
        reach("menu_read").performClick()
        compose.onNodeWithTag("preset_DUPLICATE").performClick()
        compose.onNodeWithTag("screen_preset_name").performTextReplacement("Cópia")
        compose.onNodeWithText(testString(R.string.save)).performClick()
        reach("menu_read").performClick()
        compose.onNodeWithTag("preset_LOAD").performClick()
        reach("screen_size_toggle").assertIsOff()
        reach("screen_density").assertTextContains("384")
        reach("screen_save").assertTextContains(testString(R.string.save_without_apply))
        compose.runOnIdle {
            assertEquals(listOf(reading.copy(name = "Diário"), reading.copy(id = "new", name = "Cópia")), presets)
            assertTrue(writes.isEmpty())
        }
    }

    @Test fun recoveryAndPresetActionsRequireAnExplicitDecision() {
        compose.setContent { Content() }
        reach("screen_previous").assertIsEnabled()
        reach("screen_system").performClick()
        compose.runOnIdle { assertTrue(writes.isEmpty()) }
        compose.onNodeWithText(testString(R.string.cancel)).performClick()
        reach("menu_travel").performClick()
        compose.onNodeWithTag("preset_TEST").performClick()
        compose.onNodeWithText(testString(R.string.cancel)).performClick()
        reach("menu_read").performClick()
        compose.onNodeWithTag("preset_DELETE").performClick()
        compose.onNodeWithText(testString(R.string.cancel)).performClick()
        compose.runOnIdle {
            assertTrue(writes.isEmpty())
            data = data.copy(saved = saved.copy(previous = null))
        }
        reach("screen_previous").assertIsNotEnabled()
        reach("screen_system").performClick()
        compose.onNodeWithTag("screen_decide").performClick()
        compose.runOnIdle { assertEquals(listOf("default"), writes) }
    }

    @Test fun restorationDoesNotRestartTheClockOrReenableAnExpiredTrial() {
        data = data.copy(session = ScreenSession(ScreenPhase.WAITING, "token", 26_000L, initial,
            ScreenBackup(initial.copy(overrideDensity = 450), false, true)))
        val restore = StateRestorationTester(compose)
        restore.setContent { Content() }
        compose.onNodeWithContentDescription(testString(R.string.revert_countdown, 15)).assertIsDisplayed()
        compose.runOnIdle { now = 22_999L }
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithContentDescription(testString(R.string.revert_countdown, 4)).assertIsDisplayed()
        capture("screen-urgent")
        compose.runOnIdle { now = 26_000L }
        compose.onNodeWithTag("screen_keep").assertIsNotEnabled()
        compose.onNodeWithTag("screen_revert").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf("cancel"), writes) }
    }

    @Test fun largeTypeDuringATrialKeepsBothDecisionsReachable() {
        data = data.copy(session = ScreenSession(ScreenPhase.WAITING, "token", 26_000L, initial,
            ScreenBackup(initial.copy(overrideDensity = 450), false, true)))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2.5f, 2f)) { Content() }
        }
        compose.onNodeWithText(testString(R.string.revert_countdown, 15)).assertIsDisplayed()
        compose.onNodeWithTag("screen_keep").performScrollTo().assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithTag("screen_revert").performScrollTo().assertIsDisplayed().assertIsEnabled()
        capture("screen-trial-accessibility")
        compose.runOnIdle { assertTrue(writes.isEmpty()) }
    }

    @Test fun pressureRepeatsAndStopsOnReleaseWithoutAnExtraClick() {
        compose.setContent { Content() }
        val step = reach("dpi_plus")
        val field = compose.onNodeWithTag("screen_density")
        fun value() = field.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText]
            .text.toInt()
        compose.mainClock.autoAdvance = false
        try {
            step.performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(1300)
            val held = value()
            assertTrue("Long press should repeat, got $held", held > 385)
            step.performTouchInput { up() }
            compose.mainClock.advanceTimeBy(500)
            assertEquals(held, value())
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.runOnIdle { assertTrue(writes.isEmpty()) }
    }

    @Test fun emptyStateSavesTheReadingNotAnUnappliedDraft() {
        data = data.copy(saved = ScreenSavedData())
        compose.setContent { Content() }
        reach("screen_density").performTextReplacement("526")
        reach("screen_save_current").performClick()
        compose.onNodeWithTag("screen_preset_name").performTextReplacement("Original")
        compose.onNodeWithText(testString(R.string.save)).performClick()
        compose.runOnIdle {
            assertEquals(ScreenRequest(initial.size, initial.density), presets.single().request)
            assertTrue(writes.isEmpty())
        }
    }

    @Test fun localizedPanelsHandleNarrowLargeTypeAndWideWindows() {
        data class Sample(val locale: String, val theme: ThemeMode, val color: ColorPalette,
                          val font: AppFont, val width: Int, val zoom: Float, val density: Float)
        val samples = listOf(
            Sample("pt-BR", ThemeMode.LIGHT, ColorPalette.VIOLET, AppFont.MANROPE, 400, 1f, 2f),
            Sample("de", ThemeMode.AMOLED, ColorPalette.GREEN, AppFont.SYSTEM, 320, 1.65f, 2f),
            Sample("en", ThemeMode.DARK, ColorPalette.DYNAMIC, AppFont.MANROPE, 680, 1.15f, 1.1f),
        )
        var variant by mutableStateOf(samples.first())
        compose.setContent {
            val item = variant
            val base = LocalContext.current
            val local = remember(base, item) {
                val config = Configuration(base.resources.configuration).apply {
                    setLocales(LocaleList.forLanguageTags(item.locale))
                }
                base.createConfigurationContext(config)
            }
            HzTheme(AppSettings(theme = item.theme, palette = item.color, appFont = item.font,
                motion = item.locale == "pt-BR", haptics = item.locale == "pt-BR")) {
                CompositionLocalProvider(
                    LocalContext provides local, LocalConfiguration provides local.resources.configuration,
                    LocalResources provides local.resources, LocalDensity provides Density(item.density, item.zoom),
                ) {
                    Surface(Modifier.fillMaxSize()) {
                        Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                            key(item) {
                                Editor(Modifier.width(item.width.dp)
                                    .then(if (item.width > 600) Modifier.height(370.dp) else Modifier.fillMaxHeight()))
                            }
                        }
                    }
                }
            }
        }
        samples.forEach { item ->
            compose.runOnIdle { variant = item }
            compose.waitForIdle()
            val name = "editor_" + item.locale
            capture(name + "_top")
            reach("screen_width").assertIsDisplayed()
            reach("screen_height").assertIsDisplayed()
            reach("screen_slider").performSemanticsAction(SemanticsActions.SetProgress) { it(544f) }
            reach("screen_density").assertTextContains("544")
            if (item.locale == "pt-BR") {
                compose.onNodeWithTag("screen_list").performScrollToIndex(2)
                capture("editor_pt-BR_dpi")
            }
            reach("screen_smallest").assertTextContains("≈ 318 dp")
            capture(name + "_preview")
            reach("screen_apply").assertIsEnabled().assertHeightIsAtLeast(48.dp)
            reach("screen_save").assertIsEnabled().assertHeightIsAtLeast(48.dp)
            reach("screen_system").assertIsEnabled()
            capture(name + "_saved")
            if (item.locale == "pt-BR") {
                reach("menu_travel").performClick()
                compose.onNodeWithTag("preset_LOAD").assertIsDisplayed()
                capture("editor_pt-BR_menu")
                compose.onNodeWithTag("preset_LOAD").performClick()
            }
        }
        compose.runOnIdle { assertTrue(writes.isEmpty()) }
    }
}
