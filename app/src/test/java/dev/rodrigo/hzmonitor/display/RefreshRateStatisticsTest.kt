package dev.rodrigo.hzmonitor.display

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class RefreshRateStatisticsTest {
    private class Clock(var time: Long = 0L) {
        fun read() = time
        fun advance(millis: Long) { time += millis }
    }

    @Test fun collapsedProjectionDoesNotCopyOrLoseSpans() {
        val clock = Clock()
        val stats = RefreshRateStatistics(clock::read)
        for (rate in listOf(10f, 60f, null, 119.99f, 120f)) {
            stats.record(rate)
            clock.advance(5_000)
        }
        val original = stats.snapshot()
        assertEquals(4, original.history.size)
        val collapsed = stats.snapshot(includeHistory = false)
        assertEquals(original.copy(history = emptyList()), collapsed)
        assertEquals(original, stats.snapshot())
        clock.advance(40_000)
        val later = stats.snapshot(includeHistory = false)
        assertTrue(later.history.isEmpty())
        assertEquals(later, stats.snapshot().copy(history = emptyList()))
        assertEquals(listOf(60f, 119.99f, 120f), stats.snapshot().history.map { it.hz })
    }

    @Test fun emptySessionHasNoInventedValues() {
        val stats = RefreshRateStatistics({ 12_000L })
        val s = stats.snapshot()
        assertNull(s.minimumHz)
        assertNull(s.maximumHz)
        assertNull(s.averageHz)
        assertEquals(0L, s.observedMillis)
        assertFalse(s.active)
        assertTrue(s.history.isEmpty())
    }

    @Test fun firstReadingHasExtremaButNoAverageUntilTimeElapses() {
        val stats = RefreshRateStatistics({ 0L })
        stats.record(120f)
        val s = stats.snapshot()
        assertEquals(120f, s.minimumHz)
        assertEquals(120f, s.maximumHz)
        assertNull(s.averageHz)
        assertTrue(s.active)
        assertTrue(s.history.isEmpty())
    }

    @Test fun stableReadingAccumulatesWithoutNewCallbacks() {
        val c = Clock()
        val stats = RefreshRateStatistics(c::read)
        stats.record(60f)
        c.advance(10_000L)
        val s = stats.snapshot()
        assertEquals(10_000L, s.observedMillis)
        assertEquals(60.0, s.averageHz!!, 0.000001)
        assertEquals(listOf(RefreshRateSpan(0L, 10_000L, 60f)), s.history)
    }

    @Test fun averageUsesDurationNotNumberOfTransitions() {
        val c = Clock()
        val stats = RefreshRateStatistics(c::read)
        stats.record(60f)
        c.advance(90_000L)
        stats.record(120f)
        c.advance(10_000L)
        val s = stats.snapshot()
        assertEquals(66.0, s.averageHz!!, 0.000001)
        assertEquals(60f, s.minimumHz)
        assertEquals(120f, s.maximumHz)
        assertEquals(100_000L, s.observedMillis)
    }

    @Test fun rawFractionalRatesAreNotRoundedDuringCollection() {
        val c = Clock()
        val stats = RefreshRateStatistics(c::read)
        stats.record(59.94f)
        c.advance(1_000L)
        stats.record(119.99f)
        c.advance(3_000L)
        val s = stats.snapshot()
        assertEquals(59.94f, s.minimumHz)
        assertEquals(119.99f, s.maximumHz)
        assertEquals((59.94f.toDouble() + 3 * 119.99f.toDouble()) / 4, s.averageHz!!, 0.000001)
    }

    @Test fun duplicateReadingsDoNotSplitOrReweightTheInterval() {
        val c = Clock()
        val stats = RefreshRateStatistics(c::read)
        stats.record(80f)
        repeat(100) { c.advance(10); stats.record(80f) }
        val s = stats.snapshot()
        assertEquals(1_000L, s.observedMillis)
        assertEquals(80.0, s.averageHz!!, 0.000001)
        assertEquals(listOf(RefreshRateSpan(0, 1_000L, 80f)), s.history)
    }

    @Test fun snapshotReadsNeverDoubleCountDuration() {
        val c = Clock()
        val stats = RefreshRateStatistics(c::read)
        stats.record(60f)
        repeat(100) { c.advance(10); stats.snapshot() }
        stats.record(120f)
        c.advance(1_000L)
        assertEquals(2_000L, stats.snapshot().observedMillis)
        assertEquals(90.0, stats.snapshot().averageHz!!, 0.000001)
    }

    @Test fun pausingExcludesAllSubsequentTime() {
        val c = Clock()
        val stats = RefreshRateStatistics(c::read)
        stats.record(60f)
        c.advance(1_000L)
        stats.record(null)
        c.advance(30_000L)
        val s = stats.snapshot()
        assertFalse(s.active)
        assertEquals(1_000L, s.observedMillis)
        assertEquals(60.0, s.averageHz!!, 0.000001)
        assertEquals(listOf(RefreshRateSpan(0, 1_000L, 60f)), s.history)
    }

    @Test fun resumePreservesAGapInsteadOfAZeroOrInterpolatedRate() {
        val c = Clock()
        val stats = RefreshRateStatistics(c::read)
        stats.record(60f)
        c.advance(1_000L)
        stats.record(null)
        c.advance(10_000L)
        stats.record(120f)
        c.advance(1_000L)
        val s = stats.snapshot()
        assertEquals(90.0, s.averageHz!!, 0.000001)
        assertEquals(2_000L, s.observedMillis)
        assertEquals(listOf(RefreshRateSpan(0, 1_000L, 60f),
            RefreshRateSpan(11_000L, 12_000L, 120f)), s.history)
    }

    @Test fun allInvalidRatesPauseWithoutChangingExtrema() {
        for (invalid in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)) {
            val c = Clock()
            val stats = RefreshRateStatistics(c::read)
            stats.record(80f)
            c.advance(1_000L)
            stats.record(invalid)
            c.advance(2_000L)
            val s = stats.snapshot()
            assertFalse(s.active)
            assertEquals(1_000L, s.observedMillis)
            assertEquals(80f, s.minimumHz)
            assertEquals(80f, s.maximumHz)
        }
    }

    @Test fun invalidFirstReadingDoesNotStartASession() {
        val c = Clock()
        val stats = RefreshRateStatistics(c::read)
        stats.record(Float.NaN)
        c.advance(1_000L)
        val s = stats.snapshot()
        assertNull(s.averageHz)
        assertNull(s.minimumHz)
        assertTrue(s.history.isEmpty())
        assertEquals(0L, s.observedMillis)
    }

    @Test fun zeroDurationTransitionCannotBiasAverage() {
        val c = Clock()
        val stats = RefreshRateStatistics(c::read)
        stats.record(60f)
        stats.record(120f)
        c.advance(1_000L)
        assertEquals(120.0, stats.snapshot().averageHz!!, 0.000001)
        assertEquals(60f, stats.snapshot().minimumHz)
        assertEquals(1, stats.snapshot().history.size)
    }

    @Test fun resetKeepsTheLiveReadingAndDoesNotPauseCollection() {
        val c = Clock()
        val stats = RefreshRateStatistics(c::read)
        stats.record(10f)
        c.advance(1_000L)
        stats.record(120f)
        c.advance(1_000L)
        stats.reset()
        val reset = stats.snapshot()
        assertTrue(reset.active)
        assertEquals(120f, reset.minimumHz)
        assertEquals(120f, reset.maximumHz)
        assertNull(reset.averageHz)
        assertEquals(0L, reset.observedMillis)
        assertTrue(reset.history.isEmpty())
        c.advance(1_000L)
        assertEquals(120.0, stats.snapshot().averageHz!!, 0.000001)
        assertEquals(listOf(RefreshRateSpan(2_000L, 3_000L, 120f)), stats.snapshot().history)
    }

    @Test fun resetWhilePausedDoesNotResurrectAStaleReading() {
        val c = Clock()
        val stats = RefreshRateStatistics(c::read)
        stats.record(120f)
        c.advance(1_000L)
        stats.record(null)
        stats.reset()
        c.advance(1_000L)
        val s = stats.snapshot()
        assertFalse(s.active)
        assertNull(s.minimumHz)
        assertNull(s.maximumHz)
        assertNull(s.averageHz)
        assertEquals(0L, s.observedMillis)
        assertTrue(s.history.isEmpty())
    }

    @Test fun liveIntervalIsClippedToLastSixtySecondsOnlyInGraph() {
        val c = Clock()
        val stats = RefreshRateStatistics(c::read)
        stats.record(120f)
        c.advance(120_000L)
        val s = stats.snapshot()
        assertEquals(120_000L, s.observedMillis)
        assertEquals(60_000L, s.windowStartMillis)
        assertEquals(120_000L, s.windowEndMillis)
        assertEquals(listOf(RefreshRateSpan(60_000L, 120_000L, 120f)), s.history)
    }

    @Test fun finishedSpansAreClippedAndExpiredHistoryIsRemoved() {
        val c = Clock()
        val stats = RefreshRateStatistics(c::read)
        stats.record(10f)
        c.advance(10_000L)
        stats.record(60f)
        c.advance(40_000L)
        stats.record(120f)
        c.advance(30_000L)
        val s = stats.snapshot()
        assertEquals(listOf(RefreshRateSpan(20_000L, 50_000L, 60f),
            RefreshRateSpan(50_000L, 80_000L, 120f)), s.history)
        assertEquals(10f, s.minimumHz)
        assertEquals(76.25, s.averageHz!!, 0.000001)
    }

    @Test fun longPauseEmptiesGraphButPreservesSessionStatistics() {
        val c = Clock()
        val stats = RefreshRateStatistics(c::read)
        stats.record(48f)
        c.advance(1_000L)
        stats.record(null)
        c.advance(60_000L)
        val s = stats.snapshot()
        assertTrue(s.history.isEmpty())
        assertEquals(48.0, s.averageHz!!, 0.000001)
        assertEquals(1_000L, s.observedMillis)
    }

    @Test fun eventStormBoundsHistoryWithoutChangingSessionAverage() {
        val c = Clock()
        val stats = RefreshRateStatistics(c::read, maxHistorySpans = 4)
        repeat(100) { i -> stats.record(if (i % 2 == 0) 60f else 120f); c.advance(1L) }
        stats.record(null)
        val s = stats.snapshot()
        assertEquals(4, s.history.size)
        assertEquals(96L, s.history.first().startMillis)
        assertEquals(100L, s.observedMillis)
        assertEquals(90.0, s.averageHz!!, 0.000001)
        assertEquals(60f, s.minimumHz)
        assertEquals(120f, s.maximumHz)
    }

    @Test fun clockCannotCreateNegativeDurations() {
        val c = Clock(1_000L)
        val stats = RefreshRateStatistics(c::read)
        stats.record(60f)
        c.time = 500L
        stats.record(120f)
        assertEquals(0L, stats.snapshot().observedMillis)
        c.time = 2_000L
        assertEquals(1_000L, stats.snapshot().observedMillis)
        assertEquals(120.0, stats.snapshot().averageHz!!, 0.000001)
    }

    @Test fun randomizedTimelineMatchesIndependentDurationSum() {
        val random = Random(20260921)
        val c = Clock()
        val stats = RefreshRateStatistics(c::read)
        val rates = listOf(null, 10f, 24f, 30f, 48f, 59.94f, 60f, 80f, 119.99f, 120f)
        var durationSum = 0L
        var weightedSum = 0.0
        val observed = mutableListOf<Float>()
        repeat(5_000) {
            val hz = rates[random.nextInt(rates.size)]
            val duration = random.nextLong(0L, 500L)
            stats.record(hz)
            if (hz != null) {
                observed += hz
                durationSum += duration
                weightedSum += hz.toDouble() * duration
            }
            c.advance(duration)
            val s = stats.snapshot()
            assertEquals(durationSum, s.observedMillis)
            if (durationSum > 0) assertEquals(weightedSum / durationSum, s.averageHz!!, 0.000001)
            assertEquals(observed.minOrNull(), s.minimumHz)
            assertEquals(observed.maxOrNull(), s.maximumHz)
            assertTrue(s.history.all { span -> span.startMillis >= s.windowStartMillis &&
                span.endMillis <= s.windowEndMillis && span.endMillis > span.startMillis })
        }
    }
}
