package dev.rodrigo.hzmonitor.advanced

import org.junit.Assert.*
import org.junit.Test

class SettingsTransactionTest {
    private class Device(var values: RefreshSettings) : RefreshSettingsAccess {
        val writes = mutableListOf<String>()
        var failAt = -1
        var failurePersists = false
        var ignoreAt = -1
        override fun read() = values
        override fun writeMinimum(value: String?) = write("min", value)
        override fun writePeak(value: String?) = write("peak", value)
        private fun write(key: String, value: String?) {
            writes += key
            if (writes.size == failAt || (failurePersists && writes.size >= failAt)) error("Lost connection")
            if (writes.size == ignoreAt) return
            val next = if (key == "min") values.copy(minimum = value) else values.copy(peak = value)
            val min = next.minimum?.toFloatOrNull()
            val max = next.peak?.toFloatOrNull()
            check(min == null || max == null || min <= max) { "Invalid intermediate range" }
            values = next
        }
    }

    @Test fun loweringFixedRateDoesNotCreateAnInvertedIntermediateRange() {
        val device = Device(RefreshSettings("120", "120"))
        val target = RefreshSettings("60", "60")
        assertEquals(target, SettingsTransaction(device).apply(device.values, target))
        assertEquals(listOf("min", "peak"), device.writes)
    }

    @Test fun raisingFixedRateDoesNotCreateAnInvertedIntermediateRange() {
        val device = Device(RefreshSettings("60", "60"))
        val target = RefreshSettings("120", "120")
        assertEquals(target, SettingsTransaction(device).apply(device.values, target))
        assertEquals(listOf("peak", "min"), device.writes)
    }

    @Test fun adaptiveRangeAndFractionalRateArePreserved() {
        val device = Device(RefreshSettings("60", "60"))
        val target = RefreshSettings("0", "119.88")
        assertEquals(target, SettingsTransaction(device).apply(device.values, target))
    }

    @Test fun secondWriteFailureRestoresTheEntirePreviousPair() {
        val original = RefreshSettings("0", "120")
        val device = Device(original).apply { failAt = 2 }
        val error = assertThrows(SettingsWriteException::class.java) {
            SettingsTransaction(device).apply(original, RefreshSettings("60", "60"))
        }
        assertTrue(error.rolledBack)
        assertEquals(original, device.values)
    }

    @Test fun ignoredSystemWriteIsNotReportedAsSuccess() {
        val original = RefreshSettings("0", "120")
        val device = Device(original).apply { ignoreAt = 2 }
        val error = assertThrows(SettingsWriteException::class.java) {
            SettingsTransaction(device).apply(original, RefreshSettings("60", "60"))
        }
        assertTrue(error.rolledBack)
        assertEquals(original, device.values)
    }

    @Test fun rollbackFailureIsExplicit() {
        val original = RefreshSettings("0", "120")
        val device = Device(original).apply { failAt = 2; failurePersists = true }
        val error = assertThrows(SettingsWriteException::class.java) {
            SettingsTransaction(device).apply(original, RefreshSettings("60", "60"))
        }
        assertFalse(error.rolledBack)
        assertTrue(error.suppressed.isNotEmpty())
    }

    @Test fun restoringMissingKeysDeletesThemInsteadOfWritingZero() {
        val device = Device(RefreshSettings("60", "60"))
        val target = RefreshSettings(null, null)
        assertEquals(target, SettingsTransaction(device).apply(device.values, target))
    }

    @Test fun restoringOemInfinityIsSupported() {
        val device = Device(RefreshSettings("60", "60"))
        val target = RefreshSettings("0", "Infinity")
        assertEquals(target, SettingsTransaction(device).apply(device.values, target))
    }

    @Test fun nullAndZeroAreNotEquivalentButNumericSpellingsAre() {
        assertFalse(SettingsTransaction.equivalent(RefreshSettings(null, null), RefreshSettings("0", null)))
        assertTrue(SettingsTransaction.equivalent(RefreshSettings("60.0", "120"), RefreshSettings("60", "120.0")))
        assertFalse(SettingsTransaction.equivalent(RefreshSettings("60", "119.99"), RefreshSettings("60", "120")))
    }
}
