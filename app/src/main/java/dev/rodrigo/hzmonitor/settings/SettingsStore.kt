package dev.rodrigo.hzmonitor.settings

import android.content.Context
import dev.rodrigo.hzmonitor.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val labelRes: Int) { SYSTEM(R.string.system), LIGHT(R.string.light), DARK(R.string.dark), AMOLED(R.string.amoled) }

enum class AppFont(val labelRes: Int, val storageKey: String) {
    SYSTEM(R.string.system, "system"),
    MANROPE(R.string.manrope, "manrope");

    companion object {
        fun fromStorage(value: String?): AppFont =
            entries.firstOrNull { it.storageKey == value } ?: SYSTEM
    }
}

data class AppSettings(
    val monitorRequested: Boolean = false, val autoStart: Boolean = false,
    val showHistory: Boolean = true, val theme: ThemeMode = ThemeMode.SYSTEM,
    val palette: ColorPalette = ColorPalette.ORIGINAL,
    val statusBarFont: StatusBarFont = StatusBarFont.CURRENT,
    val appFont: AppFont = AppFont.SYSTEM,
    val motion: Boolean = true,
    val haptics: Boolean = true,
    val manualPalette: ColorPalette = ColorPalette.ORIGINAL,
) {
    fun selectPalette(value: ColorPalette): AppSettings =
        if (value == ColorPalette.DYNAMIC && palette != ColorPalette.DYNAMIC)
            copy(palette = value, manualPalette = palette)
        else copy(palette = value)

    // Keep the approved notification renderer unchanged. There is no separate icon toggle.
    val iconHz: Boolean get() = true
}
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val storedStatusBarFont = prefs.getString("status_bar_font", null)
    private val mutable = MutableStateFlow(AppSettings(
        prefs.getBoolean("requested", false) && prefs.getBoolean("icon", true),
        prefs.getBoolean("auto", false), prefs.getBoolean("history", true),
        ThemeMode.entries.firstOrNull { it.name == prefs.getString("theme", "SYSTEM") } ?: ThemeMode.SYSTEM,
        ColorPalette.fromStorage(prefs.getString("palette_v140", null)),
        StatusBarFont.fromStorage(storedStatusBarFont),
        AppFont.fromStorage(prefs.getString("app_font", null)),
        prefs.getBoolean("ui_motion", true),
        prefs.getBoolean("ui_haptics", true),
        ColorPalette.fromStorage(prefs.getString("manual_palette", null)),
    ))
    init {
        val editor = prefs.edit()
        var changed = false
        // Migrate the two legacy switches once, before any automatic restore can run.
        if (prefs.contains("icon")) {
            editor.putBoolean("requested", mutable.value.monitorRequested).remove("icon")
            changed = true
        }
        // Bungee Outline was replaced by Anton; preserve the user's non-default choice.
        if (storedStatusBarFont == StatusBarFont.LEGACY_BUNGEE_STORAGE_KEY) {
            editor.putString("status_bar_font", StatusBarFont.ANTON.storageKey)
            changed = true
        }
        if (prefs.contains("native_status_icon")) {
            editor.remove("native_status_icon")
            changed = true
        }
        if (changed) editor.apply()
    }
    val state = mutable.asStateFlow()
    fun update(change: (AppSettings) -> AppSettings) {
        val s = change(mutable.value)
        prefs.edit().putBoolean("requested", s.monitorRequested).putBoolean("auto", s.autoStart)
            .putBoolean("history", s.showHistory)
            .putString("theme", s.theme.name)
            .putString("palette_v140", s.palette.storageKey)
            .putString("status_bar_font", s.statusBarFont.storageKey)
            .putString("app_font", s.appFont.storageKey)
            .putBoolean("ui_motion", s.motion).putBoolean("ui_haptics", s.haptics)
            .putString("manual_palette", s.manualPalette.storageKey).apply()
        mutable.value = s
    }
}
