package dev.rodrigo.hzmonitor.util

import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.round

object RateFormat {
    // Presentation tolerance only. Never modify the repository's raw readings.
    private const val INTEGER_TOLERANCE_HZ = 0.001

    fun valid(rate: Float?): Float? = rate?.takeIf { it.isFinite() && it > 0f }
    private fun presentationRate(rate: Float?): Float? = valid(rate)?.let {
        val nearest = round(it.toDouble())
        if (nearest > 0 && abs(it.toDouble() - nearest) <= INTEGER_TOLERANCE_HZ) nearest.toFloat() else it
    }

    // Diagnostics retain the Float representation, including 120.00001.
    fun rawNumber(rate: Float?): String = valid(rate)?.let {
        BigDecimal(it.toString()).stripTrailingZeros().toPlainString()
    } ?: "—"
    // UI, notification text and icon selection share the same normalization.
    // 120.00001 -> 120, but 59.94 and 119.99 remain distinct fractional rates.
    fun number(rate: Float?): String = rawNumber(presentationRate(rate))
    fun hz(rate: Float?) = "${number(rate)} Hz"
    fun iconRate(rate: Float?): Int? = when (presentationRate(rate)) {
        10f -> 10; 24f -> 24; 30f -> 30; 48f -> 48; 60f -> 60; 80f -> 80; 120f -> 120
        else -> null
    }
}
