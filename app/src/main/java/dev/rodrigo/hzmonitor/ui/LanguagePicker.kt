package dev.rodrigo.hzmonitor.ui

import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.settings.AppLanguage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LanguagePicker() {
    val pulse = feedback()
    val activity = LocalActivity.current ?: return
    var open by remember { mutableStateOf(false) }
    val system = stringResource(R.string.follow_system)
    var selected by remember(activity, LocalConfiguration.current) { mutableStateOf(AppLanguage.selected(activity)) }
    val title = stringResource(R.string.language)
    Surface(onClick = { pulse(); open = true }, color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.testTag("app_language")) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(AppLanguage.names[selected] ?: system, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HzIcon(R.drawable.sym_keyboard_arrow_right, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (open) HzSheet(Facet.GENERAL, onDismissRequest = { open = false }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).selectableGroup()
            .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            FacetTitle(title, Facet.GENERAL, Facet.GENERAL.icon, Modifier.padding(bottom = 12.dp))
            (mapOf("" to system) + AppLanguage.names).forEach { (tag, name) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("language_" + tag.ifEmpty { "system" })
                    .selectable(selected == tag, role = Role.RadioButton) {
                        pulse()
                        open = false
                        try {
                            AppLanguage.select(activity, tag)
                            selected = tag
                        } catch (_: Exception) {
                            Toast.makeText(activity, R.string.locale_failed, Toast.LENGTH_SHORT).show()
                        }
                    }, verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    RadioButton(selected = selected == tag, onClick = null)
                }
            }
        }
    }
}
