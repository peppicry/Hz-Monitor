package dev.rodrigo.hzmonitor.settings

enum class ColorPalette(val label: String, val storageKey: String) {
    // Keep the existing keys so updating preserves both previous palette choices.
    ORIGINAL("Original", "watermelon"),
    BLUE("Azul", "blue"),
    VIOLET("Violeta", "violet"),
    GREEN("Verde", "green"),
    GRAPHITE("Grafite", "graphite"),
    DYNAMIC("Cores do sistema", "wallpaper");

    companion object {
        fun fromStorage(value: String?): ColorPalette = entries.firstOrNull { it.storageKey == value } ?: ORIGINAL
    }
}
