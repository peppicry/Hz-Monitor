package dev.rodrigo.hzmonitor

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import dev.rodrigo.hzmonitor.settings.*
import org.junit.Assert.*
import org.junit.Test

class SettingsMigrationTest {
    @Test fun fontPreferencesPersistAndLegacyBungeeMigratesToAnton() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val isolated = object : ContextWrapper(base) {
            override fun getSharedPreferences(name: String, mode: Int) =
                base.getSharedPreferences("font_migration_test", mode)
        }
        val prefs = isolated.getSharedPreferences("settings", Context.MODE_PRIVATE)
        try {
            assertTrue(prefs.edit().clear()
                .putString("app_font", "manrope")
                .putString("status_bar_font", "bungee_outline").commit())
            val migrated = SettingsStore(isolated)
            assertEquals(AppFont.MANROPE, migrated.state.value.appFont)
            assertEquals(StatusBarFont.ANTON, migrated.state.value.statusBarFont)
            assertEquals("anton", prefs.getString("status_bar_font", null))
            migrated.update { it.copy(appFont = AppFont.SYSTEM, statusBarFont = StatusBarFont.BANGERS) }
            val reloaded = SettingsStore(isolated).state.value
            assertEquals(AppFont.SYSTEM, reloaded.appFont)
            assertEquals(StatusBarFont.BANGERS, reloaded.statusBarFont)
        } finally { assertTrue(prefs.edit().clear().commit()) }
    }

    @Test fun removesObsoleteNativePreferenceAndPreservesNotificationPreferences() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val isolated = object : ContextWrapper(base) {
            override fun getSharedPreferences(name: String, mode: Int) =
                base.getSharedPreferences("native_status_indicator_test", mode)
        }
        val prefs = isolated.getSharedPreferences("settings", Context.MODE_PRIVATE)
        try {
            assertTrue(prefs.edit().clear()
                .putBoolean("native_status_icon", true)
                .putBoolean("requested", true)
                .putBoolean("auto", true)
                .putString("status_bar_font", StatusBarFont.BANGERS.storageKey).commit())
            val expected = AppSettings(monitorRequested = true, autoStart = true, statusBarFont = StatusBarFont.BANGERS)
            val store = SettingsStore(isolated)
            assertEquals(expected, store.state.value)
            assertTrue(store.state.value.iconHz)
            assertFalse(prefs.contains("native_status_icon"))
            store.update { it.copy(monitorRequested = false) }
            assertEquals(expected.copy(monitorRequested = false), SettingsStore(isolated).state.value)
            assertFalse(prefs.contains("native_status_icon"))
        } finally { assertTrue(prefs.edit().clear().commit()) }
    }

    @Test fun migrationPreservesOnlyPreviouslyEnabledNumbersAndNeverRepeats() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val isolated = object : ContextWrapper(base) {
            override fun getSharedPreferences(name: String, mode: Int) =
                base.getSharedPreferences("single_control_migration_test", mode)
        }
        val prefs = isolated.getSharedPreferences("settings", Context.MODE_PRIVATE)
        try {
            for (requested in listOf(false, true)) for (icon in listOf(false, true)) {
                assertTrue(prefs.edit().clear().putBoolean("requested", requested).putBoolean("icon", icon)
                    .putBoolean("auto", true).putBoolean("history", false).putString("theme", "DARK")
                    .putString("palette_v140", "violet").putString("unrelated", "keep").commit())
                val expected = AppSettings(monitorRequested = requested && icon, autoStart = true,
                    showHistory = false, theme = ThemeMode.DARK, palette = ColorPalette.VIOLET)
                val store = SettingsStore(isolated)
                assertEquals(expected, store.state.value)
                assertEquals(expected, SettingsStore(isolated).state.value)
                assertFalse(prefs.contains("icon"))
                assertEquals("keep", prefs.getString("unrelated", null))
                assertTrue(store.state.value.iconHz)
                store.update { it.copy(monitorRequested = true) }
                assertEquals(expected.copy(monitorRequested = true), SettingsStore(isolated).state.value)
                store.update { it.copy(monitorRequested = false) }
                assertEquals(expected.copy(monitorRequested = false), SettingsStore(isolated).state.value)
                assertFalse(prefs.contains("icon"))
            }
            assertTrue(prefs.edit().clear().commit())
            assertEquals(AppSettings(), SettingsStore(isolated).state.value)
            // The legacy icon switch defaulted to true when its key was absent.
            assertTrue(prefs.edit().putBoolean("requested", true).commit())
            assertTrue(SettingsStore(isolated).state.value.monitorRequested)
        } finally { assertTrue(prefs.edit().clear().commit()) }
    }
}
