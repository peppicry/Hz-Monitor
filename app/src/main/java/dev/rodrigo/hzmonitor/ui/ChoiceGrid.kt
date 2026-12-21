package dev.rodrigo.hzmonitor.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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

/** Measure the largest label at the user's actual font scale, including the selection mark. */
@Composable
internal fun ChoiceGrid(options: List<Choice>, modifier: Modifier = Modifier, segmented: Boolean = false) {
    if (options.isEmpty()) return
    val style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labels = options.map { it.label }
    val (required, cellHeight) = remember(labels, style, density, measurer, segmented) {
        with(density) {
            val sizes = labels.map { measurer.measure(it, style, softWrap = false).size }
            val minWidth = sizes.maxOf { it.width }.toDp() + if (segmented) 26.dp else 44.dp
            val minHeight = maxOf(48.dp, sizes.maxOf { it.height }.toDp() + 22.dp)
            minWidth to minHeight
        }
    }
    val colors = MaterialTheme.colorScheme
    val gap = if (segmented) 4.dp else 8.dp
    BoxWithConstraints(modifier.fillMaxWidth().selectableGroup()) {
        val width = maxWidth - if (segmented) 8.dp else 0.dp
        val capacity = ((width + gap) / (required + gap)).toInt().coerceIn(1, options.size)
        val rows = (options.size + capacity - 1) / capacity
        // Distribute a short last row over the available space.
        val count = (options.size + rows - 1) / rows
        val showCheck = !segmented || (width - gap * (count - 1)) / count >= required + 16.dp
        val track = if (segmented) Modifier.background(colors.surfaceContainerHigh,
            RoundedCornerShape(20.dp)).padding(4.dp) else Modifier
        Column(track.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
            options.chunked(count).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    group.forEach { option ->
                        val background by animateColorAsState(when {
                            option.selected && option.enabled -> colors.primary
                            option.selected -> colors.surfaceContainerHighest
                            segmented -> Color.Transparent
                            else -> colors.surfaceContainer
                        }, tween(140), label = "choice")
                        val ink = when {
                            !option.enabled -> colors.onSurface.copy(alpha = 0.55f)
                            option.selected -> colors.onPrimary
                            else -> colors.onSurface
                        }
                        val tag = option.tag?.let { Modifier.testTag(it) } ?: Modifier
                        Row(Modifier.weight(1f).heightIn(min = cellHeight)
                            .clip(MaterialTheme.shapes.medium).background(background).then(tag)
                            .selectable(option.selected, option.enabled, Role.RadioButton, onClick = option.onClick)
                            .padding(horizontal = 8.dp, vertical = 10.dp), horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically) {
                            if (option.selected && showCheck) {
                                HzIcon(R.drawable.sym_check, Modifier.size(18.dp), ink)
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(option.label, Modifier.fillMaxWidth(), style = style,
                                color = ink, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}
