package dev.rodrigo.hzmonitor.display

data class DisplayDimensions(val width: Int, val height: Int) {
    val label: String get() = "$width × $height"
}

data class AppliedResolution(val base: DisplayDimensions, val overrideSize: DisplayDimensions? = null) {
    val dimensions: DisplayDimensions get() = overrideSize ?: base
    val forced: Boolean get() = overrideSize != null && overrideSize != base
}

enum class BrightnessMode(val label: String) {
    AUTOMATIC("Automático"), MANUAL("Manual"), UNKNOWN("Não informado")
}

data class DisplayDetails(
    val resolution: AppliedResolution? = null,
    val hdrFormats: List<String>? = null,
    val densityDpi: Int? = null,
    val smallestWidthDp: Int? = null,
    val brightness: BrightnessMode = BrightnessMode.UNKNOWN,
) {
    val hdrLabel: String get() = when {
        hdrFormats == null -> "Não informado"
        hdrFormats.isEmpty() -> "Não suportado"
        else -> hdrFormats.distinct().joinToString(" · ")
    }
}

/** Accept only a complete, successful `wm size` response; errors are not a default size. */
object DisplaySizeParser {
    private val physical = Regex("Physical size:\\s*([0-9]+)x([0-9]+)")
    private val overridden = Regex("Override size:\\s*([0-9]+)x([0-9]+)")

    fun parse(output: String?): AppliedResolution? {
        val lines = output?.lineSequence()?.map(String::trim)?.filter(String::isNotEmpty)?.toList()
            ?: return null
        if (lines.size !in 1..2) return null
        val base = dimensions(physical.matchEntire(lines[0])) ?: return null
        val overrideSize = if (lines.size == 2) dimensions(overridden.matchEntire(lines[1])) ?: return null else null
        return AppliedResolution(base, overrideSize)
    }

    private fun dimensions(match: MatchResult?): DisplayDimensions? {
        val width = match?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 } ?: return null
        val height = match.groupValues[2].toIntOrNull()?.takeIf { it > 0 } ?: return null
        return DisplayDimensions(width, height)
    }
}
