@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package dev.rodrigo.hzmonitor.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.shape.RoundedCornerShape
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
    // A request only identifies which control to mark while the controller is busy.
    // Selection always comes from the two settings read back from Android.
    var request by remember { mutableStateOf<String?>(null) }
    val pending = request.takeIf { control.busy }
    LaunchedEffect(request, control.busy) {
        if (request != null && !control.busy) {
            withFrameNanos { }
            request = null
        }
    }
    val pulse = feedback()
    val summary = when {
        pending != null -> stringResource(R.string.applying)
        control.busy -> stringResource(R.string.limits_reading)
        !known -> stringResource(R.string.limits_unconfirmed)
        adaptiveSelected -> stringResource(R.string.adaptive_summary, RateFormat.hz(maxRate))
        fixedSelected != null -> stringResource(R.string.fixed_summary, RateFormat.hz(fixedSelected))
        control.minSetting == null && control.peakSetting == null -> stringResource(R.string.system_default)
        else -> stringResource(R.string.custom_summary, rangeDescription(control.minSetting, control.peakSetting))
    }
    LazyColumn(
        modifier,
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "refresh_control") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp).testTag("refresh_rate_control_card"),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val facet = Facet.MONITOR
                val tone = tones(facet)
                Surface(shape = MaterialTheme.shapes.extraLarge, color = tone.surface, contentColor = tone.text) {
                    Box(Modifier.fillMaxWidth()) {
                        CornerMark(facet, tone.accent, true)
                        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            ToneMark(R.drawable.ic_hz_control, facet, 48, known)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(stringResource(R.string.refresh_rate), style = detailStyle, color = tone.detail)
                                Text(summary, style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.testTag("rate_summary"))
                                if (ready) Text(stringResource(R.string.x_connected), style = detailStyle, color = tone.detail)
                            }
                        }
                    }
                }
                if (control.busy) LoadingBar()
                if (!ready && !control.busy) {
                    val reason = when (control.access) {
                        ShizukuAccess.NOT_INSTALLED -> stringResource(R.string.shizuku_not_installed)
                        ShizukuAccess.NOT_RUNNING -> stringResource(R.string.shizuku_disconnected)
                        ShizukuAccess.PERMISSION_REQUIRED -> stringResource(R.string.shizuku_authorize)
                        ShizukuAccess.PERMISSION_DENIED -> stringResource(R.string.shizuku_denied)
                        else -> control.result?.let { stringResource(it) } ?: stringResource(R.string.shizuku_unknown)
                    }
                    Column {
                        Text(reason, style = MaterialTheme.typography.bodyMedium)
                        FilledTonalButton(onOpenPermissions) {
                            HzIcon(R.drawable.sym_key, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.open_permissions))
                        }
                    }
                }
                if (!control.busy && control.result != null &&
                    (ready || (control.confirmed == false && control.access != ShizukuAccess.ERROR))) {
                    Text(stringResource(control.result), style = MaterialTheme.typography.bodyMedium,
                        color = if (control.confirmed == false) colors.error else colors.onSurfaceVariant)
                }
                Heading(stringResource(R.string.available_rates), Modifier.padding(top = 4.dp))
                if (rates.isEmpty()) {
                    Text(stringResource(R.string.rates_unavailable), style = MaterialTheme.typography.bodyMedium)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        if (maxRate != null) {
                            AdaptiveRate(maxRate, selected = adaptiveSelected && known,
                                enabled = enabled, applying = pending == "adaptive") {
                                draftEdited = false
                                request = "adaptive"
                                onAdaptive(maxRate)
                            }
                        }
                        ChoiceGrid(rates.map { rate ->
                            val id = "rate_" + RateFormat.number(rate)
                            Choice(RateFormat.hz(rate), known && sameRate(fixedSelected, rate), enabled, id) {
                                draftEdited = false
                                request = id
                                onFixed(rate)
                            }
                        }, pending = pending)
                    }
                    Text(stringResource(R.string.rate_caveat),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
        item(key = "limits") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading(stringResource(R.string.manual_range), Modifier.padding(horizontal = 4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LimitRow(stringResource(R.string.minimum), if (known) minimumSettingLabel(control.minSetting) else "—",
                        enabled, Modifier.testTag("minimum_summary"), minimum = true,
                        open = manualEditor == MANUAL_EDITOR_MINIMUM, applying = pending == "minimum") {
                        draftEdited = false
                        manualEditor = MANUAL_EDITOR_MINIMUM
                    }
                    // The adaptive ceiling is shown above. The manual editor has no override in this mode.
                    LimitRow(stringResource(R.string.maximum), when {
                        !known -> "—"
                        adaptiveSelected -> stringResource(R.string.no_maximum)
                        else -> maximumSettingLabel(control.peakSetting)
                    },
                        enabled, Modifier.testTag("maximum_summary"), minimum = false,
                        open = manualEditor == MANUAL_EDITOR_MAXIMUM, applying = pending == "maximum") {
                        draftEdited = false
                        manualEditor = MANUAL_EDITOR_MAXIMUM
                    }
                }
            }
        }
        if (control.originalSaved) {
            item(key = "restore") {
                Column(Modifier.padding(horizontal = 4.dp)) {
                    FilledTonalButton({ pulse(); request = "restore"; onRestore() }, enabled = enabled) {
                        HzIcon(R.drawable.sym_restart_alt, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.restore_previous))
                    }
                    Text(stringResource(R.string.restore_explanation),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
        item(key = "experimental") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.experimental), Modifier.padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (maxWidth >= 312.dp * LocalDensity.current.fontScale) {
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingsTile(Facet.PROFILES, Modifier.weight(1f).fillMaxHeight(),
                                null, false, click = onOpenProfiles)
                            SettingsTile(Facet.DISPLAY, Modifier.weight(1f).fillMaxHeight(),
                                null, false, click = onOpenScreenConfiguration)
                        }
                    } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsTile(Facet.PROFILES, Modifier.fillMaxWidth(),
                            null, true, click = onOpenProfiles)
                        SettingsTile(Facet.DISPLAY, Modifier.fillMaxWidth(),
                            null, true, click = onOpenScreenConfiguration)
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
                request = "minimum"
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
                request = "maximum"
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
private fun AdaptiveRate(
    maximum: Float, selected: Boolean, enabled: Boolean, applying: Boolean, onClick: () -> Unit,
) {
    val facet = Facet.STATUS
    val tone = tones(facet)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pulse = feedback()
    val motion = MaterialTheme.motionScheme
    val radius by animateDpAsState(when {
        pressed -> 17.dp
        selected -> 38.dp
        else -> 24.dp
    }, motion.fastSpatialSpec(), label = "adaptive corners")
    val surface by animateColorAsState(when {
        selected -> cs.primary
        applying -> cs.primaryContainer
        !enabled -> cs.surfaceContainer
        pressed -> lerp(tone.surface, tone.accent, .1f)
        else -> tone.surface
    }, motion.fastEffectsSpec(), label = "adaptive surface")
    val text by animateColorAsState(when {
        selected -> cs.onPrimary
        applying -> cs.onPrimaryContainer
        enabled -> tone.text
        else -> cs.onSurfaceVariant.copy(alpha = .73f)
    }, motion.fastEffectsSpec(), label = "adaptive text")
    val check by animateFloatAsState(if (selected || applying) 1f else 0f, motion.fastSpatialSpec(),
        label = "adaptive mark")
    val waiting = if (applying) stringResource(R.string.applying) else null
    Row(Modifier.fillMaxWidth().heightIn(min = 70.dp).pressMotion(interaction)
        .clip(RoundedCornerShape(radius)).background(surface).testTag("adaptive")
        .selectable(selected, interaction, ripple(), enabled, Role.RadioButton) { pulse(); onClick() }
        .semantics { if (waiting != null) stateDescription = waiting }
        .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ToneMark(R.drawable.sym_adaptive_rate, facet, 40, formed = !pressed,
            color = if (selected) cs.onPrimary else if (enabled) tone.accent else cs.outline)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.adaptive), Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, color = text)
            if (!selected) Text(stringResource(R.string.profile_up_to, RateFormat.hz(maximum)),
                style = detailStyle, color = if (enabled) tone.detail else text)
        }
        if (check > 0f) HzIcon(if (applying) R.drawable.ex_clock else R.drawable.sym_check,
            modifier = Modifier.graphicsLayer { scaleX = check; scaleY = check; alpha = check.coerceIn(0f, 1f) },
            tint = text)
    }
}

