package dev.rodrigo.hzmonitor

import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import dev.rodrigo.hzmonitor.settings.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class StatusBarFontLayoutTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command))
        .bufferedReader().use { it.readText().trim() }

    @Test fun allOptionsRemainReachableWithLargeText() {
        val graph = compose.activity.appGraph
        val originalSettings = graph.settings.state.value
        val originalScale = shell("settings get system font_scale")
        try {
            // A Dialog has its own window density. Change the actual emulator setting
            // so this covers its text as well as the parent activity's text.
            shell("settings put system font_scale 2.0")
            compose.waitUntil(10_000) { compose.activity.resources.configuration.fontScale >= 1.99f }
            compose.runOnIdle { graph.settings.update { it.copy(theme = ThemeMode.DARK) } }
            compose.onNodeWithText(testString(R.string.hz_nav_settings)).performClick()
            fun openPicker() {
                compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("status_font_selector"))
                compose.onNodeWithTag("status_font_selector").performScrollTo().performClick()
                compose.onNodeWithTag("status_font_options").assertIsDisplayed()
            }
            for (font in StatusBarFont.entries) {
                openPicker()
                compose.onNodeWithTag("status_font_option_${font.name}").performScrollTo()
                    .assertIsDisplayed().assertHasClickAction().performClick()
                compose.runOnIdle { assertEquals(font, graph.settings.state.value.statusBarFont) }
            }
            openPicker()
            compose.onNodeWithTag("status_font_option_ANTON").performScrollTo().assertIsSelected()
            compose.waitForIdle()
            InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(300, 5_000)
            TestScreenshots.capture("font-picker-large-text")
            compose.onNodeWithText(testString(R.string.close)).performClick()
        } finally {
            if (originalScale == "null" || originalScale.isBlank()) shell("settings delete system font_scale")
            else {
                check(originalScale.toFloatOrNull() != null)
                shell("settings put system font_scale $originalScale")
            }
            val expectedScale = originalScale.toFloatOrNull() ?: 1f
            compose.waitUntil(10_000) { compose.activity.resources.configuration.fontScale == expectedScale }
            compose.runOnIdle { graph.settings.update { originalSettings } }
        }
    }
}
