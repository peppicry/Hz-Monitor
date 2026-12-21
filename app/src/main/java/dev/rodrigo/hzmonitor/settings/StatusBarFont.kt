package dev.rodrigo.hzmonitor.settings

enum class StatusBarFont(val label: String, val storageKey: String) {
    CURRENT("Atual", "current"),
    RACING_SANS("Racing Sans One", "racing_sans"),
    KALAM_BOLD("Kalam Bold", "kalam_bold"),
    BANGERS("Bangers", "bangers"),
    ANTON("Anton", "anton");

    companion object {
        const val LEGACY_BUNGEE_STORAGE_KEY = "bungee_outline"

        fun fromStorage(value: String?): StatusBarFont = when (value) {
            LEGACY_BUNGEE_STORAGE_KEY -> ANTON
            else -> entries.firstOrNull { it.storageKey == value } ?: CURRENT
        }
    }
}
