package dev.rodrigo.hzmonitor.advanced

/** A pair is verified as a whole. A failed second write must not silently leave half a profile. */
data class RefreshSettings(val minimum: String?, val peak: String?)

interface RefreshSettingsAccess {
    fun read(): RefreshSettings
    fun writeMinimum(value: String?)
    fun writePeak(value: String?)
}

class SettingsTransaction(private val access: RefreshSettingsAccess) {
    fun apply(before: RefreshSettings, target: RefreshSettings): RefreshSettings {
        try {
            writePair(before, target)
            return access.read().also { check(equivalent(it, target)) { "Settings readback mismatch" } }
        } catch (failure: Exception) {
            val rollback = runCatching {
                // One write may already have succeeded. Read again before deciding write order.
                writePair(access.read(), before)
                check(equivalent(access.read(), before)) { "Rollback readback mismatch" }
            }
            throw SettingsWriteException(rollback.isSuccess, failure).apply {
                rollback.exceptionOrNull()?.let(::addSuppressed)
            }
        }
    }

    private fun writePair(before: RefreshSettings, target: RefreshSettings) {
        val oldMin = before.minimum?.toFloatOrNull() ?: 0f
        val nextMax = target.peak?.toFloatOrNull()
        if (nextMax == null || nextMax < oldMin) {
            access.writeMinimum(target.minimum)
            access.writePeak(target.peak)
        } else {
            access.writePeak(target.peak)
            access.writeMinimum(target.minimum)
        }
    }

    companion object {
        fun equivalent(first: RefreshSettings, second: RefreshSettings): Boolean =
            sameValue(first.minimum, second.minimum) && sameValue(first.peak, second.peak)

        private fun sameValue(first: String?, second: String?): Boolean {
            if (first == second) return true
            val a = first?.toFloatOrNull() ?: return false
            val b = second?.toFloatOrNull() ?: return false
            return a.isFinite() && b.isFinite() && kotlin.math.abs(a - b) < 0.001f
        }
    }
}

class SettingsWriteException(val rolledBack: Boolean, cause: Throwable) :
    IllegalStateException("Refresh settings write failed; rollback=$rolledBack", cause)
