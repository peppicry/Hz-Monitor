// Adapted for Hz Monitor from peppicry/Spectra (7eacff5), Apache-2.0.
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package dev.rodrigo.hzmonitor.ui

import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset

@Composable
internal fun FloatingNavigation(current: Int, navigate: (Int) -> Unit) {
    val pulse = feedback()
    val labels = navigationDestinations.map { stringResource(it.title) }
    val density = LocalDensity.current
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val widths = remember(labels, style, density, measurer) {
        labels.map { with(density) { measurer.measure(it, style, softWrap = false).size.width.toDp() + 1.dp } }
    }
    val longest = widths.max()
    val scheme = MaterialTheme.motionScheme
    val count = labels.size
    val track = updateTransition(current, label = "destination")
    // All moving parts share a clock, including reversals and rapid tab changes.
    val amounts = List(count) { index ->
        track.animateFloat({ scheme.fastSpatialSpec() }, label = "tab " + index) {
            if (it == index) 1f else 0f
        }.value.coerceIn(0f, 1f)
    }
    val total = amounts.sum().coerceAtLeast(.001f)
    val marker = amounts.indices.sumOf { (it * amounts[it]).toDouble() }.toFloat() / total
    Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(
        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
        .padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        BoxWithConstraints(Modifier.widthIn(max = 428.dp).fillMaxWidth().testTag("floatingNavigation")
            .clip(RoundedCornerShape(34.dp)).background(cs.surfaceContainerHigh).padding(6.dp)) {
            val small = maxWidth < 48.dp * count + longest + 12.dp
            val extra = if (small) 0.dp else longest + 12.dp
            val cell = (maxWidth - extra) / count
            Box(Modifier.offset { IntOffset((cell * marker).roundToPx(), 0) }
                .width(cell + extra).height(50.dp).background(cs.primary, CircleShape))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                    navigationDestinations.forEachIndexed { index, page ->
                        val active = index == current
                        val label = labels[index]
                        val amount = amounts[index] / total
                        val tint = lerp(cs.onSurfaceVariant, cs.onPrimary, amount)
                        val scale = 1f + .07f * amount
                        Row(Modifier.weight((cell.value + extra.value * amount).coerceAtLeast(48f))
                            .height(50.dp).clip(CircleShape).testTag("nav_" + index)
                            .selectable(active, role = Role.Tab) { if (!active) { pulse(); navigate(index) } }
                            .semantics { text = AnnotatedString(label) },
                            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            HzIcon(if (amount >= .5f) page.filled else page.outline, tint = tint,
                                modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale })
                            if (!small && amount > 0f) {
                                Box(Modifier.width((widths[index] + 7.dp) * amount).clipToBounds()
                                    .graphicsLayer { alpha = ((amount - .42f) / .58f).coerceIn(0f, 1f) }) {
                                    Text(label, Modifier.wrapContentWidth(unbounded = true, align = Alignment.Start)
                                        .padding(start = 7.dp).clearAndSetSemantics {},
                                        color = tint, style = style, softWrap = false)
                                }
                            }
                        }
                    }
                }
                if (small) Text(labels[current], Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    .clearAndSetSemantics {}, textAlign = TextAlign.Center, style = style)
            }
        }
    }
}
