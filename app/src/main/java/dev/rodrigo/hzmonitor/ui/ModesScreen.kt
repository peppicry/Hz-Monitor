package dev.rodrigo.hzmonitor.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.advanced.RefreshRateControlState
import dev.rodrigo.hzmonitor.advanced.RefreshRateRules
import dev.rodrigo.hzmonitor.advanced.ShizukuAccess
import dev.rodrigo.hzmonitor.display.DisplayRates
import dev.rodrigo.hzmonitor.model.DisplayState
import dev.rodrigo.hzmonitor.util.RateFormat
import kotlin.math.abs

@Composable
fun ModesScreen(
    state: DisplayState,
    control: RefreshRateControlState,
    onAdaptive: (Float) -> Unit,
    onFixed: (Float) -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
    onMinimum: (Float?) -> Unit = {},
    onMaximum: (Float?) -> Unit = {},
    onOpenProfiles: () -> Unit = {},
    onOpenPermissions: () -> Unit = {},
    onOpenScreenConfiguration: () -> Unit = {},
) {
    val snapshot = state.snapshot
    val rates = remember(snapshot?.activeMode, snapshot?.supportedModes) { DisplayRates.available(snapshot) }
    val maxRate = rates.firstOrNull()
    val ready = control.access == ShizukuAccess.READY
    val enabled = ready && !control.busy
    val adaptiveSelected = ready && maxRate != null &&
        RefreshRateRules.confirmed(control.minSetting, 0f) &&
        RefreshRateRules.confirmed(control.peakSetting, maxRate)
    val fixedSelected = if (ready) rates.firstOrNull { rate ->
        RefreshRateRules.confirmed(control.minSetting, rate) &&
            RefreshRateRules.confirmed(control.peakSetting, rate)
    } else null

    var manualEditor by rememberSaveable { mutableIntStateOf(MANUAL_EDITOR_NONE) }
    var minChoice by rememberSaveable { mutableStateOf<Float?>(null) }
    var maxChoice by rememberSaveable { mutableStateOf<Float?>(null) }
    var draftEdited by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(control.minSetting, control.peakSetting, rates, adaptiveSelected, manualEditor) {
        if (!draftEdited) {
            if (adaptiveSelected) {
                minChoice = null
                maxChoice = null
            } else {
                val savedMin = control.minSetting?.toFloatOrNull()?.takeIf { it > 0f }
                val savedMax = control.peakSetting?.toFloatOrNull()
                minChoice = savedMin?.let { value -> rates.firstOrNull { sameRate(value, it) } }
                maxChoice = savedMax?.let { value -> rates.firstOrNull { sameRate(value, it) } }
            }
        }
    }

    val validMinimumDraft = minChoice == null ||
        (rates.any { sameRate(minChoice, it) } &&
            (maxChoice == null || minChoice!! < maxChoice!! || sameRate(minChoice, maxChoice!!)))
    val validMaximumDraft = maxChoice == null ||
        (rates.any { sameRate(maxChoice, it) } &&
            (minChoice == null || maxChoice!! > minChoice!! || sameRate(maxChoice, minChoice!!)))
    val colors = MaterialTheme.colorScheme
    val known = ready && control.confirmed != false && !control.busy
    val summary = when {
        control.busy -> "Consultando limites…"
        !known -> "Limites não confirmados"
        adaptiveSelected -> "Adaptativo · até ${RateFormat.hz(maxRate)}"
        fixedSelected != null -> "Fixo · ${RateFormat.hz(fixedSelected)}"
        control.minSetting == null && control.peakSetting == null -> "Padrão do sistema"
        else -> "Personalizado · ${rangeDescription(control.minSetting, control.peakSetting)}"
    }
    LazyColumn(
        modifier,
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(key = "refresh_control") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp).testTag("refresh_rate_control_card"),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Taxa de atualização", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                Text(summary, style = MaterialTheme.typography.headlineSmall, color = colors.primary,
                    modifier = Modifier.testTag("rate_summary"))
                if (control.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (!ready && !control.busy) {
                    val reason = when (control.access) {
                        ShizukuAccess.NOT_INSTALLED -> "Shizuku não instalado"
                        ShizukuAccess.NOT_RUNNING -> "Shizuku desconectado"
                        ShizukuAccess.PERMISSION_REQUIRED -> "Autorize o Hz Monitor no Shizuku."
                        ShizukuAccess.PERMISSION_DENIED -> "Autorização negada no Shizuku."
                        else -> control.result ?: "Não foi possível verificar o Shizuku."
                    }
                    Column {
                        Text(reason, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onOpenPermissions) {
                            HzIcon(R.drawable.sym_key, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.open_permissions))
                        }
                    }
                }
                if (!control.busy && control.result != null &&
                    (ready || (control.confirmed == false && control.access != ShizukuAccess.ERROR))) {
                    Text(control.result, style = MaterialTheme.typography.bodyMedium,
                        color = if (control.confirmed == false) colors.error else colors.onSurfaceVariant)
                }
                Heading("Taxas disponíveis", Modifier.padding(top = 4.dp))
                if (rates.isEmpty()) {
                    Text("Taxas indisponíveis para a resolução atual.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    val choices = buildList {
                        if (maxRate != null) add(Choice("Adaptativo", adaptiveSelected && known, enabled, "adaptive") {
                            draftEdited = false
                            onAdaptive(maxRate)
                        })
                        rates.forEach { rate ->
                            add(Choice(RateFormat.hz(rate), known && sameRate(fixedSelected, rate), enabled,
                                "rate_${RateFormat.number(rate)}") {
                                draftEdited = false
                                onFixed(rate)
                            })
                        }
                    }
                    ChoiceGrid(choices)
                    Text("O Android pode ajustar a taxa conforme o uso e a bateria.",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
        item(key = "limits") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading("Intervalo manual", Modifier.padding(horizontal = 4.dp))
                Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerLow) {
                    Column {
                        LimitRow("Mínimo", if (known) minimumSettingLabel(control.minSetting) else "—",
                            enabled, Modifier.testTag("minimum_summary")) {
                            draftEdited = false
                            manualEditor = MANUAL_EDITOR_MINIMUM
                        }
                        // The adaptive ceiling is shown above. The manual editor has no override in this mode.
                        LimitRow("Máximo", when {
                            !known -> "—"
                            adaptiveSelected -> "Sem máximo"
                            else -> maximumSettingLabel(control.peakSetting)
                        },
                            enabled, Modifier.testTag("maximum_summary")) {
                            draftEdited = false
                            manualEditor = MANUAL_EDITOR_MAXIMUM
                        }
                    }
                }
            }
        }
        if (control.originalSaved) {
            item(key = "restore") {
                Column(Modifier.padding(horizontal = 4.dp)) {
                    TextButton(onRestore, enabled = enabled) {
                        HzIcon(R.drawable.sym_restart_alt, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Restaurar configuração anterior")
                    }
                    Text("Recupera os valores anteriores à primeira alteração.",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
        item(key = "experimental") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Experimental", Modifier.padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerLow) {
                    Column {
                        ControlLink(R.drawable.sym_apps, "Perfis por aplicativo", "open_app_profiles", onOpenProfiles)
                        ControlLink(R.drawable.sym_aspect_ratio, "Resolução e densidade", "open_screen_configuration",
                            onOpenScreenConfiguration)
                    }
                }
            }
        }
    }

    when (manualEditor) {
        MANUAL_EDITOR_MINIMUM -> ManualLimitSheet(
            minimum = true,
            rates = rates,
            choice = minChoice,
            oppositeChoice = maxChoice,
            enabled = enabled,
            validDraft = validMinimumDraft,
            onChoice = {
                minChoice = it
                draftEdited = true
            },
            onApply = {
                draftEdited = false
                manualEditor = MANUAL_EDITOR_NONE
                onMinimum(minChoice)
            },
            onDismiss = {
                draftEdited = false
                manualEditor = MANUAL_EDITOR_NONE
            },
        )
        MANUAL_EDITOR_MAXIMUM -> ManualLimitSheet(
            minimum = false,
            rates = rates,
            choice = maxChoice,
            oppositeChoice = minChoice,
            enabled = enabled,
            validDraft = validMaximumDraft,
            onChoice = {
                maxChoice = it
                draftEdited = true
            },
            onApply = {
                draftEdited = false
                manualEditor = MANUAL_EDITOR_NONE
                onMaximum(maxChoice)
            },
            onDismiss = {
                draftEdited = false
                manualEditor = MANUAL_EDITOR_NONE
            },
        )
    }
}

