package dev.rodrigo.hzmonitor.ui

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.display.DisplayDetails
import dev.rodrigo.hzmonitor.display.DisplayRates
import dev.rodrigo.hzmonitor.display.RefreshMode
import dev.rodrigo.hzmonitor.display.RefreshRateStatistics
import dev.rodrigo.hzmonitor.model.*
import dev.rodrigo.hzmonitor.settings.AppSettings
import dev.rodrigo.hzmonitor.util.RateFormat

@Composable
fun HomeScreen(state: State<DisplayState>, service: ServiceState, settings: AppSettings,
               permissions: DiagnosticState, toggle: (Boolean) -> Unit, modifier: Modifier = Modifier,
               openNotifications: () -> Unit = {},
               refreshMode: RefreshMode = RefreshMode.UNKNOWN,
               details: DisplayDetails = DisplayDetails(),
               statistics: RefreshRateStatistics? = null) {
    // Read the live state in the individual visible items. A new Hz value should
    // neither rebuild the grid nor invalidate the status switch or statistics.
    val running = service.phase == ServicePhase.RUNNING
    val busy = service.phase == ServicePhase.STARTING || service.phase == ServicePhase.STOPPING
    val gridState = rememberLazyGridState()
    val readingVisible by remember { derivedStateOf {
        gridState.layoutInfo.visibleItemsInfo.any { it.key == "reading" }
    } }
    val statisticsVisible by remember { derivedStateOf {
        gridState.layoutInfo.visibleItemsInfo.any { it.key == "statistics" }
    } }
    BoxWithConstraints(modifier) {
        val twoColumns = maxWidth >= (if (maxHeight < 460.dp) 526.dp else 700.dp) && LocalDensity.current.fontScale <= 1.3f && statistics != null
        val gauge = if (twoColumns) minOf(234.dp, ((maxHeight - 22.dp) / 0.88f).coerceAtLeast(148.dp))
            else minOf(322.dp, (maxHeight * 0.49f).coerceAtLeast(200.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (twoColumns) 2 else 1),
            modifier = Modifier.fillMaxSize(),
            state = gridState,
            contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "reading") {
                val snapshot = state.value.snapshot
                val availableRates = remember(snapshot?.activeMode?.width, snapshot?.activeMode?.height, snapshot?.supportedModes) {
                    DisplayRates.available(snapshot)
                }
                RateHero(
                    RateFormat.number(snapshot?.logicalRefreshRate),
                    Modifier.padding(bottom = 2.dp),
                    maxGaugeHz = availableRates.firstOrNull() ?: 120f,
                    maxDiameter = gauge,
                    availableRates = availableRates,
                    visible = readingVisible,
                )
            }
            if (statistics != null) {
                item(key = "statistics") { RefreshStatisticsRoute(statistics, statisticsVisible) }
            }
            item(key = "monitor", span = { GridItemSpan(maxLineSpan) }) {
                val known = permissions.checkedAtMillis != null && permissions.error == null
                val t = tones(Facet.STATUS)
                Surface(shape = MaterialTheme.shapes.extraLarge, color = t.surface, contentColor = t.text) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ToneMark(Facet.STATUS.icon, Facet.STATUS, 42, running)
                            ToggleRow(stringResource(R.string.status_show), when (service.phase) {
                            ServicePhase.STARTING -> stringResource(R.string.starting)
                            ServicePhase.STOPPING -> stringResource(R.string.stopping)
                            else -> ""
                            }, running, toggle, !busy)
                        }
                        if (!permissions.canShowNotification && (known || permissions.error != null)) {
                            val reason = when {
                                !known -> stringResource(R.string.notifications_unknown)
                                permissions.channelImportance == 0 -> stringResource(R.string.channel_block)
                                else -> stringResource(R.string.notifications_block)
                            }
                            Text(reason, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(openNotifications) { Text(stringResource(R.string.open_permissions)) }
                        } else if (service.phase == ServicePhase.ERROR) {
                            Text(stringResource(R.string.start_failed),
                                Modifier.padding(bottom = 10.dp), color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            item(key = "display", span = { GridItemSpan(maxLineSpan) }) {
                DisplayInformationCard(state.value, details, refreshMode)
            }
            if (settings.showHistory) {
                item(key = "history", span = { GridItemSpan(maxLineSpan) }) {
                    val changes = state.value.history
                    SectionCard(stringResource(R.string.latest_changes), Facet.MONITOR, R.drawable.sym_history) {
                        if (changes.isEmpty()) {
                            Text(stringResource(R.string.changes_empty), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        changes.take(8).forEach { change ->
                            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(remember(change.timestampMillis) { timeLabel(change.timestampMillis) }, Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(RateFormat.hz(change.logicalRefreshRate),
                                    style = MaterialTheme.typography.rateLabel, textAlign = TextAlign.End)
                            }
                        }
                    }
                }
            }
        }
    }
}
