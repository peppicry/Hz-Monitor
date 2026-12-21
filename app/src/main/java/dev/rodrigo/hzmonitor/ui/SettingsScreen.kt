package dev.rodrigo.hzmonitor.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import dev.rodrigo.hzmonitor.advanced.RefreshRateControlState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import dev.rodrigo.hzmonitor.BuildConfig
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.model.*
import dev.rodrigo.hzmonitor.settings.*

@Composable
fun SettingsScreen(settings: AppSettings, permissions: DiagnosticState,
                   update: ((AppSettings) -> AppSettings) -> Unit,
                   openNotifications: () -> Unit, openBattery: () -> Unit,
                   addTile: () -> Unit, modifier: Modifier = Modifier, tileAdded: Boolean? = null,
                   control: RefreshRateControlState = RefreshRateControlState(),
                   usageGranted: Boolean = false, openUsage: () -> Unit = {},
                   onShizuku: () -> Unit = {}, refreshShizuku: () -> Unit = {},
                   scrollToPermissions: Boolean = false, onPermissionsShown: () -> Unit = {}) {
    val permissionsKnown = permissions.checkedAtMillis != null && permissions.error == null
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToPermissions) {
        if (scrollToPermissions) {
            listState.scrollToItem(2) // Preferences, appearance, permissions.
            onPermissionsShown()
        }
    }
    val colors = MaterialTheme.colorScheme
    val notifications = when {
        !permissionsKnown -> AccessStatus.UNKNOWN
        permissions.canShowNotification -> AccessStatus.ALLOWED
        else -> AccessStatus.BLOCKED
    }
    val battery = when {
        !permissionsKnown -> AccessStatus.UNKNOWN
        permissions.backgroundRestricted -> AccessStatus.ATTENTION
        permissions.ignoringBatteryOptimizations -> AccessStatus.ALLOWED
        else -> AccessStatus.NORMAL
    }
    LazyColumn(modifier, state = listState,
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)) {
        item(key = "preferences") { SectionCard("Preferências") {
            ToggleRow("Retomar automaticamente", "Ao reiniciar o dispositivo ou reabrir o app", settings.autoStart,
                { value -> update { it.copy(autoStart = value) } })
            ToggleRow("Mostrar últimas mudanças", "", settings.showHistory,
                { value -> update { it.copy(showHistory = value) } })
            val (label, state) = when (tileAdded) {
                true -> "Adicionado" to AccessStatus.ALLOWED
                false -> "Adicionar botão" to AccessStatus.ADD
                null -> "Verificar ou adicionar" to AccessStatus.UNKNOWN
            }
            SettingsAction("Painel rápido", label, addTile, state)
        } }
        item(key = "appearance") {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Heading("Aparência", Modifier.padding(horizontal = 4.dp))
                ChoiceGrid(ThemeMode.entries.map { theme ->
                    Choice(theme.label, settings.theme == theme, tag = "theme_${theme.name}") {
                        update { it.copy(theme = theme) }
                    }
                }, segmented = true)
                Text("Fonte do app", Modifier.padding(start = 4.dp, top = 6.dp),
                    style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                ChoiceGrid(AppFont.entries.map { font ->
                    Choice(font.label, settings.appFont == font, tag = "font_${font.name}") {
                        update { it.copy(appFont = font) }
                    }
                }, segmented = true)
                Text("Cores e estilo", Modifier.padding(start = 4.dp, top = 6.dp),
                    style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                PalettePicker(settings.palette, settings.theme) { palette -> update { it.copy(palette = palette) } }
                StatusBarFontPicker(settings.statusBarFont) { font -> update { it.copy(statusBarFont = font) } }
            }
        }
        item(key = "permissions") { SectionCard("Permissões") {
            SettingsAction("Notificações", when {
                !permissionsKnown -> "Não foi possível verificar"
                permissions.canShowNotification -> "Permitidas"
                permissions.channelImportance == 0 -> "Canal bloqueado"
                else -> "Bloqueadas"
            }, openNotifications, notifications)
            SettingsAction("Bateria", when (battery) {
                AccessStatus.UNKNOWN -> "Não foi possível verificar"
                AccessStatus.ATTENTION -> "Segundo plano restrito"
                AccessStatus.ALLOWED -> "Sem otimização"
                else -> "Otimizada"
            }, openBattery, battery)
            SettingsAction("Acesso ao uso", if (usageGranted) "Permitido" else "Necessário para os perfis",
                openUsage, if (usageGranted) AccessStatus.ALLOWED else AccessStatus.PENDING)
            ShizukuPermission(control, onShizuku, refreshShizuku)
        } }
        item(key = "version") {
            Text("${stringResource(R.string.app_name)} · ${BuildConfig.VERSION_NAME}",
                Modifier.fillMaxWidth().padding(4.dp), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
    }
}
