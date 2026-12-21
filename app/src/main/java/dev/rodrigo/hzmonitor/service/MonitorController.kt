package dev.rodrigo.hzmonitor.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import dev.rodrigo.hzmonitor.AppGraph
import dev.rodrigo.hzmonitor.model.*

class MonitorController(private val context: Context, private val graph: AppGraph) {
    fun start(reason: String) {
        if (graph.runtime.state.value.phase in listOf(ServicePhase.STARTING, ServicePhase.RUNNING, ServicePhase.STOPPING)) return
        try { graph.notification.createChannel() }
        catch (error: Exception) {
            graph.log.event("FGS_CHANNEL_FAILED", reason, error)
            graph.runtime.set(ServiceState(ServicePhase.ERROR, "Falha ao criar canal. Consulte os logs."))
            return
        }
        val health = graph.diagnostics.refresh("before_start:$reason")
        if (!health.canShowNotification) {
            graph.log.event("FGS_START_BLOCKED_NOTIFICATION", "source=$reason $health")
            graph.runtime.set(ServiceState(ServicePhase.ERROR, "Ative a permissão e o canal de notificações para iniciar."))
            return
        }
        graph.settings.update { it.copy(monitorRequested = true) }
        graph.runtime.set(ServiceState(ServicePhase.STARTING, "Solicitando Foreground Service"))
        try {
            graph.log.event("START_FOREGROUND_SERVICE_REQUEST", reason)
            ContextCompat.startForegroundService(context, Intent(context, RefreshRateService::class.java).putExtra("source", reason))
        } catch (error: Exception) {
            graph.log.event("FGS_START_FAILED", reason, error)
            graph.runtime.set(ServiceState(ServicePhase.ERROR, "Falha ao iniciar: ${error.javaClass.simpleName}. Consulte os logs."))
        }
    }
    fun stop(reason: String) {
        graph.log.event("MONITOR_STOP_REQUEST", reason)
        graph.settings.update { it.copy(monitorRequested = false) }
        graph.runtime.set(ServiceState(ServicePhase.STOPPING, "Parando: $reason"))
        val stopping = context.stopService(Intent(context, RefreshRateService::class.java))
        graph.notification.cancel()
        if (!stopping) graph.runtime.set(ServiceState(ServicePhase.STOPPED, "Parado: $reason"))
        graph.checkpoint.edit().putString("last_service", "stop_requested:$reason").apply()
        graph.diagnostics.refresh("stop:$reason")
    }
    fun restoreIfEnabled(reason: String) {
        val s = graph.settings.state.value
        graph.log.event("RESTORE_EVALUATED", "source=$reason auto=${s.autoStart} requested=${s.monitorRequested}")
        if (s.autoStart && s.monitorRequested) start("restore:$reason")
    }
}

