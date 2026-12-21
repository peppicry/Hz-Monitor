package dev.rodrigo.hzmonitor.profiles

import dev.rodrigo.hzmonitor.display.DisplayRates
import dev.rodrigo.hzmonitor.model.DisplayModeInfo
import dev.rodrigo.hzmonitor.model.DisplaySnapshot
import org.junit.Assert.*
import org.junit.Test

class AppProfileTest {
    private fun snapshot(vararg rates: Float): DisplaySnapshot {
        val modes = rates.mapIndexed { id, rate -> DisplayModeInfo(id, 1440, 3120, rate) }
        return DisplaySnapshot(0, "Test display", 120f, modes.last(), modes, 2)
    }

    @Test fun choicesComeFromTheDeviceNotTheModelName() {
        val s22Example = DisplayRates.available(snapshot(24f, 48f, 60f, 90f, 120f))
        val s25Example = DisplayRates.available(snapshot(10f, 24f, 30f, 48f, 60f, 80f, 120f))
        assertTrue(90f in s22Example); assertFalse(80f in s22Example)
        assertTrue(80f in s25Example); assertFalse(90f in s25Example)
        assertEquals(listOf(120f, 80f, 60f, 48f, 30f, 24f, 10f), s25Example)
    }
    @Test fun modesFromAnotherResolutionAreNotSelectable() {
        val original = snapshot(60f, 80f, 120f)
        val other = DisplayModeInfo(99, 1080, 2340, 90f)
        assertEquals(listOf(120f, 80f, 60f), DisplayRates.available(original.copy(supportedModes = original.supportedModes + other)))
    }
    @Test fun duplicatedModesDoNotProduceDuplicateButtons() {
        assertEquals(listOf(120f, 80f), DisplayRates.available(snapshot(80f, 80f, 120f)))
    }
    @Test fun missingSnapshotProvidesNoInventedRates() { assertTrue(DisplayRates.available(null).isEmpty()) }
    @Test fun fixedUnsupportedRateIsRejected() {
        assertFalse(AppProfile(ProfileMode.FIXED, 90f, 90f).isAvailable(listOf(60f, 80f, 120f)))
    }
    @Test fun adaptiveUsesZeroAsNoMinimumNotAsAReportedPanelRate() {
        assertTrue(AppProfile(ProfileMode.ADAPTIVE, 0f, 80f).isAvailable(listOf(60f, 80f)))
        assertFalse(AppProfile(ProfileMode.ADAPTIVE, 60f, 80f).isValid())
    }
    @Test fun rangeRequiresBothEndsAndCorrectOrder() {
        val rates = listOf(24f, 60f, 80f, 120f)
        assertTrue(AppProfile(ProfileMode.RANGE, 24f, 80f).isAvailable(rates))
        assertFalse(AppProfile(ProfileMode.RANGE, 90f, 120f).isAvailable(rates))
        assertFalse(AppProfile(ProfileMode.RANGE, 120f, 80f).isAvailable(rates))
    }
    @Test fun invalidNumericInputsAreRejected() {
        assertFalse(AppProfile(ProfileMode.FIXED, Float.NaN, Float.NaN).isValid())
        assertFalse(AppProfile(ProfileMode.RANGE, 0f, Float.POSITIVE_INFINITY).isValid())
        assertFalse(AppProfile(ProfileMode.FIXED, 0f, 0f).isValid())
    }
    @Test fun searchMatchesLabelsAccentsPackagesAndCase() {
        val app = ProfileApp("com.example.settings", "Configurações")
        assertTrue(app.matches("configuracoes")); assertTrue(app.matches("EXAMPLE.SET"))
        assertTrue(app.matches("  ")); assertFalse(app.matches("camera"))
    }
    @Test fun switchingResolutionInvalidatesAnAlreadySavedProfile() {
        val saved = AppProfile(ProfileMode.FIXED, 80f, 80f)
        assertTrue(saved.isAvailable(DisplayRates.available(snapshot(60f, 80f, 120f))))
        assertFalse(saved.isAvailable(DisplayRates.available(snapshot(60f, 90f, 120f))))
    }
}
