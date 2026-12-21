package dev.rodrigo.hzmonitor.profiles

/** Usage events describe resumed activities, not a guaranteed focused window. Fail closed
 * when multiple packages are resumed (split screen / multi-resume). No usage history is saved. */
data class ForegroundEvent(val time: Long, val type: Int, val packageName: String, val activity: String)

class ForegroundTracker {
    private val resumed = mutableMapOf<String, MutableSet<String>>()
    private var lastTime = Long.MIN_VALUE
    private val atLastTime = mutableSetOf<ForegroundEvent>()

    fun accept(event: ForegroundEvent) {
        if (event.time < lastTime || event in atLastTime) return
        if (event.time > lastTime) {
            atLastTime.clear()
            lastTime = event.time
        }
        atLastTime.add(event)
        if (event.packageName.isBlank()) return
        when (event.type) {
            RESUMED -> resumed.getOrPut(event.packageName) { mutableSetOf() }.add(event.activity)
            PAUSED, STOPPED -> resumed[event.packageName]?.let {
                it.remove(event.activity)
                if (it.isEmpty()) resumed.remove(event.packageName)
            }
        }
    }

    fun packageName(): String? = resumed.keys.singleOrNull()
    fun clear() { resumed.clear(); atLastTime.clear(); lastTime = Long.MIN_VALUE }

    companion object {
        const val RESUMED = 1
        const val PAUSED = 2
        const val STOPPED = 23
    }
}
