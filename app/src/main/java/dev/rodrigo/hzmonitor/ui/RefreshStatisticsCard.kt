@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package dev.rodrigo.hzmonitor.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.display.RefreshRateStatistics
import dev.rodrigo.hzmonitor.display.RefreshStatisticsSnapshot
import java.text.NumberFormat
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** The one-second timer exists only while this card is visible and the Activity is resumed. */
@Composable
fun RefreshStatisticsRoute(statistics: RefreshRateStatistics, visible: Boolean) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var expanded by rememberSaveable { mutableStateOf(false) }
    var snapshot by remember(statistics) { mutableStateOf(statistics.snapshot(includeHistory = expanded)) }
    LaunchedEffect(statistics, visible, lifecycle) {
        if (visible) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                val next = statistics.snapshot(includeHistory = expanded)
                if (expanded || snapshot.minimumHz != next.minimumHz || snapshot.averageHz != next.averageHz ||
                    snapshot.maximumHz != next.maximumHz || snapshot.active != next.active) {
                    snapshot = next
                }
                delay(1_000L)
            }
        }
    }
    StatisticsContent(snapshot, expanded, onExpanded = {
        if (it) snapshot = statistics.snapshot()
        expanded = it
    }, onReset = {
        statistics.reset()
        snapshot = statistics.snapshot(includeHistory = expanded)
    })
}

@Composable
fun RefreshStatisticsCard(snapshot: RefreshStatisticsSnapshot, onReset: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    StatisticsContent(snapshot, expanded, { expanded = it }, onReset)
}

@Composable
private fun StatisticsContent(
    snapshot: RefreshStatisticsSnapshot, expanded: Boolean, onExpanded: (Boolean) -> Unit, onReset: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) {
        NumberFormat.getNumberInstance(locale).apply {
            isGroupingUsed = false
            minimumFractionDigits = 0
            maximumFractionDigits = 2
        }
    }
    val colors = MaterialTheme.colorScheme
    val pulse = feedback()
    Column(Modifier.fillMaxWidth().testTag("refresh_statistics"),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Heading(stringResource(R.string.session_stats), Modifier.weight(1f).padding(start = 4.dp))
            val source = remember { MutableInteractionSource() }
            val down by source.collectIsPressedAsState()
            val active = snapshot.minimumHz != null
            IconButton(onClick = { pulse(); onReset() }, enabled = active, interactionSource = source,
                modifier = Modifier.testTag("reset_statistics").pressMotion(source)) {
                Box(Modifier.size(38.dp).facetBackground(Facet.GENERAL,
                    if (active) colors.surfaceContainerHigh else colors.surfaceContainer, !down),
                    contentAlignment = Alignment.Center) {
                    HzIcon(R.drawable.sym_restart_alt, Modifier.size(21.dp),
                        if (active) colors.primary else colors.onSurfaceVariant.copy(alpha = .55f),
                        description = stringResource(R.string.reset_stats))
                }
            }
        }
        if (!snapshot.active && snapshot.minimumHz != null) {
            Text(stringResource(R.string.paused), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        val resources = LocalResources.current
        SessionValues(snapshot.minimumHz, snapshot.averageHz, snapshot.maximumHz, number)
        val motion = MaterialTheme.motionScheme
        val transition = updateTransition(expanded, label = "history")
        val radius by transition.animateDp({ motion.fastSpatialSpec() }, label = "radius") {
            if (it) 28.dp else 24.dp
        }
        val angle = transition.animateFloat({ motion.fastSpatialSpec() }, label = "arrow") {
            if (it) 180f else 0f
        }
        val tint = tones(Facet.MONITOR)
        val fill by transition.animateColor({ motion.fastEffectsSpec() }, label = "panel") {
            if (it) lerp(colors.surfaceContainerLow, tint.surface, .30f) else colors.surfaceContainerLow
        }
        val source = remember { MutableInteractionSource() }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(radius)).background(fill)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).pressMotion(source)
                .clip(RoundedCornerShape(24.dp)).clickable(source, ripple(), role = Role.Button) {
                    pulse()
                    onExpanded(!expanded)
                }.semantics {
                    stateDescription = resources.getString(if (expanded) R.string.expanded else R.string.collapsed)
                }.padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                HzIcon(R.drawable.sym_history, Modifier.size(20.dp), colors.primary)
                Text(stringResource(if (expanded) R.string.hide_history else R.string.history), Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge, color = colors.primary)
                HzIcon(R.drawable.sym_expand_more, Modifier.graphicsLayer { rotationZ = angle.value },
                    tint = colors.primary)
            }
            AnimatedVisibility(visible = expanded,
                enter = expandVertically(motion.fastSpatialSpec(), expandFrom = Alignment.Top) +
                    fadeIn(motion.fastEffectsSpec()),
                exit = shrinkVertically(motion.fastSpatialSpec(), shrinkTowards = Alignment.Top) +
                    fadeOut(motion.fastEffectsSpec())) {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (snapshot.history.isEmpty()) {
                        Text(stringResource(R.string.history_empty), style = MaterialTheme.typography.bodyMedium)
                    } else RefreshStatisticsChart(snapshot, number)
                    Text(stringResource(R.string.history_info), style = detailStyle, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

// Window timestamps advance on each snapshot. Leave the cards alone if only
// the history changed, especially when it is collapsed.
@Composable
private fun SessionValues(minimum: Float?, average: Double?, maximum: Float?, number: NumberFormat) {
    val resources = LocalResources.current
    fun value(hz: Number?): String = hz?.let { number.format(it) } ?: "—"
    val values = listOf(stringResource(R.string.stat_min) to value(minimum),
        stringResource(R.string.stat_avg) to value(average), stringResource(R.string.stat_max) to value(maximum))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val stacked = maxWidth < (if (values.any { it.second.length > 5 }) 350.dp else 288.dp) * scale
        @Composable fun metric(index: Int, modifier: Modifier) {
            val (label, rate) = values[index]
            val facet = when (index) { 0 -> Facet.DISPLAY; 1 -> Facet.GENERAL; else -> Facet.UPDATES }
            val t = tones(facet)
            val description = if (rate == "—") resources.getString(R.string.stat_empty, label) else "$label, $rate hertz"
            val digit = MaterialTheme.typography.statValue(rate.length > 4)
            val surface = modifier.clip(RoundedCornerShape(24.dp)).background(t.surface)
                .clearAndSetSemantics { contentDescription = description }
            @Composable fun symbol() {
                Box(Modifier.size(28.dp).facetBackground(facet, t.accent), contentAlignment = Alignment.Center) {
                    val icon = when (index) {
                        0 -> R.drawable.sym_expand_more
                        1 -> R.drawable.ex_motion
                        else -> R.drawable.sym_expand_less
                    }
                    HzIcon(icon, Modifier.size(18.dp), ink(t.accent))
                }
            }
            Box(surface) {
                CornerMark(facet, t.accent, compact = true)
                if (stacked) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        symbol()
                        Text(label, Modifier.weight(1f), color = t.detail, style = MaterialTheme.typography.bodyMedium)
                        Text(rate, color = t.text, style = digit)
                    }
                } else Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    symbol()
                    Spacer(Modifier.height(6.dp))
                    Text(rate, color = t.text, style = digit, textAlign = TextAlign.Center)
                    Text(label, color = t.detail, style = MaterialTheme.typography.statCaption, textAlign = TextAlign.Center)
                }
            }
        }
        if (stacked) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { metric(it, Modifier.fillMaxWidth()) }
        } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(3) { metric(it, Modifier.weight(1f).fillMaxHeight()) }
        }
    }
}

