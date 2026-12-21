package dev.rodrigo.hzmonitor

import android.os.ParcelFileDescriptor
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import dev.rodrigo.hzmonitor.settings.ColorPalette
import dev.rodrigo.hzmonitor.quicksettings.TilePresenceStore
import dev.rodrigo.hzmonitor.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TilePresenceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun systemTileAddRemoveUpdatesSettingsAndPersistsTheConfirmedState() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = context.appGraph
        val component = "${context.packageName}/.quicksettings.MonitorTileService"
        try {
            compose.runOnIdle { graph.settings.update { it.copy(theme = ThemeMode.DARK, palette = ColorPalette.ORIGINAL) } }
            // Shell calls belong only to this disposable AOSP emulator test. The app
            // itself still uses the user-approved requestAddTileService dialog.
            shell("cmd statusbar add-tile $component")
            compose.waitUntil(10_000) { graph.tilePresence.state.value == true }
            assertEquals(true, TilePresenceStore(context, graph.log).state.value)
            compose.onNodeWithText("Ajustes").performClick()
            tileRow("Adicionado")
            compose.activityRule.scenario.recreate()
            tileRow("Adicionado").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("O botão já está no painel rápido.").fetchSemanticsNodes().isNotEmpty()
            }
            val revisionBeforeRemoval = graph.tilePresence.revision
            shell("cmd statusbar remove-tile $component")
            compose.waitUntil(10_000) { graph.tilePresence.state.value == false }
            tileRow("Adicionar botão")
            assertEquals(false, TilePresenceStore(context, graph.log).state.value)
            compose.runOnIdle {
                // A late result from an earlier dialog must not undo the removal.
                graph.tilePresence.recordRequestResult(true, revisionBeforeRemoval)
                assertEquals(false, graph.tilePresence.state.value)
            }
        } finally {
            shell("cmd statusbar remove-tile $component")
        }
    }

    private fun tileRow(state: String): SemanticsNodeInteraction =
        compose.onNodeWithText("Painel rápido").performScrollTo().assertIsDisplayed().assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, state))

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command))
            .bufferedReader().use { it.readText().trim() }
}
