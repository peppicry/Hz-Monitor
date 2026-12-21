package dev.rodrigo.hzmonitor.display

import dev.rodrigo.hzmonitor.model.DisplayModeInfo
import dev.rodrigo.hzmonitor.model.DisplaySnapshot
import org.junit.Assert.*
import org.junit.Test

class DisplayRatesTest {
    private val active = DisplayModeInfo(1, 1080, 2340, 60f)
    private fun snapshot(modes: List<DisplayModeInfo>) = DisplaySnapshot(0, "Display", 48f, active, modes, 2)

    @Test fun onlyOffersRatesAvailableAtTheCurrentResolution() {
        val rates = DisplayRates.available(snapshot(listOf(active, DisplayModeInfo(2, 1440, 3120, 120f))))
        assertEquals(listOf(60f), rates)
    }

    @Test fun removesDuplicatesAndInvalidValuesWithoutRoundingFractionalRates() {
        val rates = DisplayRates.available(snapshot(listOf(active, active.copy(id = 2),
            active.copy(id = 3, refreshRate = 59.94f), active.copy(id = 4, refreshRate = Float.NaN))))
        assertEquals(listOf(60f, 59.94f), rates)
    }

    @Test fun uncommonDeviceRateIsReturnedWithoutAHardcodedAllowList() {
        val rates = DisplayRates.available(snapshot(listOf(active,
            active.copy(id = 5, refreshRate = 140f), active.copy(id = 6, refreshRate = 96f))))
        assertEquals(listOf(140f, 96f, 60f), rates)
    }

    @Test fun supportedRatesNeverReplaceTheLogicalReading() {
        val display = snapshot(listOf(active, active.copy(id = 2, refreshRate = 120f)))
        assertEquals(listOf(120f, 60f), DisplayRates.available(display))
        assertEquals(48f, display.logicalRefreshRate)
    }

    @Test fun seamlessAlternativesArePreservedWithoutBecomingSelectableModes() {
        val mode = active.copy(alternativeRefreshRates = listOf(48f, 120f))
        assertEquals(listOf(48f, 120f), mode.alternativeRefreshRates)
        assertEquals(listOf(60f), DisplayRates.available(snapshot(listOf(mode))))
    }

    @Test fun absentDisplayHasNoSelectableRates() {
        assertTrue(DisplayRates.available(null).isEmpty())
    }
}
