package dev.rodrigo.hzmonitor

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import dev.rodrigo.hzmonitor.settings.ColorPalette
import dev.rodrigo.hzmonitor.model.DiagnosticState
import dev.rodrigo.hzmonitor.settings.AppSettings
import dev.rodrigo.hzmonitor.settings.ThemeMode
import dev.rodrigo.hzmonitor.ui.HzTheme
import dev.rodrigo.hzmonitor.ui.SettingsScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsStatusTest {
    @get:Rule val compose = createComposeRule()

    @Test fun statusesReflectBlockedChannelsBatteryRestrictionsAndUnknownReadings() {
        val allowed = DiagnosticState(checkedAtMillis = 1L, notificationPermission = true,
            notificationsEnabled = true, channelImportance = 2, ignoringBatteryOptimizations = true)
        val permissions = mutableStateOf(allowed)
        val tile = mutableStateOf<Boolean?>(true)
        val settings = mutableStateOf(AppSettings(theme = ThemeMode.LIGHT, palette = ColorPalette.ORIGINAL))
        val scale = mutableStateOf(1f)
        val clicks = mutableListOf<String>()
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale.value)) {
                HzTheme(settings.value) {
                    Surface {
                        SettingsScreen(settings.value, permissions.value, { settings.value = it(settings.value) },
                            { clicks += "notifications" }, { clicks += "battery" }, { clicks += "tile" },
                            Modifier.fillMaxSize().safeDrawingPadding(), tileAdded = tile.value)
                    }
                }
            }
        }
        assertStatus(testString(R.string.quick_settings), testString(R.string.tile_added))
        assertStatus(testString(R.string.notifications), testString(R.string.notifications_allowed))
        assertStatus(testString(R.string.battery), testString(R.string.unrestricted))
        TestScreenshots.capture("settings-status-active-light", expectedDark = false, sheet = true)

        // An app-level grant does not override a blocked channel. Battery exemption
        // also cannot turn a restricted-background snapshot into a positive badge.
        compose.runOnIdle {
            permissions.value = allowed.copy(channelImportance = 0, backgroundRestricted = true)
            tile.value = false
            settings.value = settings.value.copy(theme = ThemeMode.DARK)
        }
        assertStatus(testString(R.string.quick_settings), testString(R.string.tile_add))
        assertStatus(testString(R.string.notifications), testString(R.string.channel_blocked))
        assertStatus(testString(R.string.battery), testString(R.string.background_restricted))
        TestScreenshots.capture("settings-status-inactive-dark", expectedDark = true, sheet = true)

        compose.runOnIdle {
            permissions.value = allowed.copy(error = "Read failed")
            tile.value = null
        }
        assertStatus(testString(R.string.quick_settings), testString(R.string.tile_check))
        listOf(testString(R.string.notifications), testString(R.string.battery)).forEach { assertStatus(it, testString(R.string.check_failed)) }

        // Keep the complete row clickable and the indicators visible at 200% font.
        compose.runOnIdle {
            permissions.value = allowed.copy(ignoringBatteryOptimizations = false)
            tile.value = false
            scale.value = 2f
        }
        assertStatus(testString(R.string.quick_settings), testString(R.string.tile_add)).performClick()
        assertStatus(testString(R.string.notifications), testString(R.string.notifications_allowed)).performClick()
        assertStatus(testString(R.string.battery), testString(R.string.optimized)).performClick()
        compose.runOnIdle { assertEquals(listOf("tile", "notifications", "battery"), clicks) }
    }

    private fun assertStatus(title: String, state: String): SemanticsNodeInteraction {
        // With large fonts a whole card can be outside LazyColumn's composed area.
        compose.openCategory(if (title == testString(R.string.quick_settings)) "GENERAL" else "ACCESS")
        return compose.onNodeWithText(title).performScrollTo().assertIsDisplayed().assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, state))
    }
}
