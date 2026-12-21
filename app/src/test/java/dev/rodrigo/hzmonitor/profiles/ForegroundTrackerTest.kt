package dev.rodrigo.hzmonitor.profiles

import org.junit.Assert.*
import org.junit.Test

class ForegroundTrackerTest {
    private fun event(time: Long, type: Int, pkg: String, activity: String = "Main") = ForegroundEvent(time, type, pkg, activity)
    @Test fun noHistoryDoesNotGuessAnApplication() { assertNull(ForegroundTracker().packageName()) }
    @Test fun switchingAppsTracksResumedAndPausedActivities() {
        val t = ForegroundTracker()
        t.accept(event(1, 1, "a")); assertEquals("a", t.packageName())
        t.accept(event(2, 2, "a")); t.accept(event(3, 1, "b")); assertEquals("b", t.packageName())
    }
    @Test fun multipleResumedPackagesAreAmbiguous() {
        val t = ForegroundTracker(); t.accept(event(1, 1, "a")); t.accept(event(2, 1, "b"))
        assertNull(t.packageName()); t.accept(event(3, 2, "a")); assertEquals("b", t.packageName())
    }
    @Test fun overlappingQueriesDoNotReplayOldForegroundEvents() {
        val t = ForegroundTracker()
        val a = event(1, 1, "a"); val pause = event(2, 2, "a"); val b = event(3, 1, "b")
        listOf(a, pause, b, a, pause, b).forEach(t::accept)
        assertEquals("b", t.packageName())
    }
    @Test fun distinctEventsAtTheSameTimestampAreNotLost() {
        val t = ForegroundTracker(); t.accept(event(1, 1, "a"))
        t.accept(event(2, 2, "a")); t.accept(event(2, 1, "b")); assertEquals("b", t.packageName())
    }
    @Test fun stoppingAnOlderActivityDoesNotRemoveTheNewOne() {
        val t = ForegroundTracker(); t.accept(event(1, 1, "a", "First"))
        t.accept(event(2, 1, "a", "Second")); t.accept(event(3, 23, "a", "First"))
        assertEquals("a", t.packageName()); t.accept(event(4, 2, "a", "Second")); assertNull(t.packageName())
    }
    @Test fun resetDiscardsSessionHistory() {
        val t = ForegroundTracker(); t.accept(event(100, 1, "a")); t.clear()
        assertNull(t.packageName()); t.accept(event(1, 1, "b")); assertEquals("b", t.packageName())
    }
}
