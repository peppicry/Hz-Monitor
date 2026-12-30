package dev.rodrigo.hzmonitor.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.rodrigo.hzmonitor.BuildConfig
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.advanced.RefreshRateControlState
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
                   scrollToPermissions: Boolean = false, onPermissionsShown: () -> Unit = {},
                   scrollToUpdates: Boolean = false, onUpdatesShown: () -> Unit = {}) {
    val permissionsKnown = permissions.checkedAtMillis != null && permissions.error == null
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToUpdates) {
        if (scrollToUpdates) {
            listState.scrollToItem(3)
            onUpdatesShown()
        }
    }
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
        item(key = "preferences") { SectionCard(stringResource(R.string.preferences)) {
            ToggleRow(stringResource(R.string.resume_auto), stringResource(R.string.resume_hint), settings.autoStart,
                { value -> update { it.copy(autoStart = value) } })
            ToggleRow(stringResource(R.string.show_changes), "", settings.showHistory,
                { value -> update { it.copy(showHistory = value) } })
            val (label, state) = when (tileAdded) {
                true -> stringResource(R.string.tile_added) to AccessStatus.ALLOWED
                false -> stringResource(R.string.tile_add) to AccessStatus.ADD
                null -> stringResource(R.string.tile_check) to AccessStatus.UNKNOWN
            }
            LanguagePicker()
            SettingsAction(stringResource(R.string.quick_settings), label, addTile, state)
        } }
        item(key = "appearance") {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Heading(stringResource(R.string.appearance), Modifier.padding(horizontal = 4.dp))
                ChoiceGrid(ThemeMode.entries.map { theme ->
                    Choice(stringResource(theme.labelRes), settings.theme == theme, tag = "theme_${theme.name}") {
                        update { it.copy(theme = theme) }
                    }
                }, segmented = true)
                Text(stringResource(R.string.font_app), Modifier.padding(start = 4.dp, top = 6.dp),
                    style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                ChoiceGrid(AppFont.entries.map { font ->
                    Choice(stringResource(font.labelRes), settings.appFont == font, tag = "font_${font.name}") {
                        update { it.copy(appFont = font) }
                    }
                }, segmented = true)
                Text(stringResource(R.string.colors), Modifier.padding(start = 4.dp, top = 6.dp),
                    style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                PalettePicker(settings.palette, settings.theme) { palette -> update { it.copy(palette = palette) } }
                StatusBarFontPicker(settings.statusBarFont) { font -> update { it.copy(statusBarFont = font) } }
            }
        }
        item(key = "permissions") { SectionCard(stringResource(R.string.permissions)) {
            SettingsAction(stringResource(R.string.notifications), when {
                !permissionsKnown -> stringResource(R.string.check_failed)
                permissions.canShowNotification -> stringResource(R.string.notifications_allowed)
                permissions.channelImportance == 0 -> stringResource(R.string.channel_blocked)
                else -> stringResource(R.string.blocked)
            }, openNotifications, notifications)
            SettingsAction(stringResource(R.string.battery), when (battery) {
                AccessStatus.UNKNOWN -> stringResource(R.string.check_failed)
                AccessStatus.ATTENTION -> stringResource(R.string.background_restricted)
                AccessStatus.ALLOWED -> stringResource(R.string.unrestricted)
                else -> stringResource(R.string.optimized)
            }, openBattery, battery)
            SettingsAction(stringResource(R.string.usage_access), if (usageGranted) stringResource(R.string.allowed) else stringResource(R.string.profiles_required),
                openUsage, if (usageGranted) AccessStatus.ALLOWED else AccessStatus.PENDING)
            ShizukuPermission(control, onShizuku, refreshShizuku)
        } }
        item(key = "updates") { UpdatePanel() }
        item(key = "version") {
            Text("${stringResource(R.string.app_name)} · ${BuildConfig.VERSION_NAME}",
                Modifier.fillMaxWidth().padding(4.dp), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
    }
}
