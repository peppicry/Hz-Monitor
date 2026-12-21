package dev.rodrigo.hzmonitor.advanced

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshRateRulesTest {
    @Test
    fun validRange_acceptsAdaptiveAndFixedProfiles() {
        assertTrue(RefreshRateRules.validRange(0f, 120f))
        assertTrue(RefreshRateRules.validRange(120f, 120f))
        assertTrue(RefreshRateRules.validRange(60f, 120f))
    }

    @Test
    fun validRange_rejectsInvertedOrInvalidValues() {
        assertFalse(RefreshRateRules.validRange(120f, 60f))
        assertFalse(RefreshRateRules.validRange(-1f, 120f))
        assertFalse(RefreshRateRules.validRange(0f, 0f))
    }

    @Test
    fun storedUnlimitedMaximumAllowsADifferentMinimum() {
        assertTrue(RefreshRateRules.validMinimumWithStoredMaximum(60f, Float.POSITIVE_INFINITY))
        assertFalse(RefreshRateRules.validMinimumWithStoredMaximum(120f, 60f))
        assertFalse(RefreshRateRules.validMinimumWithStoredMaximum(60f, Float.NEGATIVE_INFINITY))
        assertFalse(RefreshRateRules.validRange(60f, Float.POSITIVE_INFINITY))
    }

    @Test
    fun confirmed_acceptsEquivalentStoredFloats() {
        assertTrue(RefreshRateRules.confirmed("120.0", 120f))
        assertTrue(RefreshRateRules.confirmed("60", 60f))
        assertFalse(RefreshRateRules.confirmed("59.9", 60f))
        assertFalse(RefreshRateRules.confirmed("119.995", 120f))
        assertTrue(RefreshRateRules.confirmed("120.00001", 120f))
        assertFalse(RefreshRateRules.confirmed("null", 60f))
    }
}
