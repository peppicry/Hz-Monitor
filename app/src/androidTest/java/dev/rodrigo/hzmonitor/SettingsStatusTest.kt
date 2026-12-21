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
        assertStatus("Painel rápido", "Adicionado")
        assertStatus("Notificações", "Permitidas")
        assertStatus("Bateria", "Sem otimização")
        TestScreenshots.capture("settings-status-active-light", expectedDark = false)

        // An app-level grant does not override a blocked channel. Battery exemption
        // also cannot turn a restricted-background snapshot into a positive badge.
        compose.runOnIdle {
            permissions.value = allowed.copy(channelImportance = 0, backgroundRestricted = true)
            tile.value = false
            settings.value = settings.value.copy(theme = ThemeMode.DARK)
        }
        assertStatus("Painel rápido", "Adicionar botão")
        assertStatus("Notificações", "Canal bloqueado")
        assertStatus("Bateria", "Segundo plano restrito")
        TestScreenshots.capture("settings-status-inactive-dark", expectedDark = true)

        compose.runOnIdle {
            permissions.value = allowed.copy(error = "Read failed")
            tile.value = null
        }
        assertStatus("Painel rápido", "Verificar ou adicionar")
        listOf("Notificações", "Bateria").forEach { assertStatus(it, "Não foi possível verificar") }

        // Keep the complete row clickable and the indicators visible at 200% font.
        compose.runOnIdle {
            permissions.value = allowed.copy(ignoringBatteryOptimizations = false)
            tile.value = false
            scale.value = 2f
        }
        assertStatus("Painel rápido", "Adicionar botão").performClick()
        assertStatus("Notificações", "Permitidas").performClick()
        assertStatus("Bateria", "Otimizada").performClick()
        compose.runOnIdle { assertEquals(listOf("tile", "notifications", "battery"), clicks) }
    }

    private fun assertStatus(title: String, state: String): SemanticsNodeInteraction {
        // With large fonts a whole card can be outside LazyColumn's composed area.
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(title))
        return compose.onNodeWithText(title).performScrollTo().assertIsDisplayed().assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, state))
    }
}
