package dev.rodrigo.hzmonitor.screen

/** Display 0's logical size in its natural orientation, not physical panel pixels. */
data class ScreenSize(val width: Int, val height: Int) {
    val label: String get() = "$width × $height"
}

data class ScreenSnapshot(
    val defaultSize: ScreenSize,
    val overrideSize: ScreenSize?,
    val defaultDensity: Int,
    val overrideDensity: Int?,
) {
    val size: ScreenSize get() = overrideSize ?: defaultSize
    val density: Int get() = overrideDensity ?: defaultDensity
}

/** null means leave that parameter alone; reset is a separate, explicit operation. */
data class ScreenRequest(
    val size: ScreenSize? = null,
    val density: Int? = null,
    val resetSize: Boolean = false,
    val resetDensity: Boolean = false,
) {
    val changesSize: Boolean get() = size != null || resetSize
    val changesDensity: Boolean get() = density != null || resetDensity
    fun validate() {
        require(changesSize || changesDensity) { ScreenNotice.CHOOSE_TARGET.name }
        require(!(size != null && resetSize) && !(density != null && resetDensity)) { ScreenNotice.INVALID_OPERATION.name }
        // App guardrails, not a claim about which values a particular panel supports.
        size?.let {
            require(it.width in 200..8192 && it.height in 200..8192 &&
                it.width.toLong() * it.height <= 33_554_432L) { ScreenNotice.DIMENSION_LIMITS.name }
        }
        density?.let { require(it in 72..1200) { ScreenNotice.DENSITY_LIMITS.name } }
    }

    /** Keep saved presets intact, but avoid rewriting a parameter that already has the requested effective value. */
    fun forApplicationAgainst(current: ScreenSnapshot) = ScreenRequest(
        size = size?.takeUnless { it == current.size },
        density = density?.takeUnless { it == current.density },
        resetSize = resetSize && current.overrideSize != null,
        resetDensity = resetDensity && current.overrideDensity != null,
    )

    /**
     * Android may canonicalize an explicit value equal to its default by clearing the forced override.
     * Verify requested parameters by effective value, while still requiring untouched parameters to
     * remain exactly untouched.
     */
    fun matches(before: ScreenSnapshot, actual: ScreenSnapshot): Boolean {
        val sizeMatches = when {
            resetSize -> actual.overrideSize == null && actual.size == actual.defaultSize
            size != null -> actual.size == size
            else -> actual.size == before.size && actual.overrideSize == before.overrideSize
        }
        val densityMatches = when {
            resetDensity -> actual.overrideDensity == null && actual.density == actual.defaultDensity
            density != null -> actual.density == density
            else -> actual.density == before.density && actual.overrideDensity == before.overrideDensity
        }
        return sizeMatches && densityMatches
    }

    fun target(before: ScreenSnapshot) = before.copy(
        overrideSize = if (changesSize) size else before.overrideSize,
        overrideDensity = if (changesDensity) density else before.overrideDensity,
    )
}

data class ScreenBackup(val before: ScreenSnapshot, val sizeChanged: Boolean, val densityChanged: Boolean) {
    fun request() = ScreenRequest(
        size = before.overrideSize.takeIf { sizeChanged },
        density = before.overrideDensity.takeIf { densityChanged },
        resetSize = sizeChanged && before.overrideSize == null,
        resetDensity = densityChanged && before.overrideDensity == null,
    )
}

data class ScreenPreset(val id: String, val name: String, val legend: String, val request: ScreenRequest) {
    fun validate() {
        require(id.isNotBlank() && id.length <= 80)
        require(name.isNotBlank() && name.length <= 64) { ScreenNotice.NAME_LIMIT.name }
        require(legend.length <= 240) { ScreenNotice.LEGEND_LIMIT.name }
        request.validate()
    }
}

interface ScreenAccess {
    fun read(): ScreenSnapshot
    fun writeSize(value: ScreenSize?)
    fun writeDensity(value: Int?)
}

/** Strict readers: errors and unknown output are not silently treated as system defaults. */
object ScreenOutput {
    fun dimensions(value: String): ScreenSize {
        val match = Regex("([0-9]+)[x,]([0-9]+)").matchEntire(value.trim())
            ?: error(ScreenNotice.INVALID_RESOLUTION.name)
        val width = match.groupValues[1].toIntOrNull()?.takeIf { it > 0 }
            ?: error(ScreenNotice.INVALID_WIDTH.name)
        val height = match.groupValues[2].toIntOrNull()?.takeIf { it > 0 }
            ?: error(ScreenNotice.INVALID_HEIGHT.name)
        return ScreenSize(width, height)
    }
    fun setting(value: String): String? = value.trim().let { if (it == "null" || it.isEmpty()) null else it }
    fun density(value: String): Int = value.toIntOrNull()?.takeIf { it > 0 }
        ?: error(ScreenNotice.INVALID_DENSITY.name)
}
