@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.rodrigo.hzmonitor.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.screen.*
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
internal fun EditorPanel(
    facet: Facet, icon: Int, title: String, description: String, tag: String,
    expanded: Boolean, enabled: Boolean, onToggle: (Boolean) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tone = tones(facet)
    val motion = MaterialTheme.motionScheme
    val radius by animateDpAsState(if (expanded) 28.dp else 36.dp, motion.fastSpatialSpec(), label = "panel")
    val fill by animateColorAsState(if (expanded) tone.surface else lerp(cs.surface, tone.surface, .52f),
        motion.fastEffectsSpec(), label = "tint")
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState()
    val pulse = feedback()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(radius)).background(fill)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).testTag(tag)
            .toggleable(expanded, source, ripple(), enabled, Role.Switch) { pulse(); onToggle(it) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ToneMark(icon, facet, 42, formed = !down)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = tone.text)
                if (description.isNotBlank()) Text(description, style = detailStyle, color = tone.detail)
            }
            Switch(expanded, null, enabled = enabled, colors = SwitchDefaults.colors(
                checkedTrackColor = tone.accent, checkedThumbColor = ink(tone.accent)))
        }
        AnimatedVisibility(expanded,
            enter = expandVertically(motion.fastSpatialSpec(), expandFrom = Alignment.Top) + fadeIn(motion.fastEffectsSpec()),
            exit = shrinkVertically(motion.fastSpatialSpec(), shrinkTowards = Alignment.Top) + fadeOut(motion.fastEffectsSpec())) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        }
    }
}

@Composable
private fun PixelField(value: String, title: String, tag: String, tone: Tones,
                       enabled: Boolean, error: String?, invalidPair: Boolean, onInput: (String) -> Unit) {
    TextField(value, { if (it.numericInput()) onInput(it) }, Modifier.fillMaxWidth().testTag(tag),
        enabled = enabled, textStyle = MaterialTheme.typography.rateLabel,
        label = { Text(title) }, suffix = { Text("px", style = detailStyle) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(18.dp), colors = inputColors(tone), isError = error != null || invalidPair,
        supportingText = error?.let { { Text(it) } })
}

private fun String.numericInput() = length <= 5 && all(Char::isDigit)

@Composable
private fun inputColors(tone: Tones): TextFieldColors {
    val fill = lerp(tone.surface, cs.surface, .72f)
    val none = androidx.compose.ui.graphics.Color.Transparent
    return TextFieldDefaults.colors(
        focusedContainerColor = cs.surface, unfocusedContainerColor = fill, errorContainerColor = fill,
        focusedIndicatorColor = none, unfocusedIndicatorColor = none, disabledIndicatorColor = none,
        errorIndicatorColor = none, cursorColor = tone.accent, focusedLabelColor = tone.accent,
    )
}

@Composable
internal fun ResolutionPanel(draft: ScreenDraft, choices: List<ScreenSize>, original: ScreenSize?,
                            enabled: Boolean, change: (ScreenDraft) -> Unit) {
    val facet = Facet.STATUS
    val tone = tones(facet)
    EditorPanel(facet, R.drawable.sym_aspect_ratio, stringResource(R.string.resolution),
        stringResource(R.string.scr_logical), "screen_size_toggle", draft.changeSize, enabled,
        { change(draft.copy(changeSize = it, edited = true)) }) {
        if (choices.isNotEmpty()) {
            val selected = choices.firstOrNull {
                !draft.custom && it.width == draft.widthPx && it.height == draft.heightPx
            }
            ChoiceGrid(choices.map { size ->
                Choice(size.label, selected == size, enabled, "size_${size.width}x${size.height}") {
                    change(draft.select(size))
                }
            } + Choice(stringResource(R.string.scr_custom), selected == null, enabled, "size_custom") {
                change(draft.copy(edited = true, custom = true))
            }, segmented = true)
            Text(stringResource(R.string.scr_modes), style = detailStyle, color = tone.detail)
        } else Text(stringResource(R.string.resolution_hint), style = detailStyle, color = tone.detail)

        val badPair = remember(draft.width, draft.height, draft.resetSize) {
            draft.widthPx != null && draft.heightPx != null &&
                draft.copy(changeDensity = false).request() == null
        }
        val error = stringResource(R.string.scr_side)
        val show = draft.edited || draft.width.isNotBlank() || draft.height.isNotBlank()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stack = maxWidth < 239.dp * LocalDensity.current.fontScale
            val width: @Composable () -> Unit = {
                PixelField(draft.width, stringResource(R.string.width), "screen_width", tone, enabled,
                    error.takeIf { show && draft.widthPx == null }, badPair) { change(draft.withWidth(it)) }
            }
            val height: @Composable () -> Unit = {
                PixelField(draft.height, stringResource(R.string.height), "screen_height", tone, enabled,
                    error.takeIf { show && draft.heightPx == null }, badPair) { change(draft.withHeight(it)) }
            }
            if (stack) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                width()
                height()
            } else Row(Modifier.fillMaxWidth()) {
                Box(Modifier.weight(1f)) { width() }
                Box(Modifier.width(28.dp).heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
                    Text("×", color = tone.detail, style = MaterialTheme.typography.titleLarge)
                }
                Box(Modifier.weight(1f)) { height() }
            }
        }
        if (badPair) Text(stringResource(R.string.dimension_limits), style = detailStyle, color = cs.error)
        if (original != null || draft.ratio != null) {
            val pulse = feedback()
            val locked = draft.ratio != null
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).testTag("screen_ratio")
                .toggleable(locked, enabled = enabled, role = Role.Checkbox) {
                    pulse()
                    change(draft.lock(if (it) original else null))
                }.padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HzIcon(R.drawable.sym_lock, Modifier.size(19.dp), tone.detail)
                Text(stringResource(R.string.scr_ratio), Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium, color = tone.text)
                Checkbox(locked, null, enabled = enabled, colors = CheckboxDefaults.colors(
                    checkedColor = tone.accent, checkmarkColor = ink(tone.accent)))
            }
        }
    }
}

