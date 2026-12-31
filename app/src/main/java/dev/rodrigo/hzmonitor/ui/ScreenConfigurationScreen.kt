package dev.rodrigo.hzmonitor.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.appGraph
import dev.rodrigo.hzmonitor.screen.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun ScreenConfigurationRoute(onOpenPermissions: () -> Unit, modifier: Modifier = Modifier) {
    val graph = LocalContext.current.appGraph
    val controller = graph.screenControl
    val state by controller.state.collectAsStateWithLifecycle()
    val display by graph.display.state.forModeControls()
    val modes = display.snapshot?.supportedModes
    val sizes = remember(modes) { modes.orEmpty().map { ScreenSize(it.width, it.height) }.distinct() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(controller, lifecycle, state.testing) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            controller.refresh()
            while (isActive && state.testing && controller.state.value.testing) {
                controller.poll()
                delay(1_000L)
            }
        }
    }

    // Align each visual tick with the service's elapsedRealtime deadline.
    // Recreating the Activity or resuming only resamples that deadline.
    val deadline = state.session.deadline.takeIf { state.testing }
    var now by remember(deadline) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(lifecycle, deadline) {
        if (deadline != null) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                now = SystemClock.elapsedRealtime()
                val left = deadline - now
                if (left <= 0L) break
                delay((left - 1L) % 1_000L + 1L)
            }
        }
    }
    ScreenConfigurationScreen(state, now, controller::apply, controller::save, controller::remove,
        controller::refresh, controller::restorePrevious, controller::restoreDefault,
        { if (state.session.deadline > SystemClock.elapsedRealtime()) controller.confirm() },
        controller::cancel, onOpenPermissions, modifier, sizes)
}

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
    physicalModes: List<ScreenSize> = emptyList(),
) {
    val snapshot = state.session.snapshot
    val editor = rememberSaveable(stateSaver = ScreenDraft.Saver) { mutableStateOf(ScreenDraft.from(snapshot)) }
    var draft by editor
    // Slider updates do not need to remeasure the mode buttons or pixel fields.
    val resolution by remember(editor) {
        derivedStateOf(structuralEqualityPolicy()) {
            editor.value.copy(density = "", changeDensity = false, resetDensity = false)
        }
    }
    var editId by rememberSaveable { mutableStateOf<String?>(null) }
    var dialogId by rememberSaveable { mutableStateOf<String?>(null) }
    var prompt by rememberSaveable { mutableStateOf<ScreenPrompt?>(null) }
    var processing by remember { mutableStateOf<String?>(null) }
    val edit = state.saved.presets.find { it.id == editId }
    val selected = state.saved.presets.find { it.id == dialogId }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val request = remember(draft) { draft.request() }
    val choices = remember(physicalModes, snapshot?.defaultSize) { resolutionChoices(physicalModes, snapshot?.defaultSize) }
    val editable = !state.busy && !state.applying && !state.testing
    val canStore = editable && state.storageError == null
    val applicable = canStore && state.connected && state.saved.recovery == null
    val context = LocalContext.current
    fun notice(message: String) = ScreenNotice.render(context, message)
    val result = state.storageError ?: state.error?.takeIf { state.connected } ?: state.session.message
    val current = remember(snapshot, state.connected) {
        snapshot?.takeIf { state.connected }?.let { ScreenDraft.from(it).request() }
    }
    val dismiss = { prompt = null; dialogId = null }
    val pulse = feedback()

    LaunchedEffect(snapshot) {
        if (!draft.edited && snapshot != null) draft = ScreenDraft.from(snapshot)
    }
    LaunchedEffect(state.busy) { if (!state.busy) processing = null }
    LaunchedEffect(state.testing, state.applying) { if (state.testing || state.applying) dismiss() }

    LazyColumn(
        modifier.imePadding().testTag("screen_list"), state = list,
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item("screen_current") {
            CurrentScreenCard(state, editable, onRefresh, onOpenPermissions, state.error?.let(::notice))
        }
        if (result != null) item("screen_result") {
            val warning = state.error != null || state.storageError != null || state.session.phase == ScreenPhase.RECOVERY_REQUIRED
            Text(notice(result), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp),
                color = if (warning) cs.error else cs.onSurfaceVariant)
        }
        if (edit != null) item("screen_editing") {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Heading(stringResource(R.string.editing, edit.name), Modifier.weight(1f))
                TextButton({
                    pulse()
                    editId = null
                    draft = ScreenDraft.from(snapshot)
                }, enabled = editable) { Text(stringResource(R.string.cancel_edit)) }
            }
        }
        item("screen_resolution") {
            ResolutionPanel(resolution, choices, snapshot?.defaultSize, editable) { size ->
                draft = size.copy(density = draft.density, changeDensity = draft.changeDensity,
                    resetDensity = draft.resetDensity)
            }
        }
        item("screen_density_editor") {
            DensityPanel(draft, snapshot?.defaultDensity, editable) { draft = it }
        }
        if (draft.changeDensity || draft.changeSize) item("screen_simulation") {
            ScreenPreview(snapshot, request, state.connected)
        } else item("screen_target") {
            Text(stringResource(R.string.choose_target), style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant, modifier = Modifier.padding(6.dp))
        }
        item("screen_safety") { ScreenWarning() }
        item("screen_actions") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ScreenAction(R.string.test_settings, R.drawable.sym_test_screen, "screen_apply",
                    enabled = applicable && request != null, primary = true, busy = state.busy && processing == "test") {
                    processing = "test"
                    request?.let(onApply)
                }
                ScreenAction(if (edit == null) R.string.save_without_apply else R.string.save_changes,
                    R.drawable.sym_save, "screen_save", enabled = canStore && request != null,
                    busy = state.busy && processing == "save") {
                    dialogId = edit?.id
                    prompt = ScreenPrompt.SAVE
                }
            }
        }
        item("screen_presets_title") {
            Heading(stringResource(R.string.saved_settings), Modifier.padding(start = 4.dp, top = 8.dp))
        }
        if (state.saved.presets.isEmpty()) item("screen_empty") {
            EmptyScreenPresets(canStore && current != null) { dialogId = null; prompt = ScreenPrompt.CURRENT }
        }
        items(state.saved.presets, key = { "screen_preset_${it.id}" }) { preset ->
            ScreenPresetCard(preset, applicable && snapshot != null && preset.request.matches(snapshot, snapshot),
                editable, applicable, canStore) { action ->
                when (action) {
                    PresetAction.LOAD, PresetAction.EDIT -> {
                        editId = preset.id.takeIf { action == PresetAction.EDIT }
                        draft = ScreenDraft.from(snapshot, preset.request)
                        scope.launch { list.scrollToItem(if (result != null) 2 else 1) }
                    }
                    else -> {
                        dialogId = preset.id
                        prompt = when (action) {
                            PresetAction.RENAME -> ScreenPrompt.RENAME
                            PresetAction.DUPLICATE -> ScreenPrompt.DUPLICATE
                            PresetAction.DELETE -> ScreenPrompt.DELETE
                            PresetAction.TEST -> ScreenPrompt.TEST
                            else -> null
                        }
                    }
                }
            }
        }
        item("screen_restore") {
            RecoveryCard(state, editable, applicable, onPrevious) {
                dialogId = null
                prompt = ScreenPrompt.DEFAULT
            }
        }
    }

    when {
        state.applying -> ApplyingScreen()
        state.testing -> ScreenTrial(state, nowMillis, state.error?.let(::notice), onConfirm, onCancel)
        else -> prompt?.let { action ->
            when (action) {
                ScreenPrompt.TEST, ScreenPrompt.DELETE, ScreenPrompt.DEFAULT -> {
                    val enabled = when (action) {
                        ScreenPrompt.DELETE -> selected != null && canStore
                        ScreenPrompt.TEST -> selected != null && applicable
                        else -> snapshot != null && applicable
                    }
                    ScreenDecision(action, selected, snapshot, enabled, dismiss) {
                        when (action) {
                            ScreenPrompt.DELETE -> selected?.let {
                                if (editId == it.id) editId = null
                                onDelete(it.id)
                            }
                            ScreenPrompt.TEST -> selected?.let { onApply(it.request) }
                            else -> onDefault()
                        }
                        dismiss()
                    }
                }
                else -> {
                    val values = when (action) {
                        ScreenPrompt.SAVE -> request
                        ScreenPrompt.CURRENT -> current
                        else -> selected?.request
                    }
                    if (values != null) PresetEditorDialog(action, selected, values, canStore, dismiss) { id, name, note, preset ->
                        processing = "save"
                        onSave(id, name, note, preset)
                        dismiss()
                    }
                }
            }
        }
    }
}
