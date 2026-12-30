package dev.rodrigo.hzmonitor.display

import android.content.Context
import android.database.ContentObserver
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Display
import dev.rodrigo.hzmonitor.model.DisplayState
import dev.rodrigo.hzmonitor.util.DiagnosticLog
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** Read-only screen details, collected only while the activity is visible. No Hz polling. */
class DisplayDetailsRepository(
    context: Context,
    private val scope: CoroutineScope,
    private val displayState: StateFlow<DisplayState>,
    private val log: DiagnosticLog,
    private val readDisplaySize: suspend () -> String?,
) {
    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver
    private val manager = appContext.getSystemService(DisplayManager::class.java)
    private val owners = mutableSetOf<String>()
    private val mutable = MutableStateFlow(DisplayDetails())
    val state = mutable.asStateFlow()
    private var resolutionJob: Job? = null
    private var modeJob: Job? = null
    private var observing = false
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            if (owners.isNotEmpty()) readPublicDetails()
        }
    }

    fun acquire(owner: String) {
        owners.add(owner)
        if (modeJob == null) {
            modeJob = scope.launch {
                displayState.map { it.snapshot?.activeMode }.distinctUntilChanged().collect {
                    // Mode changes may change HDR support, but never launch a shell command.
                    readPublicDetails()
                }
            }
        }
        if (!observing) {
            try {
                resolver.registerContentObserver(Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS_MODE), false, observer)
                observing = true
            } catch (error: Exception) { log.event("DISPLAY_DETAILS_OBSERVER_FAILED", error = error) }
        }
    }

    fun release(owner: String) {
        owners.remove(owner)
        if (owners.isEmpty()) {
            resolutionJob?.cancel()
            modeJob?.cancel()
            modeJob = null
            if (observing) resolver.unregisterContentObserver(observer)
            observing = false
        }
    }

    // Called on activity resume and Shizuku access changes, not on refresh-rate transitions.
    fun refresh() {
        if (owners.isEmpty()) return
        readPublicDetails()
        resolutionJob?.cancel()
        mutable.update { it.copy(resolution = null) }
        resolutionJob = scope.launch {
            // Coalesce resume and permission/binder callbacks from the same transition.
            delay(100)
            try {
                val resolution = DisplaySizeParser.parse(readDisplaySize())
                mutable.update { it.copy(resolution = resolution) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                log.event("DISPLAY_SIZE_READ_FAILED", error = error)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun readPublicDetails() {
        val formats = try {
            val display = manager.getDisplay(Display.DEFAULT_DISPLAY)?.takeIf { it.isValid }
            val types = if (Build.VERSION.SDK_INT >= 34) display?.mode?.supportedHdrTypes
                else display?.hdrCapabilities?.supportedHdrTypes
            types?.map { type ->
                when (type) {
                    Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> "Dolby Vision"
                    Display.HdrCapabilities.HDR_TYPE_HDR10 -> "HDR10"
                    Display.HdrCapabilities.HDR_TYPE_HLG -> "HLG"
                    Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS -> "HDR10+"
                    else -> "OTHER"
                }
            }?.distinct()
        } catch (error: Exception) {
            log.event("HDR_CAPABILITIES_READ_FAILED", error = error)
            null
        }
        val brightness = try {
            when (Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, -1)) {
                Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC -> BrightnessMode.AUTOMATIC
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL -> BrightnessMode.MANUAL
                else -> BrightnessMode.UNKNOWN
            }
        } catch (_: SecurityException) { BrightnessMode.UNKNOWN }
        val metrics = appContext.resources.displayMetrics
        val densityDpi = metrics.densityDpi.takeIf { it > 0 }
        val smallestWidthDp = appContext.resources.configuration.smallestScreenWidthDp.takeIf { it > 0 }
        mutable.update {
            it.copy(hdrFormats = formats, densityDpi = densityDpi,
                smallestWidthDp = smallestWidthDp, brightness = brightness)
        }
    }
}
