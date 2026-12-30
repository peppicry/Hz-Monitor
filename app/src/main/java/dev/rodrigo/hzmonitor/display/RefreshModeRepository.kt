package dev.rodrigo.hzmonitor.display

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.util.DiagnosticLog
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class RefreshMode(val labelRes: Int) {
    STANDARD(R.string.standard), ADAPTIVE(R.string.system_adaptive), UNKNOWN(R.string.unknown_mode);

    companion object {
        const val SAMSUNG_SETTING = "refresh_rate_mode"
        // Samsung secure setting, not Display.Mode or the instantaneous Hz.
        // Other values (including legacy High = 2) are not called adaptive.
        fun fromSamsungSetting(raw: String?): RefreshMode = when (raw?.trim()) {
            "0" -> STANDARD
            "1" -> ADAPTIVE
            else -> UNKNOWN
        }
    }
}

/** Observes the selected mode exposed by the refresh_rate_mode setting while an activity is visible. */
class RefreshModeRepository(
    context: Context,
    private val scope: CoroutineScope,
    private val log: DiagnosticLog,
    private val privilegedRead: suspend () -> String?,
) {
    private val resolver = context.applicationContext.contentResolver
    private val owners = mutableSetOf<String>()
    private val mutable = MutableStateFlow(RefreshMode.UNKNOWN)
    val state = mutable.asStateFlow()
    private var readJob: Job? = null
    private var observing = false
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { refresh() }
    }

    fun acquire(owner: String) {
        owners.add(owner)
        if (!observing) {
            try {
                resolver.registerContentObserver(Settings.Secure.getUriFor(RefreshMode.SAMSUNG_SETTING), false, observer)
                observing = true
            } catch (error: Exception) { log.event("REFRESH_MODE_OBSERVER_FAILED", error = error) }
        }
        refresh()
    }

    fun release(owner: String) {
        owners.remove(owner)
        if (owners.isEmpty()) {
            readJob?.cancel()
            if (observing) resolver.unregisterContentObserver(observer)
            observing = false
        }
    }

    fun refresh() {
        if (owners.isEmpty()) return
        readJob?.cancel()
        readJob = scope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    try { Settings.Secure.getString(resolver, RefreshMode.SAMSUNG_SETTING) }
                    catch (_: SecurityException) { null }
                }
                val value = if (raw == null) privilegedRead() else raw
                val mode = RefreshMode.fromSamsungSetting(value)
                if (mode != mutable.value) log.event("SELECTED_REFRESH_MODE", "mode=$mode raw=$value")
                mutable.value = mode
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutable.value = RefreshMode.UNKNOWN
                log.event("SELECTED_REFRESH_MODE_READ_FAILED", error = error)
            }
        }
    }
}