@Composable
internal fun DensityPanel(draft: ScreenDraft, default: Int?, enabled: Boolean, change: (ScreenDraft) -> Unit) {
    val facet = Facet.GENERAL
    val tone = tones(facet)
    val dpi = draft.dpi
    val delta = if (dpi != null && default != null) dpi - default else null
    val subtitle = when {
        !draft.changeDensity || delta == null -> stringResource(R.string.density_hint)
        delta < 0 -> stringResource(R.string.scr_dpi_less, "${-delta} dpi")
        delta > 0 -> stringResource(R.string.scr_dpi_more, "$delta dpi")
        else -> stringResource(R.string.system_default)
    }
    EditorPanel(facet, R.drawable.sym_density, stringResource(R.string.density), subtitle,
        "screen_density_toggle", draft.changeDensity, enabled, { change(draft.copy(changeDensity = it, edited = true)) }) {
        val label = stringResource(R.string.density_dpi)
        val invalid = dpi == null && (draft.edited || draft.density.isNotBlank())
        val hint = stringResource(R.string.density_limits)
        val pulse = feedback()
        val field: @Composable () -> Unit = {
            TextField(draft.density, { if (it.numericInput()) change(draft.withDensity(it)) },
                Modifier.widthIn(max = 220.dp).fillMaxWidth().testTag("screen_density")
                    .semantics { contentDescription = label; if (invalid) error(hint) },
                enabled = enabled, singleLine = true, isError = invalid,
                textStyle = MaterialTheme.typography.statValue(false).copy(textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                suffix = { Text("dpi", style = MaterialTheme.typography.bodyMedium) },
                shape = RoundedCornerShape(22.dp), colors = inputColors(tone))
        }
        val step: @Composable (Int) -> Unit = { amount ->
            DensityStep(amount, tone, enabled && dpi != null && (dpi + amount) in dpiRange) {
                change(draft.step(amount))
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth < 120.dp + 155.dp * LocalDensity.current.fontScale) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    field()
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        step(-1)
                        step(1)
                    }
                }
            } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                step(-1)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { field() }
                step(1)
            }
        }
        if (invalid) Text(hint, color = cs.error, style = detailStyle)
        val marker = default?.takeIf { it in dpiRange }
        val value = (draft.density.toIntOrNull() ?: default ?: dpiRange.first).coerceIn(dpiRange)
        val colors = SliderDefaults.colors(thumbColor = tone.accent, activeTrackColor = tone.accent,
            inactiveTrackColor = lerp(tone.surface, tone.accent, .20f))
        val status = dpi?.let { "$it dpi" } ?: stringResource(R.string.check_values)
        val track = remember {
            SliderState(value.toFloat(), 0, dpiRange.first.toFloat()..dpiRange.last.toFloat())
        }
        SideEffect { track.value = value.toFloat() }
        Slider(track, { next ->
            val n = next.roundToInt()
            if (n != dpi) {
                if (marker != null && (n == marker || (n - marker) * (value - marker) < 0)) pulse()
                change(draft.slide(next))
            }
        }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("screen_slider")
            .semantics { contentDescription = label; stateDescription = status },
            enabled = enabled, colors = colors,
            track = { state ->
                SliderDefaults.Track(sliderState = state, enabled = enabled, colors = colors,
                    modifier = Modifier.drawWithContent {
                        drawContent()
                        if (marker != null) {
                            val fraction = (marker - dpiRange.first).toFloat() / (dpiRange.last - dpiRange.first)
                            val centerX = size.width * fraction
                            val distance = abs(marker - value) * size.width / (dpiRange.last - dpiRange.first)
                            if (distance > 8.dp.toPx()) drawCircle(
                                if (value > marker) ink(tone.accent) else tone.accent, 2.5.dp.toPx(),
                                Offset(centerX, size.height / 2))
                        }
                    })
            })
        if (default != null) {
            TextButton({ pulse(); change(draft.withDensity(default.toString())) },
                Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp).testTag("screen_default_dpi"),
                enabled = enabled && marker != null && default != dpi,
                colors = ButtonDefaults.textButtonColors(contentColor = tone.accent, disabledContentColor = tone.detail)) {
                HzIcon(if (default == dpi) R.drawable.sym_check else R.drawable.sym_restart_alt, Modifier.size(19.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.scr_dpi_default, "$default dpi"), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun DensityStep(amount: Int, tone: Tones, enabled: Boolean, step: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val timeout = LocalViewConfiguration.current.longPressTimeoutMillis
    val current by rememberUpdatedState(step)
    var repeated by remember { mutableStateOf(false) }
    val pulse = feedback()
    // A held button repeats only while its press is active. The eventual
    // release click must not add another dpi after a repeat.
    LaunchedEffect(pressed, enabled) {
        if (pressed && enabled) {
            repeated = false
            delay(timeout)
            pulse()
            repeated = true
            while (pressed) {
                current()
                delay(85)
            }
        }
    }
    val add = amount > 0
    FilledIconButton({
        if (!repeated) { pulse(); current() }
        repeated = false
    }, Modifier.size(50.dp).pressMotion(source).testTag(if (add) "dpi_plus" else "dpi_minus"),
        enabled = enabled, interactionSource = source, colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = tone.accent, contentColor = ink(tone.accent))) {
        HzIcon(if (add) R.drawable.sym_add else R.drawable.sym_minus,
            description = stringResource(if (add) R.string.scr_dpi_up else R.string.scr_dpi_down))
    }
}
