package dev.rodrigo.hzmonitor.update

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import androidx.core.content.edit
import dev.rodrigo.hzmonitor.BuildConfig
import dev.rodrigo.hzmonitor.MainActivity
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.appGraph
import dev.rodrigo.hzmonitor.settings.AppLanguage
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal enum class Stage { IDLE, CHECKING, CURRENT, DOWNLOADING, VERIFYING, READY }

internal data class UpdateState(
    val automatic: Boolean,
    val release: Release? = null,
    val stage: Stage = Stage.IDLE,
    val percent: Int = 0,
    val error: Int? = null,
    val scheduleFailed: Boolean = false,
) {
    val busy get() = stage == Stage.CHECKING || stage == Stage.DOWNLOADING || stage == Stage.VERIFYING
}

internal class Updates(private val context: Context, private val scope: CoroutineScope) {
    private val prefs = context.getSharedPreferences("app_updates", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(UpdateState(prefs.getBoolean("automatic", true), cached()))
    val state = mutable.asStateFlow()
    private val lock = Mutex()
    private val notifications get() = context.getSystemService(NotificationManager::class.java)
    private val scheduler get() = context.getSystemService(JobScheduler::class.java)

    private fun cached() = runCatching {
        Release(prefs.getString("version", "").orEmpty(), prefs.getLong("size", 0),
            prefs.getString("sha", "").orEmpty()).validate(BuildConfig.VERSION_NAME)
    }.getOrNull()

    fun start() {
        scope.launch {
            if (state.value.automatic) {
                schedule()
                checkForUpdates(manual = false, onLaunch = true)
            }
        }
    }

    private fun schedule() {
        val scheduled = runCatching {
            scheduler.getPendingJob(JOB) != null ||
                scheduler.schedule(dailyJob(context)) == JobScheduler.RESULT_SUCCESS
        }.getOrDefault(false)
        mutable.update { it.copy(scheduleFailed = !scheduled) }
    }

    fun automatic(enabled: Boolean) {
        prefs.edit { putBoolean("automatic", enabled) }
        mutable.update { it.copy(automatic = enabled, scheduleFailed = false) }
        if (enabled) start() else {
            runCatching { scheduler.cancel(JOB) }
            notifications.cancel(ALERT)
        }
    }

    fun manualCheck() {
        if (!state.value.busy) scope.launch { checkForUpdates(manual = true) }
    }

    suspend fun checkForUpdates(manual: Boolean, onLaunch: Boolean = false) = lock.withLock {
        val now = System.currentTimeMillis()
        if (!manual && !state.value.automatic) return@withLock
        if (!manual && onLaunch && now - prefs.getLong("lastAttempt", 0) in 0 until DAY) {
            state.value.release?.let(::notifyOnce)
            return@withLock
        }
        if (!manual && now - prefs.getLong("lastAttempt", 0) in 0 until DAY / 2) return@withLock
        prefs.edit { putLong("lastAttempt", now) }
        val previous = state.value
        mutable.update { it.copy(stage = Stage.CHECKING, error = null) }
        try {
            val release = withContext(Dispatchers.IO) { GitHubUpdates.latest() }
            val ready = release != null && previous.release == release && previous.stage == Stage.READY
            prefs.edit {
                putString("version", release?.version)
                putString("sha", release?.sha)
                putLong("size", release?.size ?: 0)
            }
            mutable.update { it.copy(release = release, stage = when {
                ready -> Stage.READY
                release == null -> Stage.CURRENT
                else -> Stage.IDLE
            }) }
            if (release == null) notifications.cancel(ALERT)
            else if (!manual && state.value.automatic) notifyOnce(release)
            withContext(Dispatchers.IO) {
                val keep = release?.let { GitHubUpdates.file(context, it) }
                File(context.cacheDir, "updates").listFiles()?.filter { it != keep && it.extension == "apk" }
                    ?.forEach { it.delete() }
            }
        } catch (e: CancellationException) {
            mutable.update { if (it.stage == Stage.CHECKING) it.copy(stage = previous.stage) else it }
            throw e
        } catch (e: Exception) {
            mutable.update { it.copy(stage = previous.stage,
                error = if (e is InvalidRelease) R.string.update_invalid_release else R.string.update_check_error) }
        }
    }

    fun download() {
        val release = state.value.release ?: return
        if (state.value.busy) return
        scope.launch {
            lock.withLock {
                if (release != state.value.release) return@withLock
                mutable.update { it.copy(stage = Stage.DOWNLOADING, percent = 0, error = null) }
                try {
                    withContext(Dispatchers.IO) {
                        GitHubUpdates.download(context, release) { progress ->
                            mutable.update { it.copy(percent = progress,
                                stage = if (progress == 100) Stage.VERIFYING else Stage.DOWNLOADING) }
                        }
                    }
                    mutable.update { it.copy(stage = Stage.READY) }
                    notifications.cancel(ALERT)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed(e)
                }
            }
        }
    }

    suspend fun prepareInstall(): Intent? = lock.withLock {
        val release = state.value.release ?: return@withLock null
        if (state.value.stage != Stage.READY) return@withLock null
        mutable.update { it.copy(stage = Stage.VERIFYING, error = null) }
        try {
            val file = withContext(Dispatchers.IO) { GitHubUpdates.verifiedFile(context, release) }
            val uri = FileProvider.getUriForFile(context, context.packageName + ".updates", file)
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed(e)
            null
        } finally {
            mutable.update { if (it.stage == Stage.VERIFYING) it.copy(stage = Stage.READY) else it }
        }
    }

    private fun failed(e: Exception) {
        mutable.update { it.copy(stage = Stage.IDLE, error = when (e) {
            is IntegrityFailure -> R.string.update_corrupt
            is IncompatiblePackage -> R.string.update_wrong_package
            else -> R.string.update_download_error
        }) }
    }

    /** Check whether this system exposes a runtime notification permission before asking. */
    @SuppressLint("InlinedApi")
    fun alertPermissionToRequest(): String? {
        val permission = android.Manifest.permission.POST_NOTIFICATIONS
        if (prefs.getBoolean("asked", false) ||
            runCatching { context.packageManager.getPermissionInfo(permission, 0) }.isFailure ||
            context.checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED) return null
        prefs.edit { putBoolean("asked", true) }
        return permission
    }

    fun alertsEnabled() = notifications.areNotificationsEnabled() &&
        notifications.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    fun notificationSettings(): Intent =
        if (notifications.areNotificationsEnabled() && notifications.getNotificationChannel(CHANNEL) != null)
            Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, CHANNEL)
        else Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)

    @SuppressLint("MissingPermission")
    private fun notifyOnce(release: Release) {
        if (!state.value.automatic || prefs.getString("notified", null) == release.version) return
        runCatching {
            val localized = AppLanguage.contextFor(context)
            notifications.createNotificationChannel(NotificationChannel(CHANNEL,
                localized.getString(R.string.update_channel), NotificationManager.IMPORTANCE_DEFAULT))
            if (!alertsEnabled()) return
            val view = Intent(context, MainActivity::class.java).setAction(SHOW_UPDATES)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_hz_generic)
                .setContentTitle(localized.getString(R.string.update_available, release.version))
                .setContentText(localized.getString(R.string.update_notification))
                .setOnlyAlertOnce(true).setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(context, ALERT, view,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                .build()
            notifications.notify(ALERT, notification)
            prefs.edit { putString("notified", release.version) }
        }
    }

    companion object {
        const val SHOW_UPDATES = "dev.rodrigo.hzmonitor.SHOW_UPDATES"
        private const val CHANNEL = "app_updates"
        // The launch check already covers startup. A full-day flex window lets Android
        // start a second check while the first activity is still being drawn.
        internal fun dailyJob(context: Context): JobInfo =
            JobInfo.Builder(JOB, ComponentName(context, UpdateJob::class.java))
                .setPeriodic(DAY, 2 * 60 * 60 * 1000L)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .build()

        private const val JOB = 17025
        private const val ALERT = 17026
    }
}

class UpdateJob : JobService() {
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        running = appGraph.scope.launch(Dispatchers.Main) {
            try {
                appGraph.updates.checkForUpdates(manual = false)
            } finally {
                if (isActive) jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return false
    }
}

class UpdateFiles : FileProvider()
