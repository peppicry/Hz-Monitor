package dev.rodrigo.hzmonitor.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.rodrigo.hzmonitor.appGraph
import dev.rodrigo.hzmonitor.model.*
import dev.rodrigo.hzmonitor.notification.MonitorNotification
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class RefreshRateService : Service() {
    private val graph get() = appGraph
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitoring = false
    private var receiverRegistered = false
    private var foreground = false
    private var stopping = false
    private var failureDetail: String? = null
    private var startedAt: Long? = null
    private val systemEvents = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            graph.log.event("SYSTEM_EVENT", intent.action.orEmpty())
            graph.display.refresh("broadcast:${intent.action}")
            val health = graph.diagnostics.refresh("broadcast:${intent.action}")
            if (monitoring && !stopping && !health.canShowNotification)
                fail("notification_unavailable", IllegalStateException("Permissão ou canal indisponível"))
        }
    }
    override fun onCreate() {
        super.onCreate()
        graph.log.event("SERVICE_ON_CREATE")
        graph.checkpoint.edit().putString("last_service", "created:${System.currentTimeMillis()}").apply()
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        graph.log.event("SERVICE_ON_START_COMMAND", "id=$startId flags=$flags stickyRestore=${intent == null} source=${intent?.getStringExtra("source")}")
        if (intent == null) graph.log.event("RESTORE_ATTEMPT", "system START_STICKY restart")
        // Promote before display reads or asynchronous work; initially use generic Hz.
        try {
            graph.notification.createChannel()
            val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
            ServiceCompat.startForeground(this, MonitorNotification.ID,
                graph.notification.build(if (monitoring) graph.display.state.value.snapshot else null, graph.settings.state.value), type)
            foreground = true
            graph.log.event("START_FOREGROUND_OK", "id=${MonitorNotification.ID} type=$type")
        } catch (error: Exception) { fail("startForeground", error); return START_NOT_STICKY }
        if (!graph.settings.state.value.monitorRequested) { finish("disabled_before_start"); return START_NOT_STICKY }
        if (!graph.diagnostics.refresh("foreground_started").canShowNotification) {
            fail("notification_unavailable", IllegalStateException("Permissão ou canal indisponível"))
            return START_NOT_STICKY
        }
        if (!monitoring) {
            monitoring = true
            startedAt = System.currentTimeMillis()
            graph.display.acquire(OWNER)
            if (!graph.display.state.value.observing) {
                fail("display_listener", IllegalStateException(graph.display.state.value.error ?: "Listener indisponível"))
                return START_NOT_STICKY
            }
            try {
                ContextCompat.registerReceiver(this, systemEvents, IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_USER_PRESENT); addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                    addAction("android.app.action.NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED")
                }, ContextCompat.RECEIVER_NOT_EXPORTED)
                receiverRegistered = true
            } catch (error: Exception) { fail("receiver_registration", error); return START_NOT_STICKY }
            scope.launch {
                var lastPublication = 0L
                var lastMode: DisplayModeInfo? = null
                // Mode changes publish immediately. Logical-only bursts in one mode are
                // limited to 4/s, with a deadline based on the last publication. No polling.
                combine(
                    graph.display.state.map { it.snapshot }.distinctUntilChanged(),
                    graph.settings.state.distinctUntilChanged { old, new ->
                        old.monitorRequested == new.monitorRequested && old.statusBarFont == new.statusBarFont
                    }
                ) { snapshot, settings -> snapshot to settings }
                    .collectLatest { (snapshot, settings) ->
                        if (!settings.monitorRequested || stopping) return@collectLatest
                        if (snapshot?.activeMode == lastMode) {
                            val remaining = 250L - (SystemClock.elapsedRealtime() - lastPublication)
                            if (remaining > 0) delay(remaining)
                        }
                        try {
                            val before = graph.diagnostics.refreshNotifications("before_notification_update")
                            if (!before.canShowNotification) {
                                fail("notification_unavailable", IllegalStateException("Permissão ou canal indisponível"))
                                return@collectLatest
                            }
                            if (!before.notificationPresent) graph.log.event("NOTIFICATION_NOT_PRESENT",
                                "serviceAlive=true allowed=${before.canShowNotification}; cause=UNKNOWN")
                            graph.notification.update(snapshot, settings)
                            lastPublication = SystemClock.elapsedRealtime()
                            lastMode = snapshot?.activeMode
                            graph.diagnostics.refreshAfterPublication("notification_published")
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) { fail("notification_update", error) }
                    }
            }
        }
        if (stopping) return START_NOT_STICKY
        graph.runtime.set(ServiceState(ServicePhase.RUNNING, "Listener de display registrado", startedAt))
        graph.checkpoint.edit().putString("last_service", "foreground:$startedAt").apply()
        return START_STICKY
    }
    private fun fail(operation: String, error: Exception) {
        failureDetail = "$operation: ${error.javaClass.simpleName}"
        graph.log.event("SERVICE_EXCEPTION", "operation=$operation", error)
        graph.runtime.set(ServiceState(ServicePhase.STOPPING, failureDetail.orEmpty()))
        graph.checkpoint.edit().putString("last_service", "failed:$operation:${System.currentTimeMillis()}").apply()
        finish("failure:$operation")
    }
    private fun finish(reason: String) {
        stopping = true
        graph.log.event("SERVICE_STOP_SELF", reason)
        if (foreground) { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); foreground = false }
        stopSelf()
    }
    override fun onTaskRemoved(rootIntent: Intent?) {
        graph.log.event("SERVICE_ON_TASK_REMOVED", "requested=${graph.settings.state.value.monitorRequested}; service continues")
        graph.diagnostics.refresh("task_removed")
        super.onTaskRemoved(rootIntent)
    }
    override fun onDestroy() {
        graph.log.event("SERVICE_ON_DESTROY", "requested=${graph.settings.state.value.monitorRequested} failure=$failureDetail")
        stopping = true
        scope.cancel()
        if (receiverRegistered) unregisterReceiver(systemEvents)
        graph.display.release(OWNER)
        if (foreground) ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (failureDetail == null || !graph.settings.state.value.monitorRequested) {
            graph.runtime.set(ServiceState(ServicePhase.STOPPED, "Service.onDestroy recebido"))
            graph.checkpoint.edit().putString("last_service", "destroyed:${System.currentTimeMillis()}").apply()
        }
        else graph.runtime.set(ServiceState(ServicePhase.ERROR, failureDetail.orEmpty()))
        graph.diagnostics.refresh("service_destroyed")
        // Do not start a resurrection loop. onDestroy is not guaranteed on process death.
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
    companion object { private const val OWNER = "foreground_service" }
}
