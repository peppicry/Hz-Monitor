package dev.rodrigo.hzmonitor.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.appGraph
import dev.rodrigo.hzmonitor.update.*
import kotlinx.coroutines.launch

@Composable
internal fun UpdatePanel() {
    val context = LocalContext.current
    val updates = context.appGraph.updates
    val state by updates.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var alerts by remember { mutableStateOf(updates.alertsEnabled()) }
    var canInstall by remember { mutableStateOf(false) }
    var openError by remember { mutableStateOf<Int?>(null) }
    fun open(intent: Intent, error: Int = R.string.open_settings_failed) {
        try {
            context.startActivity(intent)
            openError = null
        } catch (_: Exception) {
            openError = error
        }
    }
    fun refreshAccess() {
        alerts = updates.alertsEnabled()
        canInstall = runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refreshAccess() }
    val requestAlerts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refreshAccess() }
    val color = MaterialTheme.colorScheme
    val release = state.release
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ToggleRow(stringResource(R.string.update_auto), stringResource(R.string.update_auto_hint),
            state.automatic, updates::automatic)
        if (!alerts && state.automatic) {
            TextButton(onClick = {
                val permission = updates.alertPermissionToRequest()
                if (permission != null) requestAlerts.launch(permission)
                else open(updates.notificationSettings().putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }) { Text(stringResource(R.string.update_notify)) }
        }
        if (state.scheduleFailed) Text(stringResource(R.string.update_schedule_failed),
            style = MaterialTheme.typography.bodyMedium, color = color.error)
        TextButton(onClick = { openError = null; updates.manualCheck() }, enabled = !state.busy,
            modifier = Modifier.testTag("check_updates")) {
            HzIcon(R.drawable.sym_refresh, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (state.stage == Stage.CHECKING) R.string.update_checking else R.string.update_check))
        }
        if (state.stage == Stage.CURRENT && state.error == null) {
            Text(stringResource(R.string.update_current), style = MaterialTheme.typography.bodyMedium,
                color = color.onSurfaceVariant)
        }
        if (release != null) {
            Text(stringResource(R.string.update_available, release.version), style = MaterialTheme.typography.titleMedium)
            when (state.stage) {
                Stage.DOWNLOADING, Stage.VERIFYING -> {
                    Text(if (state.stage == Stage.VERIFYING) stringResource(R.string.update_verify)
                        else stringResource(R.string.update_download_progress, state.percent))
                    LinearProgressIndicator(progress = { state.percent / 100f }, modifier = Modifier.fillMaxWidth())
                }
                Stage.READY -> {
                    Text(stringResource(if (canInstall) R.string.update_ready else R.string.update_install_permission),
                        style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = {
                        if (!canInstall) {
                            open(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                ("package:" + context.packageName).toUri()))
                        } else scope.launch {
                            updates.prepareInstall()?.let { open(it, R.string.update_install_error) }
                        }
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(if (canInstall) R.string.update_install else R.string.update_allow))
                    }
                }
                else -> Button(onClick = { openError = null; updates.download() }, enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth().testTag("download_update")) {
                    Text(stringResource(R.string.update_download))
                }
            }
        }
        (openError ?: state.error)?.let {
            Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = color.error)
        }
        if (release != null || state.error != null) {
            TextButton(onClick = {
                open(Intent(Intent.ACTION_VIEW, (release?.page ?: "$REPOSITORY/releases/latest").toUri()))
            }) { Text(stringResource(R.string.update_github)) }
        }
    }
}
