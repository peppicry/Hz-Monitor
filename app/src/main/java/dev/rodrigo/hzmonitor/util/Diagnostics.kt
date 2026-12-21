package dev.rodrigo.hzmonitor.util

import android.Manifest
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import dev.rodrigo.hzmonitor.model.DiagnosticState
import dev.rodrigo.hzmonitor.notification.MonitorNotification
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class Diagnostics(private val context: Context, private val log: DiagnosticLog) {
    private val mutable = MutableStateFlow(DiagnosticState())
    val state = mutable.asStateFlow()
    fun refresh(reason: String): DiagnosticState = read(reason, includeBattery = true)

    // Used before a Hz publication; full diagnostics still run on lifecycle/system events.
    fun refreshNotifications(reason: String): DiagnosticState = read(reason, includeBattery = false)

    // notify() may return before NotificationManager exposes the publication.
    // One bounded confirmation only; this never posts or restarts a service.
    suspend fun refreshAfterPublication(reason: String): DiagnosticState {
        val immediate = refreshNotifications(reason)
        if (immediate.notificationPresent || !immediate.canShowNotification) return immediate
        delay(100L)
        return refreshNotifications("$reason:confirmation")
    }

    private fun read(reason: String, includeBattery: Boolean): DiagnosticState {
        val old = mutable.value
        val readBattery = includeBattery || old.checkedAtMillis == null || old.error != null
        val value = try {
            val n = context.getSystemService(NotificationManager::class.java)
            val power = if (readBattery) context.getSystemService(PowerManager::class.java) else null
            val activity = if (readBattery) context.getSystemService(ActivityManager::class.java) else null
            DiagnosticState(
                checkedAtMillis = System.currentTimeMillis(),
                notificationPermission = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context,
                    Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
                notificationsEnabled = n.areNotificationsEnabled(),
                channelImportance = n.getNotificationChannel(MonitorNotification.CHANNEL)?.importance,
                notificationPresent = n.activeNotifications.any { it.id == MonitorNotification.ID },
                ignoringBatteryOptimizations = power?.isIgnoringBatteryOptimizations(context.packageName)
                    ?: old.ignoringBatteryOptimizations,
                backgroundRestricted = if (readBattery) Build.VERSION.SDK_INT >= 28 &&
                    checkNotNull(activity).isBackgroundRestricted else old.backgroundRestricted,
                powerSaveMode = power?.isPowerSaveMode ?: old.powerSaveMode,
            )
        } catch (error: Exception) {
            log.event("DIAGNOSTICS_FAILED", reason, error)
            DiagnosticState(checkedAtMillis = System.currentTimeMillis(), error = error.toString())
        }
        // Consumers only need a first result or a changed status. A newer timestamp alone
        // must not invalidate the UI; callers still receive this invocation's fresh reading.
        if (old.checkedAtMillis == null || old.copy(checkedAtMillis = value.checkedAtMillis) != value) {
            mutable.value = value
            log.event("DIAGNOSTICS_CHANGED", "source=$reason $value; statusBarVisibility=UNKNOWN")
        }
        return value
    }
}
