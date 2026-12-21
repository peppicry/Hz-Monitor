package dev.rodrigo.hzmonitor.advanced

import kotlin.math.abs

object RefreshRateRules {
    fun validRange(minHz: Float, maxHz: Float): Boolean =
        minHz.isFinite() && maxHz.isFinite() && minHz >= 0f && maxHz > 0f && minHz <= maxHz

    fun validMinimumWithStoredMaximum(minHz: Float, storedMaxHz: Float): Boolean =
        if (storedMaxHz == Float.POSITIVE_INFINITY) minHz.isFinite() && minHz >= 0f
        else validRange(minHz, storedMaxHz)

    fun cleanSetting(raw: String?): String? =
        raw?.trim()?.takeUnless { it.isBlank() || it.equals("null", ignoreCase = true) }

    fun confirmed(raw: String?, expected: Float): Boolean {
        val actual = cleanSetting(raw)?.toFloatOrNull() ?: return false
        return actual.isFinite() && expected.isFinite() && abs(actual - expected) < 0.001f
    }

    fun hzValue(value: Float): String =
        if (value % 1f == 0f) value.toInt().toString() else value.toString()
}
