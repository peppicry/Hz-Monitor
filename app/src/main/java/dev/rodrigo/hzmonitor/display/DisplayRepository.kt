package dev.rodrigo.hzmonitor.display

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import dev.rodrigo.hzmonitor.model.*
import dev.rodrigo.hzmonitor.util.DiagnosticLog
import dev.rodrigo.hzmonitor.util.RateFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Sole reader of DisplayManager. Main-thread confined; Activity and Service share it. */
class DisplayRepository(context: Context, private val log: DiagnosticLog) {
    private val manager = context.getSystemService(DisplayManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val executor = java.util.concurrent.Executor { handler.post(it) }
    private val owners = mutableSetOf<String>()
    private var registered = false
    private val mutable = MutableStateFlow(DisplayState())
    val state = mutable.asStateFlow()
    val statistics = RefreshRateStatistics(SystemClock::elapsedRealtime)
    private val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = changed(displayId, "added")
        override fun onDisplayRemoved(displayId: Int) = changed(displayId, "removed")
        override fun onDisplayChanged(displayId: Int) = changed(displayId, "changed")
        private fun changed(id: Int, event: String) {
            if (registered && id == Display.DEFAULT_DISPLAY) refresh("listener:$event")
        }
    }
    fun acquire(owner: String) {
        checkMain()
        owners.add(owner)
        if (!registered) {
            try {
                if (Build.VERSION.SDK_INT >= 36) {
                    manager.registerDisplayListener(executor,
                        DisplayManager.EVENT_TYPE_DISPLAY_ADDED or DisplayManager.EVENT_TYPE_DISPLAY_REMOVED or
                            DisplayManager.EVENT_TYPE_DISPLAY_CHANGED or DisplayManager.EVENT_TYPE_DISPLAY_REFRESH_RATE or
                            DisplayManager.EVENT_TYPE_DISPLAY_STATE, listener)
                } else manager.registerDisplayListener(listener, handler)
                registered = true
                log.event("DISPLAY_LISTENER_REGISTERED", "owner=$owner sdk=${Build.VERSION.SDK_INT}")
            } catch (error: Exception) {
                log.event("DISPLAY_LISTENER_FAILED", error = error)
                statistics.record(null)
                mutable.value = mutable.value.copy(observing = false, error = error.toString())
                return
            }
        }
        refresh("acquire:$owner")
    }
    fun release(owner: String) {
        checkMain()
        owners.remove(owner)
        if (registered && owners.isEmpty()) {
            manager.unregisterDisplayListener(listener)
            registered = false
            statistics.record(null)
            mutable.value = mutable.value.copy(observing = false)
            log.event("DISPLAY_LISTENER_UNREGISTERED", owner)
        }
    }
    fun refresh(reason: String) {
        checkMain()
        try {
            val d = manager.getDisplay(Display.DEFAULT_DISPLAY)
            if (d == null || !d.isValid) {
                statistics.record(null)
                mutable.value = mutable.value.copy(snapshot = null, observing = registered,
                    error = "Display principal indisponível")
                log.event("DISPLAY_UNAVAILABLE", reason)
                return
            }
            val logical = RateFormat.valid(d.refreshRate)
            val mode = d.mode.toInfo()
            val snapshot = DisplaySnapshot(d.displayId, d.name, logical, mode,
                d.supportedModes.map { it.toInfo() }, d.state)
            statistics.record(logical.takeIf { registered && snapshot.powerState == Display.STATE_ON })
            val old = mutable.value.snapshot
            if (old?.supportedModes != snapshot.supportedModes) {
                log.event("DISPLAY_SUPPORTED_MODES", snapshot.supportedModes.joinToString("; ") {
                    "id=${it.id} resolution=${it.resolution} rate=${it.refreshRate} alternatives=${it.alternativeRefreshRates}"
                })
            }
            val now = System.currentTimeMillis()
            val rateChanged = old?.logicalRefreshRate != logical
            val modeChanged = old?.activeMode != mode
            if (rateChanged) log.event("REFRESH_RATE_CHANGED", "logical=${old?.logicalRefreshRate}->$logical source=$reason")
            if (modeChanged) log.event("DISPLAY_MODE_CHANGED", "old=${old?.activeMode} new=$mode source=$reason")
            if (old?.powerState != snapshot.powerState) log.event("DISPLAY_STATE_CHANGED", "state=${snapshot.powerState} source=$reason")
            // Keep raw transitions in logs; avoid repeating visually identical values in the UI history.
            val historyChanged = old == null || RateFormat.number(old.logicalRefreshRate) != RateFormat.number(logical)
            val history = if (historyChanged)
                (listOf(RateChange(now, logical, mode.id, mode.refreshRate)) + mutable.value.history).take(40)
            else mutable.value.history
            mutable.value = DisplayState(snapshot = snapshot, observing = registered, history = history)
        } catch (error: Exception) {
            log.event("DISPLAY_READ_FAILED", reason, error)
            statistics.record(null)
            mutable.value = mutable.value.copy(snapshot = null, observing = registered,
                error = error.toString())
        }
    }
    private fun Display.Mode.toInfo() = DisplayModeInfo(
        modeId, physicalWidth, physicalHeight, refreshRate,
        if (Build.VERSION.SDK_INT >= 31) alternativeRefreshRates.toList() else emptyList(),
    )
    private fun checkMain() = check(Looper.myLooper() == Looper.getMainLooper())
}

