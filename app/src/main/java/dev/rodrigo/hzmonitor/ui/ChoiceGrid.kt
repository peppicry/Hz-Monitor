@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package dev.rodrigo.hzmonitor.ui

import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.rodrigo.hzmonitor.R

@Composable
internal fun HzIcon(@DrawableRes id: Int, modifier: Modifier = Modifier,
                    tint: Color = LocalContentColor.current, description: String? = null) {
    Icon(painterResource(id), description, modifier.size(24.dp), tint)
}

@Composable
internal fun Heading(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

internal data class Choice(
    val label: String,
    val selected: Boolean,
    val enabled: Boolean = true,
    val tag: String? = null,
    val onClick: () -> Unit,
)

// Balance all rows, e.g. seven modes over three columns become 3 + 2 + 2.
internal fun choiceRowSizes(size: Int, capacity: Int): List<Int> {
    if (size == 0) return emptyList()
    val rows = (size + capacity - 1) / capacity
    return List(rows) { size / rows + if (it < size % rows) 1 else 0 }
}

private fun Choice.family(default: FontFamily?) = when (tag) {
    "font_MANROPE" -> ManropeFamily
    "font_SYSTEM" -> FontFamily.Default
    else -> default
}

@Composable
internal fun ChoiceGrid(
    options: List<Choice>,
    modifier: Modifier = Modifier,
    segmented: Boolean = false,
    pending: String? = null,
) {
    if (options.isEmpty()) return
    val style = if (segmented) MaterialTheme.typography.labelLarge else MaterialTheme.typography.rateLabel
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labels = options.map { it.label to it.family(style.fontFamily) }
    val (labelWidth, height) = remember(labels, style, density, measurer, segmented) {
        with(density) {
            val sizes = labels.map { (text, family) ->
                measurer.measure(text, style.copy(fontFamily = family), softWrap = false).size
            }
            sizes.maxOf { it.width }.toDp() + 2.dp to
                maxOf(if (segmented) 48.dp else 56.dp, sizes.maxOf { it.height }.toDp() + 20.dp)
        }
    }
    val gap = if (segmented) 4.dp else 5.dp
    BoxWithConstraints(modifier.fillMaxWidth().selectableGroup()) {
        val width = maxWidth
        val required = labelWidth + if (segmented) 24.dp else 44.dp
        val capacity = ((width + gap) / (required + gap)).toInt().coerceIn(1, if (segmented) 4 else 5)
        val rows = remember(options.size, capacity) { choiceRowSizes(options.size, capacity) }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
            var start = 0
            rows.forEach { count ->
                val cell = (width - gap * (count - 1)) / count
                val roomForMark = cell >= labelWidth + 44.dp
                val first = start
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(count) { index ->
                        val option = options[first + index]
                        key(option.tag ?: option.label) {
                            ConnectedChoice(option, Modifier.weight(1f).fillMaxHeight(), height, segmented,
                                index == 0, index == count - 1, roomForMark, pending != null && option.tag == pending)
                        }
                    }
                }
                start += count
            }
        }
    }
}

@Composable
private fun ConnectedChoice(
    option: Choice, modifier: Modifier, minHeight: Dp, segmented: Boolean,
    first: Boolean, last: Boolean, roomForMark: Boolean, applying: Boolean,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scheme = MaterialTheme.motionScheme
    val active = option.selected && option.enabled
    val outside by animateDpAsState(when {
        pressed -> 17.dp
        active -> 36.dp
        else -> if (segmented) 28.dp else 24.dp
    }, scheme.fastSpatialSpec(), label = "outer corner")
    val inside by animateDpAsState(when {
        active && !pressed -> 36.dp
        pressed -> 15.dp
        else -> if (segmented) 5.dp else 8.dp
    }, scheme.fastSpatialSpec(), label = "inner corner")
    val left = if (first) outside else inside
    val right = if (last) outside else inside
    val background by animateColorAsState(when {
        active -> cs.primary
        applying -> cs.primaryContainer
        !option.enabled -> cs.surfaceContainer
        pressed -> lerp(cs.surfaceContainerHigh, cs.primary, .16f)
        segmented -> cs.surfaceContainerHigh
        else -> lerp(cs.surfaceContainerHigh, cs.primaryContainer, .38f)
    }, scheme.fastEffectsSpec(), label = "choice surface")
    val ink by animateColorAsState(when {
        applying -> cs.onPrimaryContainer
        !option.enabled -> cs.onSurfaceVariant.copy(alpha = .73f)
        active -> cs.onPrimary
        else -> cs.onSurface
    }, scheme.fastEffectsSpec(), label = "choice label")
    val pulse = feedback()
    val tag = option.tag?.let { Modifier.testTag(it) } ?: Modifier
    val waiting = if (applying) stringResource(R.string.applying) else null
    val style = if (segmented) MaterialTheme.typography.labelLarge else MaterialTheme.typography.rateLabel
    val mark by animateFloatAsState(if ((option.selected || applying) && roomForMark) 1f else 0f,
        scheme.fastEffectsSpec(), label = "check")
    Box(modifier.heightIn(min = minHeight).pressMotion(interaction)
        .clip(RoundedCornerShape(left, right, right, left)).background(background).then(tag)
        .selectable(option.selected, interaction, ripple(), option.enabled, Role.RadioButton) {
            pulse()
            option.onClick()
        }.semantics { if (waiting != null) stateDescription = waiting }
        .padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        if (mark > 0f) {
            HzIcon(if (applying) R.drawable.ex_clock else R.drawable.sym_check,
                Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(16.dp)
                    .graphicsLayer { alpha = mark; scaleX = mark; scaleY = mark }, ink)
        }
        // Keep the text centered and still while the mark comes and goes.
        Text(option.label, Modifier.fillMaxWidth().padding(horizontal = 8.dp), style = style,
            fontFamily = option.family(style.fontFamily), color = ink, textAlign = TextAlign.Center)
    }
}
