package dev.rodrigo.hzmonitor

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import dev.rodrigo.hzmonitor.advanced.RefreshRateController
import dev.rodrigo.hzmonitor.profiles.*
import dev.rodrigo.hzmonitor.display.DisplayRepository
import dev.rodrigo.hzmonitor.display.DisplayDetailsRepository
import dev.rodrigo.hzmonitor.display.RefreshModeRepository
import dev.rodrigo.hzmonitor.model.ServiceState
import dev.rodrigo.hzmonitor.notification.MonitorNotification
import dev.rodrigo.hzmonitor.quicksettings.TilePresenceStore
import dev.rodrigo.hzmonitor.service.MonitorController
import dev.rodrigo.hzmonitor.settings.SettingsStore
import dev.rodrigo.hzmonitor.util.DiagnosticLog
import dev.rodrigo.hzmonitor.util.Diagnostics
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged

class HzApplication : Application() {
    lateinit var graph: AppGraph
        private set
    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        graph.log.installCrashHandler()
        graph.log.event("APPLICATION_ON_CREATE", "version=${BuildConfig.VERSION_NAME} sdk=${Build.VERSION.SDK_INT} " +
            "manufacturer=${Build.MANUFACTURER} model=${Build.MODEL} requested=${graph.settings.state.value.monitorRequested} " +
            "lastServiceCheckpoint=${graph.checkpoint.getString("last_service", "none")}")
        graph.scope.launch(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= 30) {
                try {
                    getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(packageName, 0, 5).forEach {
                        val reason = when (it.reason) {
                            ApplicationExitInfo.REASON_ANR -> "ANR"
                            ApplicationExitInfo.REASON_CRASH -> "CRASH"
                            ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
                            ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
                            ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
                            ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
                            ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
                            ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
                            ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
                            else -> "OTHER_OR_UNKNOWN"
                        }
                        graph.log.event("PROCESS_EXIT_HISTORY", "timestamp=${it.timestamp} pid=${it.pid} reason=${it.reason}($reason) " +
                            "status=${it.status} importance=${it.importance} description=${it.description}")
                    }
                } catch (error: Exception) { graph.log.event("PROCESS_EXIT_HISTORY_FAILED", error = error) }
            } else graph.log.event("PROCESS_EXIT_HISTORY_UNAVAILABLE", "requires API 30")
        }
    }
}
class ServiceRuntime {
    private val mutable = MutableStateFlow(ServiceState())
    val state = mutable.asStateFlow()
    fun set(value: ServiceState) { mutable.value = value }
}
class AppGraph(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    internal val updates by lazy { dev.rodrigo.hzmonitor.update.Updates(context, scope) }
    val log = DiagnosticLog(context)
    val settings = SettingsStore(context)
    val tilePresence = TilePresenceStore(context, log)
    val runtime = ServiceRuntime()
    val display = DisplayRepository(context, log)
    val profileStore = AppProfileStore(context)
    val profileJournal = ProfileJournal(context)
    val profileEnvironment = ProfileEnvironment(context, scope)
    val profileCatalog = InstalledAppCatalog(context)
    val refreshControl = RefreshRateController(context, scope, display, log, ProfileSession(profileJournal))
    val profiles = ProfileCoordinator(context, scope, profileStore, profileJournal,
        profileEnvironment, display, runtime, settings, refreshControl, log)
    val refreshMode = RefreshModeRepository(context, scope, log, refreshControl::readSamsungRefreshMode)
    val displayDetails = DisplayDetailsRepository(context, scope, display.state, log, refreshControl::readDisplaySize)
    val screenControl by lazy { dev.rodrigo.hzmonitor.screen.ScreenController(context, scope, log) }
    val notification = MonitorNotification(context, log)
    val diagnostics = Diagnostics(context, log)
    val checkpoint = context.getSharedPreferences("service_checkpoint", Context.MODE_PRIVATE)
    val controller = MonitorController(context, this)
    init {
        scope.launch {
            refreshControl.state.map { it.access }.distinctUntilChanged().collect {
                refreshMode.refresh()
                displayDetails.refresh()
            }
        }
    }
}
val Context.appGraph: AppGraph get() = (applicationContext as HzApplication).graph
