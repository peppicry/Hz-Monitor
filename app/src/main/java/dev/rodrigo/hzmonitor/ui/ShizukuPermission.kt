package dev.rodrigo.hzmonitor.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.rodrigo.hzmonitor.advanced.RefreshRateControlState
import dev.rodrigo.hzmonitor.advanced.ShizukuAccess

@Composable
internal fun ColumnScope.ShizukuPermission(control: RefreshRateControlState,
                                         onAction: () -> Unit, onRefresh: () -> Unit) {
    val access = control.access
    val (label, status) = when (access) {
        ShizukuAccess.READY -> "Conectado e autorizado" to AccessStatus.ALLOWED
        ShizukuAccess.NOT_INSTALLED -> "Não instalado" to AccessStatus.UNAVAILABLE
        ShizukuAccess.NOT_RUNNING -> "Desconectado" to AccessStatus.UNAVAILABLE
        ShizukuAccess.PERMISSION_REQUIRED -> "Autorização necessária" to AccessStatus.PENDING
        ShizukuAccess.PERMISSION_DENIED -> "Permissão negada" to AccessStatus.BLOCKED
        ShizukuAccess.ERROR -> (control.result ?: "Não foi possível verificar") to AccessStatus.UNKNOWN
    }
    val action = when (access) {
        ShizukuAccess.READY -> null
        ShizukuAccess.PERMISSION_REQUIRED -> "Autorizar Hz Monitor"
        ShizukuAccess.NOT_RUNNING, ShizukuAccess.PERMISSION_DENIED -> "Abrir Shizuku"
        else -> "Verificar conexão"
    }
    SettingsAction("Shizuku", label, onAction, status, enabled = !control.busy, action = action)
    if (control.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (access == ShizukuAccess.NOT_RUNNING || access == ShizukuAccess.PERMISSION_DENIED) {
        TextButton(onRefresh, enabled = !control.busy) { Text("Verificar conexão") }
    }
}
