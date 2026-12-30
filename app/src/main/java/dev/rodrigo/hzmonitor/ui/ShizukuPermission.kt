package dev.rodrigo.hzmonitor.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.advanced.RefreshRateControlState
import dev.rodrigo.hzmonitor.advanced.ShizukuAccess

@Composable
internal fun ColumnScope.ShizukuPermission(control: RefreshRateControlState,
                                         onAction: () -> Unit, onRefresh: () -> Unit) {
    val access = control.access
    val (label, status) = when (access) {
        ShizukuAccess.READY -> stringResource(R.string.connected) to AccessStatus.ALLOWED
        ShizukuAccess.NOT_INSTALLED -> stringResource(R.string.not_installed) to AccessStatus.UNAVAILABLE
        ShizukuAccess.NOT_RUNNING -> stringResource(R.string.disconnected) to AccessStatus.UNAVAILABLE
        ShizukuAccess.PERMISSION_REQUIRED -> stringResource(R.string.authorization_needed) to AccessStatus.PENDING
        ShizukuAccess.PERMISSION_DENIED -> stringResource(R.string.denied) to AccessStatus.BLOCKED
        ShizukuAccess.ERROR -> (control.result?.let { stringResource(it) } ?: stringResource(R.string.check_failed)) to AccessStatus.UNKNOWN
    }
    val action = when (access) {
        ShizukuAccess.READY -> null
        ShizukuAccess.PERMISSION_REQUIRED -> stringResource(R.string.authorize)
        ShizukuAccess.NOT_RUNNING, ShizukuAccess.PERMISSION_DENIED -> stringResource(R.string.open_shizuku)
        else -> stringResource(R.string.check_connection)
    }
    SettingsAction("Shizuku", label, onAction, status, enabled = !control.busy, action = action)
    if (control.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (access == ShizukuAccess.NOT_RUNNING || access == ShizukuAccess.PERMISSION_DENIED) {
        TextButton(onRefresh, enabled = !control.busy) { Text(stringResource(R.string.check_connection)) }
    }
}
