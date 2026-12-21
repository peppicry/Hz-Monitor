package dev.rodrigo.hzmonitor.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.rodrigo.hzmonitor.appGraph
import dev.rodrigo.hzmonitor.model.ServicePhase
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            STOP -> context.appGraph.controller.stop("notification_stop")
            DISMISSED -> {
                val graph = context.appGraph
                graph.log.event("NOTIFICATION_DISMISSED", "requested=${graph.settings.state.value.monitorRequested} phase=${graph.runtime.state.value.phase}")
                // A dismissal never starts/restarts a service. Restore once for this event only
                // while the existing foreground service is running and notifications are allowed.
                if (!graph.settings.state.value.monitorRequested || graph.runtime.state.value.phase != ServicePhase.RUNNING) {
                    graph.log.event("NOTIFICATION_RESTORE_SKIPPED", "monitor is stopped or stopping")
                    return
                }
                try {
                    if (!graph.diagnostics.refresh("notification_dismissed").canShowNotification) {
                        graph.log.event("NOTIFICATION_RESTORE_SKIPPED", "notification permission or channel blocked")
                        return
                    }
                    graph.notification.update(graph.display.state.value.snapshot, graph.settings.state.value)
                    graph.log.event("NOTIFICATION_RESTORE_POSTED", "same notification ID; existing foreground service")
                    graph.scope.launch {
                        graph.diagnostics.refreshAfterPublication("notification_restored")
                    }
                } catch (error: Exception) {
                    graph.log.event("NOTIFICATION_RESTORE_FAILED", error = error)
                }
            }
        }
    }
    companion object {
        const val STOP = "dev.rodrigo.hzmonitor.STOP"
        const val DISMISSED = "dev.rodrigo.hzmonitor.NOTIFICATION_DISMISSED"
    }
}
