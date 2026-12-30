package dev.rodrigo.hzmonitor.settings

import dev.rodrigo.hzmonitor.R

enum class ColorPalette(val labelRes: Int, val storageKey: String) {
    // Keep the existing keys so updating preserves both previous palette choices.
    ORIGINAL(R.string.original, "watermelon"),
    BLUE(R.string.blue, "blue"),
    VIOLET(R.string.violet, "violet"),
    GREEN(R.string.green, "green"),
    GRAPHITE(R.string.graphite, "graphite"),
    DYNAMIC(R.string.dynamic, "wallpaper");

    companion object {
        fun fromStorage(value: String?): ColorPalette = entries.firstOrNull { it.storageKey == value } ?: ORIGINAL
    }
}
