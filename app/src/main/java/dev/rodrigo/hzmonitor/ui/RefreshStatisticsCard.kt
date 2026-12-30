package dev.rodrigo.hzmonitor.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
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
    var snapshot by remember(statistics) { mutableStateOf(statistics.snapshot()) }
    LaunchedEffect(statistics, visible, lifecycle) {
        if (visible) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                snapshot = statistics.snapshot()
                delay(1_000L)
            }
        }
    }
    RefreshStatisticsCard(snapshot, onReset = {
        statistics.reset()
        snapshot = statistics.snapshot()
    })
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun RefreshStatisticsCard(snapshot: RefreshStatisticsSnapshot, onReset: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) {
        NumberFormat.getNumberInstance(locale).apply {
            isGroupingUsed = false
            minimumFractionDigits = 0
            maximumFractionDigits = 2
        }
    }
    fun value(hz: Number?): String = hz?.let { number.format(it) } ?: "—"
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().testTag("refresh_statistics").padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Heading(stringResource(R.string.session_stats), Modifier.weight(1f))
            IconButton(onClick = onReset, enabled = snapshot.minimumHz != null,
                modifier = Modifier.testTag("reset_statistics")) {
                HzIcon(R.drawable.sym_restart_alt, description = stringResource(R.string.reset_stats))
            }
        }
        if (!snapshot.active && snapshot.minimumHz != null) {
            Text(stringResource(R.string.paused), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        val context = LocalContext.current
        val values = listOf(stringResource(R.string.stat_min) to value(snapshot.minimumHz),
            stringResource(R.string.stat_avg) to value(snapshot.averageHz), stringResource(R.string.stat_max) to value(snapshot.maximumHz))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val scale = LocalDensity.current.fontScale
            val wideNumbers = values.any { it.second.length > 5 }
            if (maxWidth < (if (wideNumbers) 352.dp else 272.dp) * scale) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    values.forEach { (label, rate) -> DetailRow(label, if (rate == "—") rate else "$rate Hz") }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    values.forEach { (label, rate) ->
                        Column(Modifier.weight(1f).clearAndSetSemantics {
                            contentDescription = if (rate == "—") context.getString(R.string.stat_empty, label) else "$label, $rate hertz"
                        },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(rate, style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"))
                            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(MaterialTheme.shapes.small)
            .clickable { expanded = !expanded }.semantics {
                stateDescription = if (expanded) context.getString(R.string.expanded) else context.getString(R.string.collapsed)
            }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HzIcon(R.drawable.sym_history, Modifier.size(20.dp), colors.primary)
            Text(if (expanded) stringResource(R.string.hide_history) else stringResource(R.string.history), Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge, color = colors.primary)
            HzIcon(if (expanded) R.drawable.sym_expand_less else R.drawable.sym_expand_more,
                tint = colors.primary)
        }
        if (expanded) {
            if (snapshot.history.isEmpty()) {
                Text(stringResource(R.string.history_empty), style = MaterialTheme.typography.bodyMedium)
            } else {
                RefreshStatisticsChart(snapshot, number)
            }
            Text(stringResource(R.string.history_info),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun RefreshStatisticsChart(snapshot: RefreshStatisticsSnapshot, number: NumberFormat) {
    val description = stringResource(R.string.history_description)
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val maxHz = snapshot.history.maxOfOrNull { it.hz }?.coerceAtLeast(1f) ?: 1f
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("${number.format(maxHz)} Hz",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                for (fraction in listOf(0f, 0.5f, 1f)) {
                    val gy = pad + height * fraction
                    drawLine(grid, Offset(pad, gy), Offset(pad + width, gy), 1.dp.toPx())
                }
                snapshot.history.forEachIndexed { index, span ->
                    val previous = snapshot.history.getOrNull(index - 1)
                    // A step chart, not smoothed/interpolated rates; never connect a gap.
                    if (previous?.endMillis == span.startMillis) {
                        drawLine(line, Offset(x(span.startMillis), y(previous.hz)),
                            Offset(x(span.startMillis), y(span.hz)), 2.dp.toPx())
                    }
                    drawLine(line, Offset(x(span.startMillis), y(span.hz)),
                        Offset(x(span.endMillis), y(span.hz)), 2.dp.toPx())
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("−60 s", style = MaterialTheme.typography.labelSmall)
            Text(stringResource(R.string.now), style = MaterialTheme.typography.labelSmall)
        }
    }
}