@Composable
private fun LimitRow(
    label: String, value: String, enabled: Boolean, modifier: Modifier,
    minimum: Boolean, open: Boolean, applying: Boolean, onClick: () -> Unit,
) {
    val pulse = feedback()
    val facet = if (minimum) Facet.DISPLAY else Facet.UPDATES
    val symbol = if (minimum) R.drawable.sym_expand_more else R.drawable.sym_expand_less
    val tone = tones(facet)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val rotation = expansionAngle(open)
    val tint by animateColorAsState(when {
        applying -> tone.surface
        open || pressed -> lerp(cs.surfaceContainerLow, tone.surface, .78f)
        else -> lerp(cs.surfaceContainerLow, tone.surface, if (enabled) .48f else .20f)
    }, MaterialTheme.motionScheme.fastEffectsSpec(), label = "limit tint")
    val desc = stringResource(if (open) R.string.expanded else if (applying) R.string.applying else R.string.collapsed)
    Surface(onClick = { pulse(); onClick() }, enabled = enabled, interactionSource = interaction,
        modifier = modifier.fillMaxWidth().pressMotion(interaction).semantics { stateDescription = desc },
        shape = if (minimum) RoundedCornerShape(26.dp, 26.dp, 7.dp, 7.dp)
            else RoundedCornerShape(7.dp, 7.dp, 26.dp, 26.dp), color = tint) {
        Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ToneMark(symbol, facet, 36, formed = !pressed && !open, color = if (enabled) tone.accent else cs.outline)
            BoxWithConstraints(Modifier.weight(1f)) {
                val ink = if (enabled) tone.text else cs.onSurfaceVariant
                if (maxWidth < 212.dp * LocalDensity.current.fontScale) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        Text(value, style = MaterialTheme.typography.rateLabel, color = ink)
                    }
                } else {
                    val valueWidth = maxWidth * .6f
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
                        Text(value, Modifier.widthIn(max = valueWidth), style = MaterialTheme.typography.rateLabel,
                            color = ink, textAlign = TextAlign.End)
                    }
                }
            }
            HzIcon(if (applying) R.drawable.ex_clock else R.drawable.sym_expand_more,
                Modifier.graphicsLayer { rotationZ = rotation }, tint = if (enabled) tone.accent else cs.onSurfaceVariant)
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
    val pulse = feedback()
    val prefix = if (minimum) "minimum" else "maximum"
    val facet = if (minimum) Facet.DISPLAY else Facet.UPDATES
    HzSheet(facet, onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().testTag("manual_${prefix}_editor").padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                FacetTitle(stringResource(if (minimum) R.string.set_minimum else R.string.set_maximum), facet,
                    if (minimum) R.drawable.sym_expand_more else R.drawable.sym_expand_less)
                if (oppositeChoice != null) {
                    val other = if (minimum) stringResource(R.string.maximum) else stringResource(R.string.minimum)
                    Text("$other · ${RateFormat.hz(oppositeChoice)}", style = MaterialTheme.typography.bodyMedium)
                }
                ChoiceGrid(buildList {
                    add(Choice(if (minimum) stringResource(R.string.no_minimum) else stringResource(R.string.no_maximum),
                        choice == null, enabled, "${prefix}_no_limit") { onChoice(null) })
                    rates.sorted().forEach { rate ->
                        val compatible = oppositeChoice == null || sameRate(rate, oppositeChoice) ||
                            if (minimum) rate < oppositeChoice else rate > oppositeChoice
                        add(Choice(RateFormat.hz(rate), sameRate(choice, rate), enabled && compatible,
                            "${prefix}_${RateFormat.number(rate)}") { onChoice(rate) })
                    }
                })
            }
            Button({ pulse(); onApply() }, enabled = enabled && validDraft, modifier = Modifier.fillMaxWidth()
                .heightIn(min = 50.dp).testTag("${prefix}_apply")) { Text(stringResource(R.string.apply)) }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun rangeDescription(min: String?, max: String?): String {
    val low = min?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0 }
    val high = max?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0 }
    return when {
        low != null && high != null -> "${RateFormat.number(low)}–${RateFormat.hz(high)}"
        high != null -> stringResource(R.string.up_to, RateFormat.hz(high))
        low != null -> stringResource(R.string.from_rate, RateFormat.hz(low))
        else -> maximumSettingLabel(max)
    }
}

@Composable
private fun minimumSettingLabel(raw: String?): String {
    val value = raw?.toFloatOrNull() ?: return stringResource(R.string.no_minimum)
    return if (value == 0f) stringResource(R.string.no_minimum) else RateFormat.hz(value)
}

@Composable
private fun maximumSettingLabel(raw: String?): String {
    val value = raw?.toFloatOrNull() ?: return stringResource(R.string.no_maximum)
    if (value == Float.POSITIVE_INFINITY) return stringResource(R.string.max_supported)
    return RateFormat.hz(value)
}

private const val MANUAL_EDITOR_NONE = 0
private const val MANUAL_EDITOR_MINIMUM = 1
private const val MANUAL_EDITOR_MAXIMUM = 2

private fun sameRate(first: Float?, second: Float): Boolean =
    first != null && abs(first - second) < 0.001f
