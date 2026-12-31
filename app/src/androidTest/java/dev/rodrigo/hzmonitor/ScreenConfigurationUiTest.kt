package dev.rodrigo.hzmonitor

import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import dev.rodrigo.hzmonitor.screen.*
import dev.rodrigo.hzmonitor.settings.AppSettings
import dev.rodrigo.hzmonitor.ui.HzTheme
import dev.rodrigo.hzmonitor.ui.ScreenConfigurationScreen
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ScreenConfigurationUiTest {
    @get:Rule val compose = createComposeRule()
    private val snapshot = ScreenSnapshot(ScreenSize(1440, 3120), ScreenSize(1080, 2340), 480, 420)

    @Test fun saveNameAndLegendDoesNotApplyAnything() {
        var applications = 0
        var saved: ScreenPreset? = null
        compose.setContent { HzTheme(AppSettings()) { Surface { ScreenConfigurationScreen(
            ScreenControlState(session = ScreenSession(snapshot = snapshot), connected = true), 0,
            onApply = { applications++ }, onSave = { id, name, legend, request -> saved = ScreenPreset(id ?: "new", name, legend, request) },
            onDelete = {}, onRefresh = {}, onPrevious = {}, onDefault = {}, onConfirm = {}, onCancel = {},
            onOpenPermissions = {}, modifier = Modifier.fillMaxSize().safeDrawingPadding(),
            physicalModes = listOf(snapshot.defaultSize, snapshot.size)) } } }
        compose.waitForIdle()
        TestScreenshots.capture("screen-configuration-custom")
        compose.onNodeWithTag("screen_list").performScrollToNode(hasTestTag("screen_save"))
        compose.onNodeWithTag("screen_save").performScrollTo().performClick()
        compose.onNodeWithTag("screen_preset_name").performTextInput("Uso diário")
        compose.onNodeWithTag("screen_preset_legend").performTextInput("Minha configuração de leitura")
        compose.onNodeWithText(testString(R.string.save), substring = false).performClick()
        compose.runOnIdle {
            assertEquals(0, applications)
            assertEquals("Uso diário", saved?.name)
            assertEquals("Minha configuração de leitura", saved?.legend)
            assertEquals(ScreenRequest(ScreenSize(1080, 2340), 420), saved?.request)
        }
    }

    @Test fun savedDensityOnlyConfigurationCanBeEditedWithoutApplyingIt() {
        val preset = ScreenPreset("saved", "Leitura", "Mais espaço", ScreenRequest(density = 400))
        var applications = 0
        compose.setContent { HzTheme(AppSettings()) { Surface { ScreenConfigurationScreen(
            ScreenControlState(session = ScreenSession(snapshot = snapshot), connected = true,
                saved = ScreenSavedData(presets = listOf(preset))), 0, onApply = { applications++ },
            onSave = { _, _, _, _ -> }, onDelete = {}, onRefresh = {}, onPrevious = {}, onDefault = {},
            onConfirm = {}, onCancel = {}, onOpenPermissions = {}, modifier = Modifier.fillMaxSize().safeDrawingPadding(),
            physicalModes = listOf(snapshot.defaultSize, snapshot.size)) } } }
        // LazyColumn does not compose off-screen presets until scrolled into view.
        compose.onNodeWithTag("screen_list").performScrollToNode(hasTestTag("menu_saved"))
        compose.onNodeWithTag("menu_saved").performScrollTo().performClick()
        compose.onNodeWithText(testString(R.string.edit)).performClick()
        compose.onNodeWithTag("screen_list").performScrollToNode(hasTestTag("screen_density"))
        compose.onNodeWithTag("screen_density").assertTextContains("400")
        compose.onNodeWithTag("screen_width").assertDoesNotExist()
        compose.onNodeWithTag("screen_list").performScrollToNode(hasTestTag("screen_save"))
        compose.onNodeWithTag("screen_save").performScrollTo().performClick()
        compose.onNodeWithTag("screen_preset_name").assertTextContains("Leitura")
        compose.onNodeWithTag("screen_preset_legend").assertTextContains("Mais espaço")
        compose.runOnIdle { assertEquals(0, applications) }
    }

    @Test fun applyingStateIsSeparateFromConfirmationAndHasNoDisabledDecisionButtons() {
        compose.setContent { HzTheme(AppSettings()) { Surface { ScreenConfigurationScreen(
            ScreenControlState(session = ScreenSession(ScreenPhase.PREPARED, "token", 30_000L, snapshot), busy = true, connected = true),
            5_000L, onApply = {}, onSave = { _, _, _, _ -> }, onDelete = {}, onRefresh = {},
            onPrevious = {}, onDefault = {}, onConfirm = {}, onCancel = {}, onOpenPermissions = {},
            modifier = Modifier.fillMaxSize().safeDrawingPadding()) } } }
        compose.onNodeWithText(testString(R.string.applying)).assertIsDisplayed()
        compose.onNodeWithText(testString(R.string.checking_android)).assertIsDisplayed()
        compose.onNodeWithText(testString(R.string.keep), substring = false).assertDoesNotExist()
        compose.onNodeWithText(testString(R.string.revert_now), substring = false).assertDoesNotExist()
    }

    @Test fun expiredPreviewCannotBeConfirmedAndUsesAbsoluteDeadline() {
        val now = mutableLongStateOf(5_000L)
        var confirmations = 0
        compose.setContent { HzTheme(AppSettings()) { Surface { ScreenConfigurationScreen(
            ScreenControlState(session = ScreenSession(ScreenPhase.WAITING, "token", 20_000L, snapshot), connected = true),
            now.longValue, onApply = {}, onSave = { _, _, _, _ -> }, onDelete = {}, onRefresh = {},
            onPrevious = {}, onDefault = {}, onConfirm = { confirmations++ }, onCancel = {}, onOpenPermissions = {},
            modifier = Modifier.fillMaxSize().safeDrawingPadding()) } } }
        compose.onNodeWithContentDescription(testString(R.string.revert_countdown, 15)).assertIsDisplayed()
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(300, 5000)
        TestScreenshots.capture("screen-configuration-confirmation")
        compose.onNodeWithText(testString(R.string.keep), substring = false).assertIsEnabled()
        compose.onNodeWithText(testString(R.string.revert_now), substring = false).assertIsEnabled()
        compose.runOnIdle { now.longValue = 20_000L }
        compose.onNodeWithContentDescription(testString(R.string.revert_countdown, 0)).assertIsDisplayed()
        compose.onNodeWithText(testString(R.string.keep), substring = false).assertIsNotEnabled()
        compose.runOnIdle { assertEquals(0, confirmations) }
    }
}
