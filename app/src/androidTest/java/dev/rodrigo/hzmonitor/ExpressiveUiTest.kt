package dev.rodrigo.hzmonitor

import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.graphics.ColorUtils
import dev.rodrigo.hzmonitor.settings.*
import dev.rodrigo.hzmonitor.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ExpressiveUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun navigationPreservesScrollAndSelectedDestinationWithAndWithoutMotion() {
        val store = compose.activity.appGraph.settings
        val before = store.state.value
        try {
            for (motion in listOf(true, false)) {
                compose.runOnIdle { store.update { it.copy(motion = motion, haptics = motion) } }
                compose.onNodeWithTag("nav_2").performClick().assertIsSelected()
                val about = compose.onNodeWithTag("category_ABOUT")
                compose.onNodeWithTag("expressiveSettings").performScrollToNode(hasTestTag("category_ABOUT"))
                about.performScrollTo().assertIsDisplayed()
                val y = about.fetchSemanticsNode().boundsInRoot.top
                compose.onNodeWithTag("nav_1").performClick().assertIsSelected()
                compose.onNodeWithTag("nav_0").performClick().assertIsSelected()
                compose.onNodeWithTag("nav_2").performClick().assertIsSelected()
                about.assertIsDisplayed()
                assertEquals(y, about.fetchSemanticsNode().boundsInRoot.top, 2f)
                compose.onNodeWithTag("nav_0").performClick().assertIsSelected()
            }
        } finally {
            compose.runOnIdle { store.update { before } }
        }
    }

    @Test fun allFacetsHaveDistinctSurfacesAndReadableTextAcrossPalettes() {
        for (dark in listOf(false, true)) for (palette in ColorPalette.entries) {
            val seed = expressiveScheme(paletteColorScheme(compose.activity, palette, dark)).primary
            val samples = Facet.entries.map { facetColors(seed, dark, it) }
            assertEquals(9, samples.map { it.surface.toArgb() }.distinct().size)
            for (sample in samples) {
                val decor = ColorUtils.compositeColors(sample.accent.copy(alpha = .115f).toArgb(),
                    sample.surface.toArgb())
                for (paint in listOf(sample.text, sample.detail, sample.accent)) {
                    assertTrue(ColorUtils.calculateContrast(paint.toArgb(), sample.surface.toArgb()) >= 4.5)
                }
                for (text in listOf(sample.text, sample.detail)) {
                    assertTrue(ColorUtils.calculateContrast(text.toArgb(), decor) >= 4.5)
                }
                assertTrue(ColorUtils.calculateContrast(ink(sample.accent).toArgb(), sample.accent.toArgb()) >= 4.5)
            }
        }
    }

    @Test fun shortcutsPersistAndReturnToPreviousPaletteWithoutChangingMonitoring() {
        val store = compose.activity.appGraph.settings
        val before = store.state.value
        try {
            compose.runOnIdle { store.update { it.copy(theme = ThemeMode.SYSTEM, palette = ColorPalette.BLUE,
                motion = true, haptics = true) } }
            compose.onNodeWithTag("nav_2").performClick()
            compose.onNodeWithTag("quick_haptic").performScrollTo().assertIsOn().performClick().assertIsOff()
            compose.onNodeWithTag("quick_motion").performScrollTo().assertIsOn().performClick().assertIsOff()
            val dynamic = compose.onNodeWithTag("quick_dynamic").performScrollTo()
            if (systemPalette(compose.activity, false) != null) {
                dynamic.performClick().assertIsOn()
                compose.runOnIdle {
                    assertEquals(ColorPalette.DYNAMIC, store.state.value.palette)
                    assertEquals(ColorPalette.BLUE, SettingsStore(compose.activity).state.value.manualPalette)
                }
                dynamic.performClick().assertIsOff()
            } else dynamic.assertIsNotEnabled()
            compose.onNodeWithTag("quick_theme").performScrollTo().performClick()
            compose.onNodeWithTag("quick_theme_AMOLED").performClick()
            compose.activityRule.scenario.recreate()
            compose.onNodeWithTag("quick_motion").assertIsOff()
            compose.onNodeWithTag("quick_haptic").assertIsOff()
            compose.runOnIdle {
                val persisted = SettingsStore(compose.activity).state.value
                assertEquals(ThemeMode.AMOLED, persisted.theme)
                assertEquals(ColorPalette.BLUE, persisted.palette)
                assertFalse(persisted.motion)
                assertFalse(persisted.haptics)
                assertEquals(before.monitorRequested, persisted.monitorRequested)
                assertEquals(before.statusBarFont, persisted.statusBarFont)
            }
            compose.openCategory("UPDATES")
            compose.onNodeWithTag("check_updates").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("close_category").performClick()
            compose.openCategory("ABOUT")
            compose.onNodeWithText(testString(R.string.x_version, BuildConfig.VERSION_NAME)).performScrollTo().assertIsDisplayed()
        } finally {
            compose.runOnIdle { store.update { before } }
        }
    }
}
