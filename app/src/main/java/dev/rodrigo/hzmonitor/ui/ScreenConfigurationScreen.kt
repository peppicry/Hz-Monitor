package dev.rodrigo.hzmonitor.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.appGraph
import dev.rodrigo.hzmonitor.screen.*
import dev.rodrigo.hzmonitor.screen.ScreenNotice
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun ScreenConfigurationRoute(onOpenPermissions: () -> Unit, modifier: Modifier = Modifier) {
    val controller = LocalContext.current.appGraph.screenControl
    val state by controller.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(controller, lifecycle, state.testing) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            controller.refresh()
            now = SystemClock.elapsedRealtime()
            while (isActive && state.testing && controller.state.value.testing) {
                now = SystemClock.elapsedRealtime()
                controller.poll()
                delay(1_000L)
            }
        }
    }
    ScreenConfigurationScreen(state, now, controller::apply, controller::save, controller::remove,
        controller::refresh, controller::restorePrevious, controller::restoreDefault,
        controller::confirm, controller::cancel, onOpenPermissions, modifier)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScreenConfigurationScreen(
    state: ScreenControlState,
    nowMillis: Long,
    onApply: (ScreenRequest) -> Unit,
    onSave: (String?, String, String, ScreenRequest) -> Unit,
    onDelete: (String) -> Unit,
    onRefresh: () -> Unit,
    onPrevious: () -> Unit,
    onDefault: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot = state.session.snapshot
    var changeSize by rememberSaveable { mutableStateOf(true) }
    var changeDensity by rememberSaveable { mutableStateOf(true) }
    var width by rememberSaveable { mutableStateOf("") }
    var height by rememberSaveable { mutableStateOf("") }
    var density by rememberSaveable { mutableStateOf("") }
    var edited by rememberSaveable { mutableStateOf(false) }
    var editId by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var legend by rememberSaveable { mutableStateOf("") }
    var saveOpen by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(snapshot) {
        if (!edited && snapshot != null) {
            width = snapshot.size.width.toString(); height = snapshot.size.height.toString()
            density = snapshot.density.toString()
        }
    }
    val validation = runCatching {
        ScreenRequest(
            if (changeSize) ScreenSize(width.toInt(), height.toInt()) else null,
            if (changeDensity) density.toInt() else null,
        ).also(ScreenRequest::validate)
    }
    val draft = validation.getOrNull()
    val locked = state.busy || state.applying || state.testing
    val editable = !locked
    val applicable = editable && state.connected && state.storageError == null && state.saved.recovery == null

    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    fun notice(message: String) = ScreenNotice.render(context, message)
    val connectionMessage = if (state.connected) null else state.error?.let(::notice)
    val hasResult = state.storageError != null || (state.connected && state.error != null) || state.session.message != null
    LazyColumn(
        modifier.imePadding(), state = list,
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item("screen_current") {
            Surface(color = colors.surfaceContainerLow, shape = MaterialTheme.shapes.large) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Heading(if (snapshot != null && !state.connected) stringResource(R.string.last_reading) else stringResource(R.string.current_config),
                            Modifier.weight(1f))
                        IconButton(onRefresh, enabled = editable) {
                            HzIcon(R.drawable.sym_refresh, description = stringResource(R.string.refresh_reading))
                        }
                    }
                    if (snapshot != null) {
                        DetailRow(stringResource(R.string.resolution), "${snapshot.size.label} px")
                        DetailRow(stringResource(R.string.density), "${snapshot.density} dpi")
                        DetailRow(stringResource(R.string.system_default), "${snapshot.defaultSize.label} px · ${snapshot.defaultDensity} dpi")
                    }
                    if (!state.connected) {
                        Text(connectionMessage ?: if (snapshot == null) stringResource(R.string.screen_requires_shizuku)
                            else stringResource(R.string.screen_lost),
                            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        TextButton(onOpenPermissions) {
                            HzIcon(R.drawable.sym_key, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.open_permissions))
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                }
            }
        }
        if (hasResult) item("screen_result") {
            Text(notice(state.storageError ?: state.error?.takeIf { state.connected } ?: state.session.message.orEmpty()),
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp),
                color = if ((state.connected && state.error != null) || state.storageError != null || state.session.phase == ScreenPhase.RECOVERY_REQUIRED)
                    colors.error else colors.onSurfaceVariant)
        }
        item("screen_custom") {
            Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (editId != null) Heading(stringResource(R.string.editing, name))
                ToggleRow(stringResource(R.string.change_resolution), if (changeSize) stringResource(R.string.resolution_hint) else "",
                    changeSize, { changeSize = it; edited = true }, editable)
                if (changeSize) {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val stacked = maxWidth < 252.dp * LocalDensity.current.fontScale
                        val fieldWidth = if (stacked) maxWidth else (maxWidth - 12.dp) / 2
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ScreenNumberField(stringResource(R.string.width), width, { width = it; edited = true }, editable,
                                Modifier.width(fieldWidth).testTag("screen_width"))
                            ScreenNumberField(stringResource(R.string.height), height, { height = it; edited = true }, editable,
                                Modifier.width(fieldWidth).testTag("screen_height"))
                        }
                    }
                }
                ToggleRow(stringResource(R.string.change_density), stringResource(R.string.density_hint),
                    changeDensity, { changeDensity = it; edited = true }, editable)
                if (changeDensity) ScreenNumberField(stringResource(R.string.density_dpi), density, { density = it; edited = true }, editable,
                    Modifier.fillMaxWidth().testTag("screen_density"))
                if (edited && draft == null) {
                    val error = validation.exceptionOrNull()
                    Text(if (error is NumberFormatException) stringResource(R.string.fields_required)
                        else error?.message?.let(::notice) ?: stringResource(R.string.check_values),
                        style = MaterialTheme.typography.bodyMedium, color = colors.error)
                }
                Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HzIcon(R.drawable.sym_warning, Modifier.size(20.dp), colors.primary)
                    Text(stringResource(R.string.screen_warning),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                Button(onClick = { draft?.let(onApply) }, enabled = applicable && draft != null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("screen_apply")) {
                    Text(stringResource(R.string.test_settings), textAlign = TextAlign.Center)
                }
                FilledTonalButton(onClick = { saveOpen = true }, enabled = editable && draft != null && state.storageError == null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("screen_save")) {
                    Text(if (editId == null) stringResource(R.string.save_without_apply) else stringResource(R.string.save_changes), textAlign = TextAlign.Center)
                }
                if (editId != null) TextButton(onClick = {
                    editId = null; name = ""; legend = ""; edited = false
                }) { Text(stringResource(R.string.cancel_edit)) }
            }
        }
        item("screen_presets_title") { Heading(stringResource(R.string.saved_settings), Modifier.padding(start = 4.dp, top = 6.dp)) }
        if (state.saved.presets.isEmpty()) item("screen_empty") {
            Text(stringResource(R.string.no_saved_settings), Modifier.padding(horizontal = 4.dp),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        items(state.saved.presets, key = { "screen_preset_${it.id}" }) { preset ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(preset.name, style = MaterialTheme.typography.titleMedium)
                Text(requestLabel(preset.request), style = MaterialTheme.typography.bodyLarge, color = colors.primary)
                if (preset.legend.isNotBlank()) Text(preset.legend, style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton({ onApply(preset.request) }, enabled = applicable) { Text(stringResource(R.string.test_preset)) }
                    TextButton({
                        editId = preset.id; name = preset.name; legend = preset.legend
                        changeSize = preset.request.changesSize; changeDensity = preset.request.changesDensity
                        width = preset.request.size?.width?.toString().orEmpty()
                        height = preset.request.size?.height?.toString().orEmpty()
                        density = preset.request.density?.toString().orEmpty(); edited = true; saveOpen = false
                        scope.launch { list.scrollToItem(if (hasResult) 2 else 1) }
                    }, enabled = editable) { Text(stringResource(R.string.edit)) }
                    IconButton({ deleting = preset.id }, enabled = editable && state.storageError == null) {
                        HzIcon(R.drawable.sym_delete, description = stringResource(R.string.delete_named, preset.name))
                    }
                }
            }
        }
        item("screen_restore") {
            SectionCard(stringResource(R.string.restore)) {
                if (state.saved.recovery != null && !state.testing && !state.applying) {
                    Text(stringResource(R.string.pending_recovery),
                        style = MaterialTheme.typography.bodyMedium, color = colors.error)
                }
                FilledTonalButton(onPrevious, enabled = editable && state.connected && state.canRestore && state.storageError == null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.revert_previous), textAlign = TextAlign.Center)
                }
                TextButton(onDefault, enabled = applicable && snapshot != null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.restore_system), textAlign = TextAlign.Center)
                }
                Text(stringResource(R.string.reset_hint),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }

    if (saveOpen) AlertDialog(onDismissRequest = { if (!state.busy) saveOpen = false },
        title = { Text(if (editId == null) stringResource(R.string.save_settings) else stringResource(R.string.save_changes)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(name, { name = it.take(64) }, label = { Text(stringResource(R.string.preset_name)) }, singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("screen_preset_name"), enabled = !state.busy)
            OutlinedTextField(legend, { legend = it.take(240) }, label = { Text(stringResource(R.string.preset_note)) }, minLines = 2, maxLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("screen_preset_legend"), enabled = !state.busy)
            Text(stringResource(R.string.no_change_on_save), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        } },
        confirmButton = { TextButton(onClick = { draft?.let { onSave(editId, name, legend, it) }; saveOpen = false },
            enabled = name.isNotBlank() && draft != null && !state.busy) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton({ saveOpen = false }, enabled = !state.busy) { Text(stringResource(R.string.cancel)) } })
    deleting?.let { id -> AlertDialog(onDismissRequest = { deleting = null }, title = { Text(stringResource(R.string.delete_preset)) },
        text = { Text(stringResource(R.string.delete_hint)) },
        confirmButton = { TextButton({ onDelete(id); deleting = null }, enabled = !state.busy) { Text(stringResource(R.string.delete), color = colors.error) } },
        dismissButton = { TextButton({ deleting = null }) { Text(stringResource(R.string.cancel)) } }) }

    if (state.applying) {
        AlertDialog(onDismissRequest = {}, title = { Text(stringResource(R.string.applying)) },
            text = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                Text(stringResource(R.string.checking_android))
            } },
            confirmButton = {})
    }

    if (state.testing) {
        val remaining = ((state.session.deadline - nowMillis + 999L) / 1000L).coerceIn(0L, 20L)
        AlertDialog(onDismissRequest = { if (!state.busy) onCancel() }, title = { Text(stringResource(R.string.keep_question)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.revert_countdown, remaining), style = MaterialTheme.typography.titleLarge)
                LinearProgressIndicator(progress = { remaining / 20f }, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.keep_hint))
                state.error?.let { Text(notice(it), color = MaterialTheme.colorScheme.error) }
            } },
            confirmButton = { TextButton(onConfirm, enabled = remaining > 0 && !state.busy) { Text(stringResource(R.string.keep)) } },
            dismissButton = { TextButton(onCancel, enabled = !state.busy) { Text(stringResource(R.string.revert_now)) } })
    }
}

@Composable
private fun ScreenNumberField(label: String, value: String, change: (String) -> Unit, enabled: Boolean, modifier: Modifier) {
    OutlinedTextField(value, { text -> if (text.length <= 5 && text.all(Char::isDigit)) change(text) },
        modifier = modifier, label = { Text(label) }, singleLine = true, enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
}
private fun requestLabel(request: ScreenRequest) = listOfNotNull(
    request.size?.let { "${it.label} px" }, request.density?.let { "$it dpi" },
).joinToString(" · ")
