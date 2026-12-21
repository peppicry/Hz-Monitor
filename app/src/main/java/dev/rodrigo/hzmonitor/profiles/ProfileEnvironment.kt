package dev.rodrigo.hzmonitor.profiles

import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.util.LruCache
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator
import kotlin.math.roundToInt

data class ProfileEnvironmentState(val usageGranted: Boolean = false, val screenReady: Boolean = false)

/** Event-driven permission/screen checks. Does not query usage events on its own. */
class ProfileEnvironment(context: Context, scope: CoroutineScope) {
    private val context = context.applicationContext
    private val ops = context.getSystemService(AppOpsManager::class.java)
    private val power = context.getSystemService(PowerManager::class.java)
    private val keyguard = context.getSystemService(KeyguardManager::class.java)
    private var screenWatchAvailable = true
    private val mutable = MutableStateFlow(ProfileEnvironmentState())
    val state = mutable.asStateFlow()
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { refresh() }
    }
    private val permissionListener = AppOpsManager.OnOpChangedListener { _, pkg ->
        if (pkg == null || pkg == this.context.packageName) scope.launch { refresh() }
    }

    init {
        refresh()
        runCatching {
            ContextCompat.registerReceiver(this.context, receiver, IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            }, ContextCompat.RECEIVER_NOT_EXPORTED)
        }.onFailure { screenWatchAvailable = false }
        runCatching {
            ops.startWatchingMode(AppOpsManager.OPSTR_GET_USAGE_STATS, this.context.packageName, permissionListener)
        }
        refresh()
    }

    @Suppress("DEPRECATION")
    fun refresh() {
        val allowed = runCatching {
            val mode = if (Build.VERSION.SDK_INT >= 29) {
                ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            } else ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            mode == AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
        mutable.value = ProfileEnvironmentState(allowed, screenWatchAvailable && power.isInteractive && !keyguard.isKeyguardLocked)
    }
}

class ForegroundAppReader(context: Context) {
    private val usage = context.getSystemService(UsageStatsManager::class.java)
    private val tracker = ForegroundTracker()
    private var queriedUntil = 0L

    // A short overlap accommodates events published near the previous query boundary.
    // The tracker deduplicates them; historical usage never leaves this process.
    suspend fun foregroundPackage(): String? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val earliest = maxOf(now - SystemClock.elapsedRealtime(), now - 24 * 60 * 60 * 1000L)
        if (queriedUntil == 0L || queriedUntil > now || queriedUntil < earliest) {
            tracker.clear()
            queriedUntil = earliest
        }
        val events = usage.queryEvents(maxOf(earliest, queriedUntil - 5_000L), now) ?: return@withContext null
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType in EVENT_TYPES) {
                tracker.accept(ForegroundEvent(event.timeStamp, event.eventType,
                    event.packageName.orEmpty(), event.className.orEmpty()))
            }
        }
        queriedUntil = now
        tracker.packageName()
    }

    fun reset() { queriedUntil = 0L; tracker.clear() }

    private companion object { val EVENT_TYPES = setOf(1, 2, 23) }
}

class InstalledAppCatalog(context: Context) {
    private val context = context.applicationContext
    private val manager = context.packageManager
    private val icons = object : LruCache<String, Bitmap>(2_048) {
        override fun sizeOf(key: String, value: Bitmap): Int = maxOf(1, value.byteCount / 1024)
    }

    @Suppress("DEPRECATION")
    suspend fun load(): List<ProfileApp> = withContext(Dispatchers.IO) {
        val collator = Collator.getInstance()
        manager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .asSequence()
            .filter { it.activityInfo.enabled && it.activityInfo.applicationInfo.enabled }
            // The control app itself always restores the general configuration before manual writes.
            .filter { it.activityInfo.packageName != context.packageName }
            .map { ProfileApp(it.activityInfo.packageName, it.loadLabel(manager).toString()) }
            .distinctBy { it.packageName }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
            .toList()
    }

    suspend fun icon(packageName: String): Bitmap? = withContext(Dispatchers.IO) {
        icons.get(packageName) ?: runCatching {
            val size = (48 * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(48)
            manager.getApplicationIcon(packageName).toBitmap(size, size).also { icons.put(packageName, it) }
        }.getOrNull()
    }
}
