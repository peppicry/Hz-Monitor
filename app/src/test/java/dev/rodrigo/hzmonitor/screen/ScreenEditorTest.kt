package dev.rodrigo.hzmonitor.screen

import dev.rodrigo.hzmonitor.ui.*
import org.junit.Assert.*
import org.junit.Test

class ScreenEditorTest {
    private val native = ScreenSize(1080, 2340)
    private val current = ScreenSnapshot(native, ScreenSize(720, 1560), 450, 320)
    private val original = ScreenDraft.from(current)

    @Test fun optionsComeOnlyFromDistinctValidReportedModes() {
        val incompatible = ScreenSize(8000, 8000)
        val modes = listOf(native, native, incompatible, ScreenSize(1560, 720), ScreenSize(0, 0))
        assertEquals(listOf(current.size, native), resolutionChoices(modes, native))
        assertEquals(listOf(ScreenSize(1560, 720), ScreenSize(2340, 1080)),
            resolutionChoices(modes, ScreenSize(2340, 1080)))
        assertTrue(resolutionChoices(emptyList(), native).isEmpty())
    }

    @Test fun lockUsesOriginalRatioRoundsAndDoesNotSilentlyClamp() {
        val draft = original.lock(native)
        assertEquals("2340", draft.withWidth("1080").height)
        assertEquals("720", draft.withHeight("1560").width)
        assertEquals("867", draft.withWidth("400").height)
        assertEquals("", draft.withHeight("").width)
        assertNull(draft.withWidth("8192").request())
        assertEquals("720", draft.lock(null).withHeight("1960").width)
        assertNull(draft.select(ScreenSize(1200, 1900)).ratio)
    }

    @Test fun editorLimitsStayAlignedWithApplicationValidation() {
        for (dpi in listOf(1, 71, 72, 450, 1200, 1201)) {
            val value = original.withDensity(dpi.toString()).request()
            assertEquals(runCatching { ScreenRequest(density = dpi).validate() }.isSuccess, value != null)
        }
        for (size in listOf(ScreenSize(200, 200), ScreenSize(199, 850), ScreenSize(8192, 4096),
            ScreenSize(8192, 4097), ScreenSize(8193, 240), ScreenSize(500, 8192))) {
            assertEquals(runCatching { ScreenRequest(size).validate() }.isSuccess, original.select(size).request() != null)
        }
        assertNull(original.withWidth("").request())
        assertNull(original.withHeight("bad").request())
        assertNull(original.withDensity("").request())
        assertNull(original.copy(changeSize = false, changeDensity = false).request())
    }

    @Test fun allDensityControlsUseTheSameInteger() {
        val moved = original.withDensity("384").step(1).slide(385.6f)
        assertEquals("386", moved.density)
        assertEquals(385, moved.step(-1).request()?.density)
        assertEquals(1200, moved.slide(1600f).step(1).dpi)
        assertEquals(72, moved.slide(60f).step(-1).dpi)
        assertNull(moved.withDensity("").step(-1).dpi)
        assertEquals(320, original.dpi)
    }

    @Test fun partialRequestsRetainOnlyTheirChosenParameters() {
        val density = original.withWidth("").copy(changeSize = false).request()!!
        assertEquals(ScreenRequest(density = 320), density)
        assertEquals(ScreenScale(current.size, 320), density.projection(current))
        assertNull(density.projection(null))
        val size = original.withDensity("").copy(changeDensity = false).request()!!
        assertEquals(ScreenRequest(size = current.size), size)
        assertEquals(ScreenScale(current.size, current.density), size.projection(current))
        assertNull(size.projection(null))
    }

    @Test fun simulationUsesLogicalPixelsAndDensityRatherThanPhysicalDpi() {
        val proposed = ScreenRequest(native, 384).projection(null)!!
        assertEquals(450, proposed.smallestDp)
        assertEquals(450f, proposed.widthDp, .001f)
        assertEquals(975f, proposed.heightDp, .001f)
        assertEquals(450, ScreenScale(ScreenSize(2340, 1080), 384).smallestDp)
        val doubled = proposed.copy(density = 768)
        assertEquals(2 * proposed.dpScale(220f), doubled.dpScale(220f), .0001f)
        assertEquals(proposed.dpScale(220f),
            doubled.copy(size = ScreenSize(2160, 4680)).dpScale(220f), .0001f)
        assertEquals(360, original.request()!!.projection(current)!!.smallestDp)
    }

    @Test fun savedRequestsRoundTripWithoutAddingOrChangingAnyParameter() {
        for (preset in listOf(ScreenRequest(density = 384), ScreenRequest(native),
            ScreenRequest(native, 450), ScreenRequest(resetSize = true, density = 480),
            ScreenRequest(resetDensity = true), ScreenRequest(resetSize = true, resetDensity = true))) {
            assertEquals(preset, ScreenDraft.from(current, preset).request())
            assertEquals(preset, ScreenDraft.from(null, preset).request())
        }
        val reset = ScreenDraft.from(current, ScreenRequest(resetDensity = true))
        assertEquals(ScreenScale(current.size, 450), reset.request()!!.projection(current))
        assertEquals(ScreenRequest(density = 451), reset.step(1).request())
    }

    @Test fun countdownIsBoundedAndUsesAnAbsoluteDeadline() {
        val deadline = 100_000L
        assertEquals(20_000L, confirmationTime(deadline, 1_000L))
        assertEquals(6_750L, confirmationTime(deadline, 93_250L))
        assertEquals(1L, confirmationTime(deadline, 99_999L))
        assertEquals(0L, confirmationTime(deadline, 100_000L))
        assertEquals(0L, confirmationTime(deadline, 110_000L))
    }
}