@Composable
private fun ControlLink(@DrawableRes symbol: Int, title: String, tag: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, color = colors.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().testTag(tag)) {
        Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            HzIcon(symbol, tint = colors.primary)
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            HzIcon(R.drawable.sym_keyboard_arrow_right, tint = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun LimitRow(label: String, value: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth(),
        color = colors.surfaceContainerLow) {
        Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BoxWithConstraints(Modifier.weight(1f)) {
                val ink = if (enabled) colors.primary else colors.onSurfaceVariant
                if (maxWidth < 220.dp * LocalDensity.current.fontScale) {
                    Column {
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                        Text(value, style = MaterialTheme.typography.titleMedium, color = ink)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Text(value, style = MaterialTheme.typography.titleMedium, color = ink)
                    }
                }
            }
            HzIcon(R.drawable.sym_expand_more, tint = colors.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManualLimitSheet(
    minimum: Boolean,
    rates: List<Float>,
    choice: Float?,
    oppositeChoice: Float?,
    enabled: Boolean,
    validDraft: Boolean,
    onChoice: (Float?) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val prefix = if (minimum) "minimum" else "maximum"
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SheetSystemBars()
        Column(Modifier.fillMaxWidth().testTag("manual_${prefix}_editor").padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(if (minimum) "Definir mínimo" else "Definir máximo", style = MaterialTheme.typography.titleLarge)
                if (oppositeChoice != null) {
                    val other = if (minimum) "Máximo" else "Mínimo"
                    Text("$other · ${RateFormat.hz(oppositeChoice)}", style = MaterialTheme.typography.bodyMedium)
                }
                ChoiceGrid(buildList {
                    add(Choice(if (minimum) "Sem mínimo" else "Sem máximo",
                        choice == null, enabled, "${prefix}_no_limit") { onChoice(null) })
                    rates.sorted().forEach { rate ->
                        val compatible = oppositeChoice == null || sameRate(rate, oppositeChoice) ||
                            if (minimum) rate < oppositeChoice else rate > oppositeChoice
                        add(Choice(RateFormat.hz(rate), sameRate(choice, rate), enabled && compatible,
                            "${prefix}_${RateFormat.number(rate)}") { onChoice(rate) })
                    }
                })
            }
            Button(onApply, enabled = enabled && validDraft, modifier = Modifier.fillMaxWidth()
                .heightIn(min = 50.dp).testTag("${prefix}_apply")) { Text("Aplicar") }
            Spacer(Modifier.height(4.dp))
        }
    }
}

private fun rangeDescription(min: String?, max: String?): String {
    val low = min?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0 }
    val high = max?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0 }
    return when {
        low != null && high != null -> "${RateFormat.number(low)}–${RateFormat.hz(high)}"
        high != null -> "até ${RateFormat.hz(high)}"
        low != null -> "a partir de ${RateFormat.hz(low)}"
        else -> maximumSettingLabel(max)
    }
}

private fun minimumSettingLabel(raw: String?): String {
    val value = raw?.toFloatOrNull() ?: return "Sem mínimo"
    return if (value == 0f) "Sem mínimo" else RateFormat.hz(value)
}

private fun maximumSettingLabel(raw: String?): String {
    val value = raw?.toFloatOrNull() ?: return "Sem máximo"
    if (value == Float.POSITIVE_INFINITY) return "Máximo suportado"
    return RateFormat.hz(value)
}

private const val MANUAL_EDITOR_NONE = 0
private const val MANUAL_EDITOR_MINIMUM = 1
private const val MANUAL_EDITOR_MAXIMUM = 2

private fun sameRate(first: Float?, second: Float): Boolean =
    first != null && abs(first - second) < 0.001f
