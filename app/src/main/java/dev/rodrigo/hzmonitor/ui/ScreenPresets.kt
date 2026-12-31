@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.rodrigo.hzmonitor.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.screen.*

internal enum class PresetAction(val label: Int, val icon: Int) {
    LOAD(R.string.scr_load, R.drawable.sym_tune_filled),
    TEST(R.string.test_preset, R.drawable.sym_test_screen),
    RENAME(R.string.scr_rename, R.drawable.sym_edit),
    EDIT(R.string.edit, R.drawable.sym_settings_filled),
    DUPLICATE(R.string.scr_duplicate, R.drawable.sym_duplicate),
    DELETE(R.string.delete, R.drawable.sym_delete),
}

@Composable
internal fun requestLabel(request: ScreenRequest): String = listOfNotNull(
    if (request.resetSize) stringResource(R.string.resolution) + " · " + stringResource(R.string.system)
    else request.size?.let { "${it.label} px" },
    if (request.resetDensity) stringResource(R.string.density) + " · " + stringResource(R.string.system)
    else request.density?.let { "$it dpi" },
).joinToString(" · ")

@Composable
internal fun ScreenPresetCard(
    preset: ScreenPreset, matches: Boolean, editable: Boolean, applicable: Boolean, canStore: Boolean,
    onAction: (PresetAction) -> Unit,
) {
    val facet = remember(preset.id) {
        Facet.entries[Math.floorMod(preset.id.hashCode(), Facet.entries.size)]
    }
    val tone = tones(facet)
    val pulse = feedback()
    var expanded by remember { mutableStateOf(false) }
    val icon = when {
        !preset.request.changesSize -> R.drawable.sym_density
        !preset.request.changesDensity -> R.drawable.sym_aspect_ratio
        else -> R.drawable.sym_tune_filled
    }
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    Row(Modifier.fillMaxWidth().testTag(if (matches) "match_${preset.id}" else "saved_${preset.id}")
        .pressMotion(interactions).clip(RoundedCornerShape(26.dp)).background(tone.surface)
        .clickable(interactions, ripple(), enabled = editable, onClickLabel = stringResource(R.string.scr_load)) {
            pulse()
            onAction(PresetAction.LOAD)
        }.padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ToneMark(icon, facet, 42, formed = !pressed)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(preset.name, style = MaterialTheme.typography.titleMedium, color = tone.text)
            Text(requestLabel(preset.request), style = MaterialTheme.typography.readout, color = tone.detail)
            if (preset.legend.isNotBlank()) Text(preset.legend, style = detailStyle, color = tone.detail)
            if (matches) Row(
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                HzIcon(R.drawable.sym_check_circle, Modifier.size(16.dp), tone.accent)
                Text(stringResource(R.string.scr_matches), color = tone.accent, style = MaterialTheme.typography.labelMedium)
            }
        }
        Box {
            IconButton({ pulse(); expanded = true }, Modifier.testTag("menu_${preset.id}"), enabled = editable) {
                HzIcon(R.drawable.sym_more, tint = tone.text, description = stringResource(R.string.scr_menu, preset.name))
            }
            HzMenu(expanded && editable, { expanded = false }, facet) {
                PresetAction.entries.forEach { action ->
                    val enabled = when (action) {
                        PresetAction.TEST -> applicable
                        PresetAction.LOAD -> editable
                        else -> canStore
                    }
                    HzItem(text = { Text(stringResource(action.label)) },
                        onClick = { expanded = false; onAction(action) },
                        modifier = Modifier.testTag("preset_${action.name}"),
                        enabled = enabled, icon = action.icon, destructive = action == PresetAction.DELETE)
                }
            }
        }
    }
}

@Composable
internal fun EmptyScreenPresets(canSave: Boolean, onSaveCurrent: () -> Unit) {
    ScreenCard(Facet.MONITOR, R.drawable.sym_save, stringResource(R.string.no_saved_settings),
        decoration = true) { tone ->
        Text(stringResource(R.string.scr_empty), style = MaterialTheme.typography.bodyMedium, color = tone.detail)
        if (canSave) ScreenAction(R.string.scr_save_current, R.drawable.sym_add, "screen_save_current",
            enabled = true, onClick = onSaveCurrent)
    }
}

