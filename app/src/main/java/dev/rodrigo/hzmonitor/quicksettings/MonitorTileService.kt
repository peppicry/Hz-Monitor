package dev.rodrigo.hzmonitor.quicksettings

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.rodrigo.hzmonitor.MainActivity
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.appGraph
import dev.rodrigo.hzmonitor.model.ServicePhase
import dev.rodrigo.hzmonitor.model.ServiceState
import dev.rodrigo.hzmonitor.settings.AppLanguage
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/** Non-active tile: observe only while the panel is listening. No display polling. */
class MonitorTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observation: Job? = null
    private var startAttempt: Job? = null

    override fun onTileAdded() {
        super.onTileAdded()
        appGraph.tilePresence.record(true, "tile_added")
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        appGraph.tilePresence.record(false, "tile_removed")
    }

    override fun onStartListening() {
        super.onStartListening()
        appGraph.tilePresence.record(true, "tile_listening")
        appGraph.diagnostics.refresh("tile_listening")
        observation?.cancel()
        observation = scope.launch {
            combine(appGraph.runtime.state, appGraph.diagnostics.state) { runtime, permissions ->
                runtime.phase to permissions.canShowNotification
            }.distinctUntilChanged().collect { (phase, allowed) -> render(phase, allowed) }
        }
    }

    override fun onStopListening() {
        observation?.cancel()
        observation = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { toggle() } else toggle()
    }

    private fun toggle() {
        val graph = appGraph
        if (startAttempt?.isActive == true) return
        when (graph.runtime.state.value.phase) {
            ServicePhase.STARTING, ServicePhase.STOPPING -> return
            ServicePhase.RUNNING -> graph.controller.stop("quick_settings_user")
            else -> {
                if (!graph.diagnostics.refresh("tile_click").canShowNotification) {
                    openAppForStart()
                    return
                }
                // This call occurs directly in the user's tile action. If the platform
                // rejects the background start, continue from the visible Activity.
                graph.controller.start("quick_settings_user")
                startAttempt = scope.launch {
                    // Observe the service result too: startForegroundService returns
                    // before onStartCommand can report an asynchronous failure.
                    val result = awaitMonitorStartResult(graph.runtime.state)
                    when (result?.phase) {
                        ServicePhase.ERROR -> openAppForStart()
                        null -> graph.log.event("TILE_START_RESULT_TIMEOUT", "No confirmed service result")
                        else -> Unit // A manual stop must never trigger another start.
                    }
                }
            }
        }
        render(graph.runtime.state.value.phase, graph.diagnostics.state.value.canShowNotification)
    }

    private fun openAppForStart() {
        val intent = MainActivity.tileStartIntent(this)
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 40, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            } else {
                startLegacyActivityAndCollapse(intent)
            }
        } catch (error: Exception) {
            appGraph.log.event("TILE_OPEN_APP_FAILED", error = error)
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun startLegacyActivityAndCollapse(intent: Intent) {
        startActivityAndCollapse(intent)
    }

    private fun render(phase: ServicePhase, notificationsAllowed: Boolean) {
        try {
            qsTile?.apply {
                state = when (phase) {
                    ServicePhase.RUNNING -> Tile.STATE_ACTIVE
                    ServicePhase.STARTING, ServicePhase.STOPPING -> Tile.STATE_UNAVAILABLE
                    else -> Tile.STATE_INACTIVE
                }
                val textContext = AppLanguage.contextFor(this@MonitorTileService)
                label = textContext.getString(R.string.app_name)
                val description = when {
                    phase == ServicePhase.RUNNING -> textContext.getString(R.string.active)
                    phase == ServicePhase.STARTING -> textContext.getString(R.string.tile_starting)
                    phase == ServicePhase.STOPPING -> textContext.getString(R.string.tile_stopping)
                    !notificationsAllowed -> textContext.getString(R.string.allow_notifications)
                    else -> textContext.getString(R.string.off)
                }
                if (Build.VERSION.SDK_INT >= 29) subtitle = description
                if (Build.VERSION.SDK_INT >= 30) stateDescription = description
                updateTile()
            }
        } catch (error: Exception) { appGraph.log.event("TILE_UPDATE_FAILED", error = error) }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

internal suspend fun awaitMonitorStartResult(
    state: StateFlow<ServiceState>, timeoutMillis: Long = 10_000L,
): ServiceState? = withTimeoutOrNull(timeoutMillis) {
    state.first {
        it.phase == ServicePhase.RUNNING || it.phase == ServicePhase.ERROR ||
            it.phase == ServicePhase.STOPPED
    }
}
