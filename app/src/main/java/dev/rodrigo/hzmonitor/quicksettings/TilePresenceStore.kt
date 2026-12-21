package dev.rodrigo.hzmonitor.quicksettings

import android.content.Context
import dev.rodrigo.hzmonitor.util.DiagnosticLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Presence in the panel, independent of whether the monitor is running. */
class TilePresenceStore(context: Context, private val log: DiagnosticLog) {
    private val prefs = context.getSharedPreferences("tile_presence", Context.MODE_PRIVATE)
    // An upgrade may already have a tile. Do not infer absence before Android confirms it.
    private val mutable = MutableStateFlow<Boolean?>(
        if (prefs.contains("added")) prefs.getBoolean("added", false) else null)
    val state = mutable.asStateFlow()
    var revision: Long = 0
        private set

    /** Called on the main thread by TileService or the system's add-tile result. */
    fun record(added: Boolean, source: String) {
        revision++
        if (mutable.value == added) return
        prefs.edit().putBoolean("added", added).apply()
        mutable.value = added
        log.event("TILE_PRESENCE", "added=$added source=$source")
    }

    fun recordRequestResult(added: Boolean, requestRevision: Long) {
        // A newer remove/add callback is more recent evidence than this pending dialog.
        if (revision == requestRevision) record(added, "add_request")
    }
}