internal enum class ScreenPrompt { SAVE, CURRENT, RENAME, DUPLICATE, DELETE, TEST, DEFAULT }

@Composable
internal fun PresetEditorDialog(
    action: ScreenPrompt, preset: ScreenPreset?, request: ScreenRequest, enabled: Boolean,
    onDismiss: () -> Unit, onSave: (String?, String, String, ScreenRequest) -> Unit,
) {
    val initial = when (action) {
        ScreenPrompt.DUPLICATE -> stringResource(R.string.scr_copy, preset?.name.orEmpty()).take(64)
        else -> preset?.name.orEmpty()
    }
    var name by rememberSaveable { mutableStateOf(initial) }
    var legend by rememberSaveable { mutableStateOf(preset?.legend.orEmpty()) }
    val title = when (action) {
        ScreenPrompt.DUPLICATE -> R.string.scr_duplicate
        ScreenPrompt.RENAME -> R.string.scr_rename
        else -> if (preset == null) R.string.save_settings else R.string.save_changes
    }
    val pulse = feedback()
    HzDialog(facet = Facet.PROFILES, icon = R.drawable.sym_save,
        onDismissRequest = onDismiss, title = { Text(stringResource(title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(requestLabel(request), style = MaterialTheme.typography.readout)
                TextField(name, { name = it.take(64) }, label = { Text(stringResource(R.string.preset_name)) },
                    singleLine = true, shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth().testTag("screen_preset_name"), enabled = enabled)
                if (action != ScreenPrompt.RENAME) {
                    TextField(legend, { legend = it.take(240) }, label = { Text(stringResource(R.string.preset_note)) },
                        minLines = 2, maxLines = 4, shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth().testTag("screen_preset_legend"), enabled = enabled)
                }
                Text(stringResource(R.string.no_change_on_save), style = detailStyle, color = cs.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(onClick = {
                pulse()
                onSave(preset?.id?.takeUnless { action == ScreenPrompt.DUPLICATE }, name, legend, request)
            }, enabled = enabled && name.isNotBlank()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } })
}

@Composable
internal fun ScreenDecision(
    prompt: ScreenPrompt, preset: ScreenPreset?, snapshot: ScreenSnapshot?, enabled: Boolean,
    onDismiss: () -> Unit, onConfirm: () -> Unit,
) {
    val test = prompt == ScreenPrompt.TEST
    val delete = prompt == ScreenPrompt.DELETE
    val pulse = feedback()
    HzDialog(facet = if (test) Facet.DISPLAY else Facet.ACCESS, onDismissRequest = onDismiss,
        icon = if (delete) R.drawable.sym_delete else R.drawable.sym_warning,
        title = { Text(when {
            test -> stringResource(R.string.scr_test_preset, preset?.name.orEmpty())
            delete -> stringResource(R.string.delete_preset)
            else -> stringResource(R.string.scr_restore_title)
        }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (delete && preset != null) Text(preset.name, style = MaterialTheme.typography.titleMedium)
                val values = if (preset != null) requestLabel(preset.request)
                    else snapshot?.let { "${it.defaultSize.label} px · ${it.defaultDensity} dpi" }
                if (values != null) Text(values, style = MaterialTheme.typography.readout)
                if (!test) Text(stringResource(if (delete) R.string.delete_hint else R.string.reset_hint))
                if (!delete) {
                    Text(stringResource(R.string.scr_safety), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.screen_warning), style = detailStyle)
                }
            }
        },
        confirmButton = {
            Button({ pulse(); onConfirm() }, Modifier.testTag("screen_decide"), enabled,
                colors = if (test) ButtonDefaults.buttonColors()
                    else ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError)) {
                Text(stringResource(when {
                    test -> R.string.test_settings
                    delete -> R.string.delete
                    else -> R.string.scr_clear
                }))
            }
        }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } })
}
