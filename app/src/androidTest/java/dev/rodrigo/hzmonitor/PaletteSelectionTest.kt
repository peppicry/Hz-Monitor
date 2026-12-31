package dev.rodrigo.hzmonitor

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.graphics.ColorUtils
import androidx.test.platform.app.InstrumentationRegistry
import dev.rodrigo.hzmonitor.settings.AppSettings
import dev.rodrigo.hzmonitor.settings.ColorPalette
import dev.rodrigo.hzmonitor.settings.SettingsStore
import dev.rodrigo.hzmonitor.settings.ThemeMode
import dev.rodrigo.hzmonitor.ui.paletteColorScheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class PaletteSelectionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun tappingAPaletteRecolorsTheAppImmediatelyAndPersistsAcrossRecreation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = context.appGraph
        val original = graph.settings.state.value
        try {
            compose.runOnIdle { graph.settings.update { it.copy(theme = ThemeMode.LIGHT, palette = ColorPalette.ORIGINAL) } }
            compose.onNodeWithText(testString(R.string.hz_nav_settings)).performClick()
            for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                compose.runOnIdle { graph.settings.update { it.copy(theme = mode) } }
                for (palette in ColorPalette.entries) {
                    val tag = "palette_${palette.name}"
                    compose.openCategory("PALETTE")
                    compose.onNodeWithTag(tag).performScrollTo().assertHasClickAction().performClick().assertIsSelected()
                    compose.runOnIdle {
                        assertEquals(palette, graph.settings.state.value.palette)
                        assertEquals(graph.settings.state.value, SettingsStore(context).state.value)
                        assertEquals(original.monitorRequested, graph.settings.state.value.monitorRequested)
                    }
                    // PixelCopy of the app root verifies an actual painted theme change,
                    // independently of the selected-card semantics or stored preference.
                    assertRenderedSurface(palette, mode == ThemeMode.DARK)
                    if (palette == ColorPalette.BLUE || palette == ColorPalette.GRAPHITE) {
                        compose.onNodeWithText(testString(R.string.colors)).performScrollTo()
                        TestScreenshots.capture("palette-${palette.name.lowercase()}-${mode.name.lowercase()}",
                            expectedDark = mode == ThemeMode.DARK, sheet = true)
                    }
                }
            }
            val violet = "palette_VIOLET"
            compose.openCategory("PALETTE")
            compose.onNodeWithTag(violet).performScrollTo().performClick().assertIsSelected()
            compose.activityRule.scenario.recreate()
            compose.openCategory("PALETTE")
            compose.onNodeWithTag(violet).performScrollTo().assertIsSelected()
            assertRenderedSurface(ColorPalette.VIOLET, true)
            compose.onNodeWithTag("close_category").performClick()
            compose.onNode(hasText("Monitor") and hasClickAction()).performClick()
            compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("current_reading"))
            assertRenderedSurface(ColorPalette.VIOLET, true)
            TestScreenshots.capture("palette-violet-monitor-dark", expectedDark = true)
            compose.onNodeWithText(testString(R.string.hz_nav_control)).performClick()
            assertRenderedSurface(ColorPalette.VIOLET, true)
        } finally {
            compose.runOnIdle { graph.settings.update { original } }
        }
    }

    @Test fun existingPreferencesRemainCompatibleAndEachPaletteSurvivesReload() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val isolated = object : ContextWrapper(base) {
            override fun getSharedPreferences(name: String, mode: Int) =
                base.getSharedPreferences("palette_compatibility_test", mode)
        }
        val prefs = isolated.getSharedPreferences("settings", Context.MODE_PRIVATE)
        try {
            assertTrue(prefs.edit().clear().putBoolean("requested", true).putBoolean("auto", true)
                .putBoolean("icon", false).putBoolean("history", false).putString("theme", "DARK")
                .putString("palette_v140", "watermelon").commit())
            val expected = AppSettings(monitorRequested = false, autoStart = true,
                showHistory = false, theme = ThemeMode.DARK, palette = ColorPalette.ORIGINAL)
            assertEquals(expected, SettingsStore(isolated).state.value)
            assertTrue(prefs.edit().putString("palette_v140", "wallpaper").commit())
            assertEquals(expected.copy(palette = ColorPalette.DYNAMIC), SettingsStore(isolated).state.value)
            val store = SettingsStore(isolated)
            ColorPalette.entries.forEach { palette ->
                store.update { it.copy(palette = palette) }
                assertEquals(expected.copy(palette = palette), SettingsStore(isolated).state.value)
            }
            assertTrue(prefs.edit().putString("palette_v140", "unrecognized").commit())
            assertEquals(expected, SettingsStore(isolated).state.value)
        } finally { assertTrue(prefs.edit().clear().commit()) }
    }

    @Test fun paletteTextColorsMeetTheMinimumContrastInLightAndDark() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ColorPalette.entries.forEach { palette ->
            listOf(false, true).forEach { dark ->
                val c = paletteColorScheme(context, palette, dark)
                val pairs = mutableListOf(
                    "primary" to (c.onPrimary to c.primary),
                    "primaryContainer" to (c.onPrimaryContainer to c.primaryContainer),
                    "secondary" to (c.onSecondary to c.secondary),
                    "secondaryContainer" to (c.onSecondaryContainer to c.secondaryContainer),
                    "tertiary" to (c.onTertiary to c.tertiary),
                    "tertiaryContainer" to (c.onTertiaryContainer to c.tertiaryContainer),
                    "surfaceVariant" to (c.onSurfaceVariant to c.surfaceVariant),
                    "secondaryText" to (c.onSurfaceVariant to c.surfaceContainerLow),
                    "background" to (c.onBackground to c.background),
                    "inverse" to (c.inverseOnSurface to c.inverseSurface),
                    "error" to (c.onError to c.error),
                    "errorContainer" to (c.onErrorContainer to c.errorContainer),
                )
                listOf(c.surface, c.surfaceContainerLowest, c.surfaceContainerLow, c.surfaceContainer,
                    c.surfaceContainerHigh, c.surfaceContainerHighest).forEachIndexed { i, color ->
                    pairs += "surface$i" to (c.onSurface to color)
                }
                pairs.forEach { (role, pair) ->
                    val ratio = ColorUtils.calculateContrast(pair.first.toArgb(), pair.second.toArgb())
                    assertTrue("$palette dark=$dark role=$role contrast=$ratio", ratio >= 4.5)
                }
            }
        }
    }

    private fun assertRenderedSurface(palette: ColorPalette, dark: Boolean) {
        val scheme = paletteColorScheme(compose.activity, palette, dark)
        val expected = (if (dark) androidx.compose.ui.graphics.lerp(
            androidx.compose.ui.graphics.Color.Black, scheme.surfaceContainerHigh, .43f)
            else scheme.background).toArgb()
        compose.waitUntil(5_000) {
            val pixels = compose.onNodeWithTag("app_screen_content").captureToImage().toPixelMap()
            pixels[4, pixels.height / 2].toArgb() == expected
        }
    }
}