@Composable
private fun RefreshStatisticsChart(snapshot: RefreshStatisticsSnapshot, number: NumberFormat) {
    val description = stringResource(R.string.history_description)
    val line = tones(Facet.MONITOR).accent
    val grid = lerp(cs.outlineVariant, line, .12f).copy(alpha = .68f)
    val maxHz = snapshot.history.maxOfOrNull { it.hz }?.coerceAtLeast(1f) ?: 1f
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("${number.format(maxHz)} Hz",
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.fillMaxWidth().height(132.dp)) {
            Canvas(Modifier.fillMaxSize().testTag("refresh_statistics_chart").semantics {
                contentDescription = description
            }) {
                val pad = 4.dp.toPx()
                val width = (size.width - 2 * pad).coerceAtLeast(1f)
                val height = (size.height - 2 * pad).coerceAtLeast(1f)
                val duration = (snapshot.windowEndMillis - snapshot.windowStartMillis).coerceAtLeast(1L)
                fun x(time: Long) = pad + ((time - snapshot.windowStartMillis).toDouble() / duration).toFloat() * width
                fun y(hz: Float) = pad + height * (1f - hz / maxHz)
                for (index in 0..2) {
                    val gy = pad + height * (index / 2f)
                    drawLine(grid, Offset(pad, gy), Offset(pad + width, gy), 1.dp.toPx())
                }
                val stroke = 2.5.dp.toPx()
                snapshot.history.forEachIndexed { index, span ->
                    val previous = snapshot.history.getOrNull(index - 1)
                    // Draw adjacent samples as steps. Keep gaps in the reading history clear.
                    if (previous?.endMillis == span.startMillis) {
                        drawLine(line, Offset(x(span.startMillis), y(previous.hz)),
                            Offset(x(span.startMillis), y(span.hz)), stroke)
                    }
                    drawLine(line, Offset(x(span.startMillis), y(span.hz)),
                        Offset(x(span.endMillis), y(span.hz)), stroke)
                    if (snapshot.history.getOrNull(index + 1)?.startMillis != span.endMillis) {
                        drawCircle(line, 3.5.dp.toPx(), Offset(x(span.endMillis), y(span.hz)))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("−60 s", style = MaterialTheme.typography.labelMedium)
            Text(stringResource(R.string.now), style = MaterialTheme.typography.labelMedium)
        }
    }
}
