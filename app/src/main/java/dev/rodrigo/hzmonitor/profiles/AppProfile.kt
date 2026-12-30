package dev.rodrigo.hzmonitor.profiles

import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.advanced.RefreshRateRules
import dev.rodrigo.hzmonitor.advanced.RefreshSettings
import dev.rodrigo.hzmonitor.util.RateFormat
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

enum class ProfileMode(val labelRes: Int) {
    FIXED(R.string.fixed), ADAPTIVE(R.string.adaptive), RANGE(R.string.range)
}

data class AppProfile(val mode: ProfileMode, val minimumHz: Float, val maximumHz: Float) {
    fun isValid(): Boolean = RefreshRateRules.validRange(minimumHz, maximumHz) && when (mode) {
        ProfileMode.FIXED -> sameRate(minimumHz, maximumHz)
        ProfileMode.ADAPTIVE -> minimumHz == 0f
        ProfileMode.RANGE -> true
    }

    fun isAvailable(rates: List<Float>): Boolean = isValid() &&
        rates.any { sameRate(it, maximumHz) } &&
        (minimumHz == 0f || rates.any { sameRate(it, minimumHz) })

    fun settings() = RefreshSettings(
        RefreshRateRules.hzValue(minimumHz), RefreshRateRules.hzValue(maximumHz)
    )

    fun summary(context: android.content.Context): String = when (mode) {
        ProfileMode.FIXED -> context.getString(R.string.profile_fixed, RateFormat.hz(maximumHz))
        ProfileMode.ADAPTIVE -> context.getString(R.string.adaptive_summary, RateFormat.hz(maximumHz))
        ProfileMode.RANGE -> if (minimumHz == 0f) context.getString(R.string.profile_up_to, RateFormat.hz(maximumHz))
            else "${RateFormat.number(minimumHz)}–${RateFormat.hz(maximumHz)}"
    }

    companion object {
        fun sameRate(first: Float, second: Float): Boolean =
            first.isFinite() && second.isFinite() && abs(first - second) < 0.001f
    }
}

data class ProfileConfiguration(
    val enabled: Boolean = false,
    val profiles: Map<String, AppProfile> = emptyMap(),
    val error: Int? = null,
)

data class ProfileApp(val packageName: String, val label: String) {
    fun matches(query: String): Boolean {
        val key = searchKey(query.trim())
        return key.isEmpty() || searchKey(label).contains(key) || searchKey(packageName).contains(key)
    }
}

private fun searchKey(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
    .filterNot { Character.getType(it) == Character.NON_SPACING_MARK.toInt() }
    .lowercase(Locale.ROOT)
