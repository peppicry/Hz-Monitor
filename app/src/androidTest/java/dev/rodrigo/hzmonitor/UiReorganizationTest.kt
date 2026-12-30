package dev.rodrigo.hzmonitor

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import dev.rodrigo.hzmonitor.advanced.RefreshRateControlState
import dev.rodrigo.hzmonitor.advanced.ShizukuAccess
import dev.rodrigo.hzmonitor.model.DiagnosticState
import dev.rodrigo.hzmonitor.model.DisplayState
import dev.rodrigo.hzmonitor.profiles.*
import dev.rodrigo.hzmonitor.settings.AppSettings
import dev.rodrigo.hzmonitor.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class UiReorganizationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun titleContainsOnlyTheApprovedName() {
        compose.setContent { HzTheme(AppSettings()) { Surface { HzControlTitle() } } }
        compose.onNodeWithText("Hz Monitor").assertIsDisplayed()
        compose.onNodeWithText("Monitoramento inteligente").assertDoesNotExist()
        compose.onNodeWithText("Hz Control").assertDoesNotExist()
    }

    @Test fun controlContainsProfilesButNoShizukuAuthorizationPanel() {
        var profilesOpened = false
        var permissionsOpened = false
        compose.setContent { HzTheme(AppSettings()) { Surface {
            ModesScreen(DisplayState(), RefreshRateControlState(), {}, {}, {},
                Modifier.fillMaxSize(), onOpenProfiles = { profilesOpened = true },
                onOpenPermissions = { permissionsOpened = true })
        } } }
        compose.onNodeWithText("Shizuku").assertDoesNotExist()
        compose.onNodeWithText(testString(R.string.authorize)).assertDoesNotExist()
        compose.onNodeWithText(testString(R.string.system_default)).assertDoesNotExist()
        compose.onNodeWithTag("rate_summary").assertTextEquals(testString(R.string.limits_unconfirmed))
        compose.onNodeWithText(testString(R.string.open_permissions)).performScrollTo().performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("open_app_profiles"))
        compose.onNodeWithTag("open_app_profiles").performClick()
        compose.runOnIdle { assertTrue(profilesOpened); assertTrue(permissionsOpened) }
    }

    @Test fun settingsShowUsageAndShizukuWithoutFalseConnectedBadges() {
        var control by mutableStateOf(RefreshRateControlState(access = ShizukuAccess.PERMISSION_REQUIRED))
        var usage by mutableStateOf(false)
        var actionCount = 0
        compose.setContent { HzTheme(AppSettings()) { Surface {
            SettingsScreen(AppSettings(), DiagnosticState(), {}, {}, {}, {}, Modifier.fillMaxSize(),
                control = control, usageGranted = usage, onShizuku = { actionCount++ })
        } } }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Shizuku"))
        compose.onNodeWithText("Shizuku").performScrollTo().assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, testString(R.string.authorization_needed)))
        compose.onNodeWithText(testString(R.string.authorize)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, actionCount); control = control.copy(access = ShizukuAccess.READY); usage = true }
        compose.onNodeWithText("Shizuku").performScrollTo().assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, testString(R.string.connected)))
        compose.onNodeWithText(testString(R.string.usage_access)).performScrollTo().assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, testString(R.string.allowed)))
        compose.onNodeWithText(testString(R.string.authorize)).assertDoesNotExist()
        compose.runOnIdle { control = control.copy(access = ShizukuAccess.NOT_RUNNING) }
        compose.onNodeWithText("Shizuku").performScrollTo().assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, testString(R.string.disconnected)))
        compose.onNodeWithText(testString(R.string.app_profiles)).assertDoesNotExist()
    }

    @Test fun profileSearchKeepsGroupsUpdatedAfterRemovingAProfile() {
        val app = ProfileApp("com.example.video", "Vídeo")
        var config by mutableStateOf(ProfileConfiguration(profiles = mapOf(
            app.packageName to AppProfile(ProfileMode.FIXED, 80f, 80f))))
        compose.setContent { HzTheme(AppSettings()) { Surface {
            ProfilesScreen(config, ProfileRuntimeState(), ProfileEnvironmentState(usageGranted = true),
                RefreshRateControlState(access = ShizukuAccess.READY), ProfileCatalogState(listOf(app), false), false,
                {}, {}, {}, {}, {}, modifier = Modifier.fillMaxSize())
        } } }
        compose.onNodeWithTag("profile_search").performTextInput("video")
        compose.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_app_${app.packageName}"))
        compose.onNodeWithText(testString(R.string.with_profile) + " (1)").assertExists()
        compose.onAllNodesWithTag("profile_app_${app.packageName}").assertCountEquals(1)
        compose.onNodeWithText(testString(R.string.usage_access)).assertDoesNotExist()
        compose.runOnIdle { config = config.copy(profiles = emptyMap()) }
        compose.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_app_${app.packageName}"))
        compose.onNodeWithText(testString(R.string.with_profile) + " (1)").assertDoesNotExist()
        compose.onNodeWithText(testString(R.string.without_profile) + " (1)").assertExists()
        compose.onAllNodesWithTag("profile_app_${app.packageName}").assertCountEquals(1)
        compose.onNodeWithTag("profile_search").assertTextContains("video")
    }
}
