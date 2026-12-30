package dev.rodrigo.hzmonitor

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import dev.rodrigo.hzmonitor.advanced.RefreshRateControlState
import dev.rodrigo.hzmonitor.profiles.*
import dev.rodrigo.hzmonitor.settings.AppSettings
import dev.rodrigo.hzmonitor.settings.ThemeMode
import dev.rodrigo.hzmonitor.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ProfilesUiTest {
    @get:Rule val compose = createComposeRule()
    private val app = ProfileApp("com.example.video", "Vídeo")

    @Test fun fixedSelectorIncludesAllReportedRatesButDoesNotInvent90Hz() {
        var saved: AppProfile? = null
        compose.setContent { HzTheme(AppSettings(theme = ThemeMode.LIGHT)) { Surface {
            ProfileEditor(app, null, listOf(120f, 80f, 60f, 48f, 30f, 24f, 10f), false, {}, { saved = it }, {})
        } } }
        compose.onNodeWithTag("profile_max_90").assertDoesNotExist()
        compose.onNodeWithTag("profile_max_10").performScrollTo().assertExists()
        compose.onNodeWithTag("profile_max_80").performScrollTo().performClick()
        compose.onNodeWithText(testString(R.string.save)).assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(AppProfile(ProfileMode.FIXED, 80f, 80f), saved) }
    }

    @Test fun changingDeviceModesInvalidatesTheDraftWithoutSilentlyReplacingIt() {
        var rates by mutableStateOf(listOf(120f, 90f, 60f))
        compose.setContent { HzTheme(AppSettings()) { Surface {
            ProfileEditor(app, AppProfile(ProfileMode.FIXED, 90f, 90f), rates, false, {}, {}, {})
        } } }
        compose.onNodeWithText(testString(R.string.save)).assertIsEnabled()
        compose.runOnIdle { rates = listOf(120f, 80f, 60f) }
        compose.onNodeWithTag("profile_max_90").assertDoesNotExist()
        compose.onNodeWithText(testString(R.string.save)).assertIsNotEnabled()
        compose.onNodeWithTag("profile_max_80").performScrollTo().performClick()
        compose.onNodeWithText(testString(R.string.save)).assertIsEnabled()
    }

    @Test fun rangeCannotBeSavedWithAnInvertedMinimumAndMaximum() {
        var saved: AppProfile? = null
        compose.setContent { HzTheme(AppSettings()) { Surface {
            ProfileEditor(app, null, listOf(120f, 80f, 60f, 24f), false, {}, { saved = it }, {})
        } } }
        compose.onNodeWithText(testString(R.string.range)).performClick()
        compose.onNodeWithTag("profile_min_120").performScrollTo().performClick()
        compose.onNodeWithTag("profile_max_80").performScrollTo().performClick()
        compose.onNodeWithText(testString(R.string.save)).assertIsNotEnabled()
        compose.onNodeWithTag("profile_min_24").performScrollTo().performClick()
        compose.onNodeWithText(testString(R.string.save)).assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(AppProfile(ProfileMode.RANGE, 24f, 80f), saved) }
    }

    @Test fun useGeneralConfigurationRemovesOnlyTheSelectedProfile() {
        var removed = false
        compose.setContent { HzTheme(AppSettings()) { Surface {
            ProfileEditor(app, AppProfile(ProfileMode.FIXED, 80f, 80f), listOf(120f, 80f, 60f), false,
                {}, {}, { removed = true })
        } } }
        compose.onNodeWithText(testString(R.string.use_global)).performScrollTo().performClick()
        compose.runOnIdle { assertTrue(removed) }
    }

    @Test fun searchAcceptsAnAccentedLabelAndAPackageName() {
        var chosen: ProfileApp? = null
        val apps = listOf(ProfileApp("com.example.settings", "Configurações"), ProfileApp("com.example.camera", "Câmera"))
        compose.setContent { HzTheme(AppSettings(theme = ThemeMode.LIGHT)) { Surface {
            ProfilesScreen(ProfileConfiguration(), ProfileRuntimeState(), ProfileEnvironmentState(),
                RefreshRateControlState(), ProfileCatalogState(apps, false), false,
                {}, {}, {}, {}, { chosen = it }, modifier = Modifier.fillMaxSize().safeDrawingPadding())
        } } }
        compose.onNodeWithTag("profile_search").performTextInput("configuracoes")
        compose.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_app_com.example.settings"))
        compose.onNodeWithTag("profile_app_com.example.settings").assertIsDisplayed()
        compose.onNodeWithTag("profile_app_com.example.camera").assertDoesNotExist()
        compose.onNodeWithTag("profile_search").performTextReplacement("EXAMPLE.CAMERA")
        compose.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_app_com.example.camera"))
        compose.onNodeWithTag("profile_app_com.example.camera").performClick()
        compose.runOnIdle { assertEquals("com.example.camera", chosen?.packageName) }
        TestScreenshots.capture("profiles-search", expectedDark = false)
    }
}
