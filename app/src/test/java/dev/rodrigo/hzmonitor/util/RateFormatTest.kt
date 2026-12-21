package dev.rodrigo.hzmonitor.util

import org.junit.Assert.*
import org.junit.Test

class RateFormatTest {
    @Test fun knownRatesHaveExactIcons() {
        listOf(10, 24, 30, 48, 60, 80, 120).forEach {
            assertEquals(it, RateFormat.iconRate(it.toFloat()))
            assertEquals(it.toString(), RateFormat.number(it.toFloat()))
        }
    }
    @Test fun samsungReportedValueUses120TextAndIcon() {
        // Regression: screenshot reported 120.00001 and showed the generic Hz icon.
        val raw = 120.00001f
        assertEquals("120", RateFormat.number(raw))
        assertEquals("120 Hz", RateFormat.hz(raw))
        assertEquals(120, RateFormat.iconRate(raw))
        assertEquals("120.00001", RateFormat.rawNumber(raw))
    }
    @Test fun smallDeviationsOnEitherSideOfEveryKnownRateUseItsIcon() {
        listOf(10, 24, 30, 48, 60, 80, 120).forEach { nominal ->
            listOf(-0.0001f, 0.0001f).forEach { deviation ->
                val raw = nominal.toFloat() + deviation
                assertEquals(nominal.toString(), RateFormat.number(raw))
                assertEquals(nominal, RateFormat.iconRate(raw))
            }
        }
    }
    @Test fun valuesOutsideToleranceDoNotBecomeKnownRates() {
        listOf(119.9989f, 120.0011f, 59.9989f, 60.0011f).forEach {
            assertEquals(RateFormat.rawNumber(it), RateFormat.number(it))
            assertNull(RateFormat.iconRate(it))
        }
        listOf(119.9991f, 120.0009f).forEach {
            assertEquals("120", RateFormat.number(it))
            assertEquals(120, RateFormat.iconRate(it))
        }
    }
    @Test fun unknownRatesStillUseGenericIcon() {
        assertEquals("90", RateFormat.number(90.00001f))
        assertNull(RateFormat.iconRate(90.00001f))
        assertEquals("90.5", RateFormat.number(90.5f))
        assertNull(RateFormat.iconRate(90.5f))
    }
    @Test fun tinyPositiveRatesAreNotFormattedAsZero() {
        assertEquals("0.00001", RateFormat.number(0.00001f))
        assertNull(RateFormat.iconRate(0.00001f))
    }
    @Test fun fractionsAreNotRoundedIntoKnownIcons() {
        assertEquals("59.94", RateFormat.number(59.94f))
        assertNull(RateFormat.iconRate(59.94f))
        assertNull(RateFormat.iconRate(119.99f))
        assertNull(RateFormat.iconRate(90f))
        assertEquals("120", RateFormat.number(120f))
    }
    @Test fun invalidReadingsRemainUnknown() {
        listOf(null, Float.NaN, Float.POSITIVE_INFINITY, 0f, -1f).forEach {
            assertEquals("—", RateFormat.number(it))
            assertEquals("—", RateFormat.rawNumber(it))
            assertNull(RateFormat.iconRate(it))
        }
    }
}
