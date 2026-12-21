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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dev.rodrigo.hzmonitor.R
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.rodrigo.hzmonitor.appGraph
import dev.rodrigo.hzmonitor.screen.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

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
    val connectionMessage = if (state.connected) null else state.error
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
                        Heading(if (snapshot != null && !state.connected) "Última leitura" else "Configuração atual",
                            Modifier.weight(1f))
                        IconButton(onRefresh, enabled = editable) {
                            HzIcon(R.drawable.sym_refresh, description = "Atualizar leitura")
                        }
                    }
                    if (snapshot != null) {
                        DetailRow("Resolução", "${snapshot.size.label} px")
                        DetailRow("Densidade", "${snapshot.density} dpi")
                        DetailRow("Padrão do sistema", "${snapshot.defaultSize.label} px · ${snapshot.defaultDensity} dpi")
                    }
                    if (!state.connected) {
                        Text(connectionMessage ?: if (snapshot == null) "O Shizuku é necessário para consultar e testar valores."
                            else "Sem conexão com o Shizuku. Os valores podem ter mudado.",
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
            Text(state.storageError ?: state.error?.takeIf { state.connected } ?: state.session.message.orEmpty(),
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp),
                color = if ((state.connected && state.error != null) || state.storageError != null || state.session.phase == ScreenPhase.RECOVERY_REQUIRED)
                    colors.error else colors.onSurfaceVariant)
        }
        item("screen_custom") {
            Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (editId != null) Heading("Editar · $name")
                ToggleRow("Alterar resolução", if (changeSize) "Em pixels, na orientação natural da tela." else "",
                    changeSize, { changeSize = it; edited = true }, editable)
                if (changeSize) {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val stacked = maxWidth < 252.dp * LocalDensity.current.fontScale
                        val fieldWidth = if (stacked) maxWidth else (maxWidth - 12.dp) / 2
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ScreenNumberField("Largura", width, { width = it; edited = true }, editable,
                                Modifier.width(fieldWidth).testTag("screen_width"))
                            ScreenNumberField("Altura", height, { height = it; edited = true }, editable,
                                Modifier.width(fieldWidth).testTag("screen_height"))
                        }
                    }
                }
                ToggleRow("Alterar densidade", "Ajusta o tamanho dos elementos da interface.",
                    changeDensity, { changeDensity = it; edited = true }, editable)
                if (changeDensity) ScreenNumberField("Densidade (dpi)", density, { density = it; edited = true }, editable,
                    Modifier.fillMaxWidth().testTag("screen_density"))
                if (edited && draft == null) {
                    val error = validation.exceptionOrNull()
                    Text(if (error is NumberFormatException) "Preencha os campos selecionados."
                        else error?.message ?: "Verifique os valores.",
                        style = MaterialTheme.typography.bodyMedium, color = colors.error)
                }
                Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HzIcon(R.drawable.sym_warning, Modifier.size(20.dp), colors.primary)
                    Text("O teste afeta todo o sistema. Sem confirmação em 20 segundos, o Shizuku tenta restaurar os valores anteriores.",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                Button(onClick = { draft?.let(onApply) }, enabled = applicable && draft != null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("screen_apply")) {
                    Text("Testar configuração", textAlign = TextAlign.Center)
                }
                FilledTonalButton(onClick = { saveOpen = true }, enabled = editable && draft != null && state.storageError == null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("screen_save")) {
                    Text(if (editId == null) "Salvar sem aplicar" else "Salvar alterações", textAlign = TextAlign.Center)
                }
                if (editId != null) TextButton(onClick = {
                    editId = null; name = ""; legend = ""; edited = false
                }) { Text("Cancelar edição") }
            }
        }
        item("screen_presets_title") { Heading("Configurações salvas", Modifier.padding(start = 4.dp, top = 6.dp)) }
        if (state.saved.presets.isEmpty()) item("screen_empty") {
            Text("Nenhuma configuração salva.", Modifier.padding(horizontal = 4.dp),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        items(state.saved.presets, key = { "screen_preset_${it.id}" }) { preset ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(preset.name, style = MaterialTheme.typography.titleMedium)
                Text(requestLabel(preset.request), style = MaterialTheme.typography.bodyLarge, color = colors.primary)
                if (preset.legend.isNotBlank()) Text(preset.legend, style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton({ onApply(preset.request) }, enabled = applicable) { Text("Testar") }
                    TextButton({
                        editId = preset.id; name = preset.name; legend = preset.legend
                        changeSize = preset.request.changesSize; changeDensity = preset.request.changesDensity
                        width = preset.request.size?.width?.toString().orEmpty()
                        height = preset.request.size?.height?.toString().orEmpty()
                        density = preset.request.density?.toString().orEmpty(); edited = true; saveOpen = false
                        scope.launch { list.scrollToItem(if (hasResult) 2 else 1) }
                    }, enabled = editable) { Text("Editar") }
                    IconButton({ deleting = preset.id }, enabled = editable && state.storageError == null) {
                        HzIcon(R.drawable.sym_delete, description = "Excluir ${preset.name}")
                    }
                }
            }
        }
        item("screen_restore") {
            SectionCard("Restaurar") {
                if (state.saved.recovery != null && !state.testing && !state.applying) {
                    Text("Recuperação pendente. Conecte o Shizuku e volte à configuração anterior antes de testar outros valores.",
                        style = MaterialTheme.typography.bodyMedium, color = colors.error)
                }
                FilledTonalButton(onPrevious, enabled = editable && state.connected && state.canRestore && state.storageError == null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Voltar à configuração anterior", textAlign = TextAlign.Center)
                }
                TextButton(onDefault, enabled = applicable && snapshot != null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Restaurar padrão do sistema", textAlign = TextAlign.Center)
                }
                Text("O padrão remove as alterações de resolução e densidade. As configurações salvas não são aplicadas ao iniciar o app ou o dispositivo.",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }

    if (saveOpen) AlertDialog(onDismissRequest = { if (!state.busy) saveOpen = false },
        title = { Text(if (editId == null) "Salvar configuração" else "Salvar alterações") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(name, { name = it.take(64) }, label = { Text("Nome") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("screen_preset_name"), enabled = !state.busy)
            OutlinedTextField(legend, { legend = it.take(240) }, label = { Text("Legenda (opcional)") }, minLines = 2, maxLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("screen_preset_legend"), enabled = !state.busy)
            Text("Salvar não altera a tela.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        } },
        confirmButton = { TextButton(onClick = { draft?.let { onSave(editId, name, legend, it) }; saveOpen = false },
            enabled = name.isNotBlank() && draft != null && !state.busy) { Text("Salvar") } },
        dismissButton = { TextButton({ saveOpen = false }, enabled = !state.busy) { Text("Cancelar") } })
    deleting?.let { id -> AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Excluir configuração?") },
        text = { Text("A exclusão mantém a resolução e a densidade atuais.") },
        confirmButton = { TextButton({ onDelete(id); deleting = null }, enabled = !state.busy) { Text("Excluir", color = colors.error) } },
        dismissButton = { TextButton({ deleting = null }) { Text("Cancelar") } }) }

    if (state.applying) {
        AlertDialog(onDismissRequest = {}, title = { Text("Aplicando configuração…") },
            text = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                Text("Verificando os valores no Android…")
            } },
            confirmButton = {})
    }

    if (state.testing) {
        val remaining = ((state.session.deadline - nowMillis + 999L) / 1000L).coerceIn(0L, 20L)
        AlertDialog(onDismissRequest = { if (!state.busy) onCancel() }, title = { Text("Manter esta configuração?") },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Reversão em ${remaining} s", style = MaterialTheme.typography.titleLarge)
                LinearProgressIndicator(progress = { remaining / 20f }, modifier = Modifier.fillMaxWidth())
                Text("Confirme só se conseguir usar a tela. A reversão depende de o processo responsável continuar ativo.")
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            } },
            confirmButton = { TextButton(onConfirm, enabled = remaining > 0 && !state.busy) { Text("Manter") } },
            dismissButton = { TextButton(onCancel, enabled = !state.busy) { Text("Reverter agora") } })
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
