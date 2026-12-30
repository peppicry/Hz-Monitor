package dev.rodrigo.hzmonitor.ui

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
import androidx.compose.ui.text.font.FontWeight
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
fun HomeScreen(state: DisplayState, service: ServiceState, settings: AppSettings,
               permissions: DiagnosticState, toggle: (Boolean) -> Unit, modifier: Modifier = Modifier,
               openNotifications: () -> Unit = {},
               refreshMode: RefreshMode = RefreshMode.UNKNOWN,
               details: DisplayDetails = DisplayDetails(),
               statistics: RefreshRateStatistics? = null) {
    val snapshot = state.snapshot
    val availableRates = remember(snapshot?.activeMode, snapshot?.supportedModes) {
        DisplayRates.available(snapshot)
    }
    val running = service.phase == ServicePhase.RUNNING
    val busy = service.phase == ServicePhase.STARTING || service.phase == ServicePhase.STOPPING
    val gridState = rememberLazyGridState()
    val statisticsVisible by remember { derivedStateOf {
        gridState.layoutInfo.visibleItemsInfo.any { it.key == "statistics" }
    } }
    BoxWithConstraints(modifier) {
        val twoColumns = maxWidth >= (if (maxHeight < 460.dp) 526.dp else 700.dp) && LocalDensity.current.fontScale <= 1.3f && statistics != null
        val gauge = if (twoColumns) minOf(234.dp, ((maxHeight - 22.dp) / 0.88f).coerceAtLeast(148.dp))
            else minOf(276.dp, (maxHeight * 0.51f).coerceAtLeast(175.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (twoColumns) 2 else 1),
            modifier = Modifier.fillMaxSize(),
            state = gridState,
            contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "reading") {
                RateHero(
                    RateFormat.number(snapshot?.logicalRefreshRate),
                    Modifier.padding(vertical = 8.dp),
                    maxGaugeHz = availableRates.firstOrNull() ?: 120f,
                    maxDiameter = gauge,
                    availableRates = availableRates,
                )
            }
            if (statistics != null) {
                item(key = "statistics") { RefreshStatisticsRoute(statistics, statisticsVisible) }
            }
            item(key = "monitor", span = { GridItemSpan(maxLineSpan) }) {
                val known = permissions.checkedAtMillis != null && permissions.error == null
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        ToggleRow(stringResource(R.string.status_show), when (service.phase) {
                            ServicePhase.STARTING -> stringResource(R.string.starting)
                            ServicePhase.STOPPING -> stringResource(R.string.stopping)
                            else -> ""
                        }, running, toggle, !busy)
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
                DisplayInformationCard(state, details, refreshMode)
            }
            if (settings.showHistory) {
                item(key = "history", span = { GridItemSpan(maxLineSpan) }) {
                    SectionCard(stringResource(R.string.latest_changes)) {
                        if (state.history.isEmpty()) {
                            Text(stringResource(R.string.changes_empty), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        state.history.take(8).forEach { change ->
                            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(timeLabel(change.timestampMillis), Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(RateFormat.hz(change.logicalRefreshRate), fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"))
                            }
                        }
                    }
                }
            }
        }
    }
}
