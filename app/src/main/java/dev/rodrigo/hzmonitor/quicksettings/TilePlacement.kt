package dev.rodrigo.hzmonitor.quicksettings

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import androidx.core.content.ContextCompat
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.appGraph

object TilePlacement {
    fun request(context: Context, feedback: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < 33) {
            feedback(context.getString(R.string.tile_guide))
            return
        }
        val presence = context.appGraph.tilePresence
        val requestRevision = presence.revision
        try {
            context.getSystemService(StatusBarManager::class.java).requestAddTileService(
                ComponentName(context, MonitorTileService::class.java), context.getString(R.string.app_name),
                Icon.createWithResource(context, R.drawable.ic_hz_generic), ContextCompat.getMainExecutor(context)
            ) { result ->
                context.appGraph.log.event("TILE_ADD_RESULT", "result=$result")
                when (result) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED,
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                        presence.recordRequestResult(true, requestRevision)
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED ->
                        presence.recordRequestResult(false, requestRevision)
                    // Errors and unsupported requests do not prove presence or absence.
                }
                feedback(when (result) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> context.getString(R.string.tile_success)
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> context.getString(R.string.tile_already)
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> context.getString(R.string.tile_skipped)
                    else -> context.getString(R.string.tile_guide)
                })
            }
        } catch (error: Exception) {
            context.appGraph.log.event("TILE_ADD_FAILED", error = error)
            feedback(context.getString(R.string.tile_guide))
        }
    }
}
