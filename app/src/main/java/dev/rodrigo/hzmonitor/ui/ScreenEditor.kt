package dev.rodrigo.hzmonitor.ui

import androidx.compose.runtime.saveable.listSaver
import dev.rodrigo.hzmonitor.screen.ScreenRequest
import dev.rodrigo.hzmonitor.screen.ScreenSize
import dev.rodrigo.hzmonitor.screen.ScreenSnapshot
import kotlin.math.roundToInt

// The editor offers continuous input. ScreenRequest.validate remains the final
// authority, including the area limit on an otherwise valid pair of sides.
internal val dpiRange = 72..1200
internal val pixelRange = 200..8192

internal data class ScreenDraft(
    val width: String = "",
    val height: String = "",
    val density: String = "",
    val changeSize: Boolean = true,
    val changeDensity: Boolean = true,
    val ratio: ScreenSize? = null,
    val custom: Boolean = false,
    val edited: Boolean = false,
    val resetSize: Boolean = false,
    val resetDensity: Boolean = false,
) {
    val widthPx get() = width.toIntOrNull()?.takeIf { it in pixelRange }
    val heightPx get() = height.toIntOrNull()?.takeIf { it in pixelRange }
    val dpi get() = density.toIntOrNull()?.takeIf { it in dpiRange }

    fun request(): ScreenRequest? {
        val size = if (changeSize && !resetSize)
            ScreenSize(widthPx ?: return null, heightPx ?: return null) else null
        val value = if (changeDensity && !resetDensity) dpi ?: return null else null
        if (!changeSize && !changeDensity) return null
        return ScreenRequest(size, value, changeSize && resetSize, changeDensity && resetDensity)
            .takeIf { runCatching { it.validate() }.isSuccess }
    }

    fun select(size: ScreenSize) = copy(
        width = size.width.toString(), height = size.height.toString(),
        ratio = ratio?.takeIf { scaled(size.width.toString(), it.height, it.width) == size.height.toString() },
        custom = false, edited = true, resetSize = false,
    )

    fun withWidth(text: String) = copy(
        width = text, height = ratio?.let { scaled(text, it.height, it.width) } ?: height,
        edited = true, custom = true, resetSize = false,
    )

    fun withHeight(text: String) = copy(
        height = text, width = ratio?.let { scaled(text, it.width, it.height) } ?: width,
        edited = true, custom = true, resetSize = false,
    )

    fun lock(original: ScreenSize?): ScreenDraft {
        val next = copy(ratio = original, edited = true)
        return when {
            original == null -> next
            widthPx != null -> next.withWidth(width)
            heightPx != null -> next.withHeight(height)
            else -> next
        }
    }

    fun withDensity(text: String) = copy(density = text, edited = true, resetDensity = false)
    fun slide(value: Float) = withDensity(value.roundToInt().coerceIn(dpiRange).toString())
    fun step(delta: Int) = dpi?.let { slide((it + delta).toFloat()) } ?: this

    companion object {
        fun from(snapshot: ScreenSnapshot?, preset: ScreenRequest? = null): ScreenDraft {
            val size = preset?.size ?: if (preset?.resetSize == true) snapshot?.defaultSize else snapshot?.size
            val dpi = preset?.density ?: if (preset?.resetDensity == true) snapshot?.defaultDensity else snapshot?.density
            return ScreenDraft(
                size?.width?.toString().orEmpty(), size?.height?.toString().orEmpty(), dpi?.toString().orEmpty(),
                changeSize = preset?.changesSize ?: true, changeDensity = preset?.changesDensity ?: true,
                edited = preset != null, resetSize = preset?.resetSize == true, resetDensity = preset?.resetDensity == true,
            )
        }

        val Saver = listSaver<ScreenDraft, Any>(
            save = { listOf(it.width, it.height, it.density, it.changeSize, it.changeDensity,
                it.ratio?.width ?: 0, it.ratio?.height ?: 0, it.custom, it.edited, it.resetSize, it.resetDensity) },
            restore = { ScreenDraft(it[0] as String, it[1] as String, it[2] as String, it[3] as Boolean, it[4] as Boolean,
                if (it[5] == 0) null else ScreenSize(it[5] as Int, it[6] as Int),
                it[7] as Boolean, it[8] as Boolean, it[9] as Boolean, it[10] as Boolean) },
        )

        private fun scaled(text: String, to: Int, from: Int): String =
            text.toIntOrNull()?.let { (it.toDouble() * to / from).roundToInt().toString() }.orEmpty()
    }
}

// Multiple refresh rates can share one physical mode size. Do not invent modes
// by multiplying the current resolution, or use marketing labels to infer them.
internal fun resolutionChoices(modes: List<ScreenSize>, original: ScreenSize?): List<ScreenSize> =
    modes.map { size ->
        if (original != null && (original.width > original.height) != (size.width > size.height))
            ScreenSize(size.height, size.width) else size
    }.distinct().filter { runCatching { ScreenRequest(size = it).validate() }.isSuccess }
        .sortedBy { it.width.toLong() * it.height }

internal data class ScreenScale(val size: ScreenSize, val density: Int) {
    val widthDp get() = size.width * 160f / density
    val heightDp get() = size.height * 160f / density
    val smallestDp get() = minOf(widthDp, heightDp).roundToInt()
    fun dpScale(viewportWidth: Float) = viewportWidth / widthDp
}

internal fun ScreenRequest.projection(current: ScreenSnapshot?): ScreenScale? {
    val pixels = size ?: (if (resetSize) current?.defaultSize else current?.size) ?: return null
    val dpi = density ?: (if (resetDensity) current?.defaultDensity else current?.density) ?: return null
    return ScreenScale(pixels, dpi)
}

internal fun confirmationTime(deadline: Long, now: Long) = (deadline - now).coerceIn(0L, 20_000L)
