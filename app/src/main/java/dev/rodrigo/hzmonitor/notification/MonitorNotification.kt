package dev.rodrigo.hzmonitor.notification

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.Display
import androidx.core.app.NotificationCompat
import dev.rodrigo.hzmonitor.MainActivity
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.model.DisplaySnapshot
import dev.rodrigo.hzmonitor.settings.AppLanguage
import dev.rodrigo.hzmonitor.settings.AppSettings
import dev.rodrigo.hzmonitor.util.DiagnosticLog
import dev.rodrigo.hzmonitor.util.RateFormat

class MonitorNotification(private val context: Context, private val log: DiagnosticLog) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    fun createChannel() {
        val textContext = AppLanguage.contextFor(context)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, textContext.getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_LOW).apply {
            description = textContext.getString(R.string.channel_description)
            setSound(null, null); enableVibration(false); setShowBadge(false)
        })
        log.event("NOTIFICATION_CHANNEL_READY", "id=$CHANNEL importance=${manager.getNotificationChannel(CHANNEL)?.importance}")
    }
    fun build(snapshot: DisplaySnapshot?, settings: AppSettings): Notification {
        fun text(@androidx.annotation.StringRes id: Int) = AppLanguage.contextFor(context).getString(id)
        val rate = snapshot?.logicalRefreshRate
        val screenOn = snapshot?.powerState == Display.STATE_ON
        val content = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(StatusBarIcons.resourceFor(if (settings.iconHz && screenOn) rate else null, settings.statusBarFont))
            .setContentTitle(when {
                snapshot == null -> text(R.string.rate_unknown)
                snapshot.powerState == Display.STATE_OFF -> text(R.string.screen_off)
                !screenOn -> text(R.string.screen_idle)
                rate == null -> text(R.string.rate_unknown)
                else -> RateFormat.hz(rate)
            })
            .setContentIntent(content).setDeleteIntent(action(NotificationActionReceiver.DISMISSED, 2))
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW).setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        if (Build.VERSION.SDK_INT >= 31) builder.setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        val notification = builder.build()
        val runtimeIcon = if (settings.iconHz && screenOn)
            StatusBarIcons.runtimeFallback(context, rate, settings.statusBarFont) else null
        return if (runtimeIcon == null) notification
        else Notification.Builder.recoverBuilder(context, notification)
            .setSmallIcon(runtimeIcon)
            .build()
    }
    // Permission/channel are checked by the service immediately before publishing.
    @SuppressLint("MissingPermission")
    fun update(snapshot: DisplaySnapshot?, settings: AppSettings) {
        manager.notify(ID, build(snapshot, settings))
        val iconRate = if (settings.iconHz && snapshot?.powerState == Display.STATE_ON)
            RateFormat.number(snapshot.logicalRefreshRate).takeIf {
                it.toIntOrNull()?.let { hz -> hz in 1..999 } == true
            } else null
        log.event("NOTIFICATION_UPDATE", "id=$ID logical=${snapshot?.logicalRefreshRate} mode=${snapshot?.activeMode?.id} " +
            "displayed=${RateFormat.number(snapshot?.logicalRefreshRate)} iconHz=${iconRate ?: "generic"}")
    }
    fun cancel() = manager.cancel(ID)
    private fun action(action: String, request: Int) = PendingIntent.getBroadcast(context, request,
        Intent(context, NotificationActionReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    companion object { const val CHANNEL = "refresh_rate_monitor_v1"; const val ID = 1201 }
}
