package dev.rodrigo.hzmonitor.display

/** A measured interval, not a rendered frame count. Missing intervals remain gaps. */
data class RefreshRateSpan(val startMillis: Long, val endMillis: Long, val hz: Float)

data class RefreshStatisticsSnapshot(
    val minimumHz: Float? = null,
    val averageHz: Double? = null,
    val maximumHz: Float? = null,
    val observedMillis: Long = 0,
    val active: Boolean = false,
    val windowStartMillis: Long = 0,
    val windowEndMillis: Long = 0,
    val history: List<RefreshRateSpan> = emptyList(),
)

/**
 * Main-thread confined, process-local statistics over DisplayRepository readings.
 * The injected clock must be monotonic (SystemClock.elapsedRealtime on Android).
 * Capture happens on every repository read, before StateFlow can conflate events.
 * There are no timers, display queries, persistent storage or service controls here.
 */
class RefreshRateStatistics(
    private val elapsedRealtimeMillis: () -> Long,
    private val historyWindowMillis: Long = 60_000L,
    private val maxHistorySpans: Int = 8_192,
) {
    init {
        require(historyWindowMillis > 0)
        require(maxHistorySpans > 0)
    }
    private val spans = ArrayDeque<RefreshRateSpan>()
    private var currentHz: Float? = null
    private var currentSince = 0L
    private var lastTime = 0L
    private var minimumHz: Float? = null
    private var maximumHz: Float? = null
    private var completedMillis = 0L
    private var completedHzMillis = 0.0

    /** null pauses accumulation; zero/NaN/infinity are not valid screen rates. */
    fun record(rateHz: Float?) {
        val now = now()
        val validHz = rateHz?.takeIf { it.isFinite() && it > 0f }
        if (validHz != currentHz) {
            finishCurrent(now)
            currentHz = validHz
            currentSince = now
        }
        if (validHz != null) {
            minimumHz = minimumHz?.let { minOf(it, validHz) } ?: validHz
            maximumHz = maximumHz?.let { maxOf(it, validHz) } ?: validHz
        }
        trim(now)
    }

    /** Clear this session only. Retain the current valid reading without a new query. */
    fun reset() {
        currentSince = now()
        spans.clear()
        completedMillis = 0L
        completedHzMillis = 0.0
        minimumHz = currentHz
        maximumHz = currentHz
    }

    /** On-demand projection; repeated UI reads neither add samples nor double-count time. */
    fun snapshot(): RefreshStatisticsSnapshot = snapshot(includeHistory = true)

    /** The collapsed UI only needs session values. Retain the same measured spans in both cases. */
    fun snapshot(includeHistory: Boolean): RefreshStatisticsSnapshot {
        val now = now()
        trim(now)
        val liveMillis = if (currentHz != null) now - currentSince else 0L
        val observed = completedMillis + liveMillis
        val weighted = completedHzMillis + (currentHz?.toDouble() ?: 0.0) * liveMillis
        val windowStart = now - historyWindowMillis
        val history = if (!includeHistory) emptyList() else buildList {
            for (span in spans) add(span.copy(startMillis = maxOf(span.startMillis, windowStart)))
            currentHz?.let { hz ->
                if (liveMillis > 0) add(RefreshRateSpan(maxOf(currentSince, windowStart), now, hz))
            }
        }
        return RefreshStatisticsSnapshot(
            minimumHz = minimumHz,
            averageHz = if (observed > 0) weighted / observed else null,
            maximumHz = maximumHz,
            observedMillis = observed,
            active = currentHz != null,
            windowStartMillis = windowStart,
            windowEndMillis = now,
            history = history,
        )
    }

    private fun finishCurrent(now: Long) {
        val hz = currentHz ?: return
        val duration = now - currentSince
        if (duration > 0) {
            completedMillis += duration
            completedHzMillis += hz.toDouble() * duration
            spans.add(RefreshRateSpan(currentSince, now, hz))
        }
    }

    private fun trim(now: Long) {
        val cutoff = now - historyWindowMillis
        while (spans.isNotEmpty() && spans.first().endMillis <= cutoff) spans.removeFirst()
        // Bound memory even under an event storm. Dropped history stays blank, not interpolated;
        // whole-session min/mean/max are independent of this graph-only retention limit.
        while (spans.size > maxHistorySpans) spans.removeFirst()
    }

    private fun now(): Long {
        // Defensive against a faulty injected clock; never manufacture negative durations.
        lastTime = maxOf(lastTime, elapsedRealtimeMillis())
        return lastTime
    }
}
