package dev.rodrigo.hzmonitor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.display.DisplayDetails
import dev.rodrigo.hzmonitor.display.RefreshMode
import dev.rodrigo.hzmonitor.model.DisplayState

@Composable
fun DisplayInformationCard(state: DisplayState, details: DisplayDetails, refreshMode: RefreshMode) {
    val applied = details.resolution
    val resolution = applied?.dimensions?.label ?: state.snapshot?.activeMode?.resolution
    SectionCard(stringResource(R.string.screen_info)) {
        val label = when {
            applied?.forced == true -> stringResource(R.string.resolution_forced)
            applied == null && resolution != null -> stringResource(R.string.resolution_mode)
            else -> stringResource(R.string.resolution)
        }
        DetailRow(label, resolution?.let { "$it px" } ?: stringResource(R.string.unknown_value))
        DetailRow(stringResource(R.string.system_mode), stringResource(refreshMode.labelRes))
        DetailRow(stringResource(R.string.hdr_formats), details.hdrLabel(LocalContext.current::getString))
        DetailRow(stringResource(R.string.density), details.densityDpi?.let { "$it dpi" } ?: stringResource(R.string.unknown_value))
        DetailRow(stringResource(R.string.smallest_width), details.smallestWidthDp?.let { "$it dp" } ?: stringResource(R.string.unknown_value))
        DetailRow(stringResource(R.string.brightness), stringResource(details.brightness.labelRes))
        if (state.error != null) Text(stringResource(R.string.display_unavailable), color = MaterialTheme.colorScheme.error)
    }
}
