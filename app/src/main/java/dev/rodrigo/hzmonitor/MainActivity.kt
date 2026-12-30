package dev.rodrigo.hzmonitor

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.rodrigo.hzmonitor.ui.HzMonitorApp
import java.util.UUID
import dev.rodrigo.hzmonitor.settings.AppLanguage

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.contextFor(newBase))
    }

    private val owner = "activity:${UUID.randomUUID()}"
    private var showUpdates by mutableStateOf(false)
    private var startFromTile by mutableStateOf(false)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeRequest(intent)
        appGraph.updates.start()
        setContent {
            HzMonitorApp(startRequested = startFromTile, onStartRequestHandled = { startFromTile = false },
                showUpdates = showUpdates, onUpdatesShown = { showUpdates = false })
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeRequest(intent)
    }
    private fun consumeRequest(intent: Intent?) {
        if (intent?.action == dev.rodrigo.hzmonitor.update.Updates.SHOW_UPDATES) {
            intent.action = null
            showUpdates = true
        }
        if (intent?.component == tileComponent(this) &&
            intent.getBooleanExtra(EXTRA_START_MONITOR, false)) {
            intent.removeExtra(EXTRA_START_MONITOR)
            startFromTile = true
        }
    }
    override fun onStart() {
        super.onStart()
        appGraph.display.acquire(owner)
        appGraph.refreshMode.acquire(owner)
        appGraph.displayDetails.acquire(owner)
    }
    override fun onResume() {
        super.onResume()
        appGraph.display.refresh("activity_resume")
        appGraph.diagnostics.refresh("activity_resume")
        appGraph.refreshControl.refresh()
        appGraph.refreshMode.refresh()
        appGraph.displayDetails.refresh()
        appGraph.controller.restoreIfEnabled("visible_activity_resume")
    }
    override fun onStop() {
        appGraph.displayDetails.release(owner)
        appGraph.refreshMode.release(owner)
        appGraph.display.release(owner)
        super.onStop()
    }
    companion object {
        private const val TILE_ALIAS = ".StartMonitorFromTile"
        private const val EXTRA_START_MONITOR = "dev.rodrigo.hzmonitor.START_FROM_TILE"

        private fun tileComponent(context: Context) = ComponentName(context, context.packageName + TILE_ALIAS)

        internal fun tileStartIntent(context: Context) = Intent()
            .setComponent(tileComponent(context))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_START_MONITOR, true)
    }
}
