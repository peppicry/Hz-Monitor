@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.rodrigo.hzmonitor.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.screen.*

@Composable
internal fun ScreenCard(
    facet: Facet, icon: Int, title: String, decoration: Boolean = false,
    trailing: @Composable () -> Unit = {}, body: @Composable ColumnScope.(Tones) -> Unit,
) {
    val tone = tones(facet)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(tone.surface)) {
        if (decoration) CornerMark(facet, tone.accent, compact = true)
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ToneMark(icon, facet, 40)
                Text(title, Modifier.weight(1f).semantics { heading() }, color = tone.text,
                    style = MaterialTheme.typography.titleMedium)
                trailing()
            }
            body(tone)
        }
    }
}

@Composable
internal fun CurrentScreenCard(
    state: ScreenControlState, enabled: Boolean, onRefresh: () -> Unit, onOpenPermissions: () -> Unit,
    message: String?,
) {
    val actual = state.session.snapshot
    val pulse = feedback()
    val title = if (actual != null && !state.connected) R.string.last_reading else R.string.current_config
    ScreenCard(Facet.DISPLAY, R.drawable.sym_aspect_ratio, stringResource(title), decoration = true,
        trailing = {
            IconButton({ pulse(); onRefresh() }, Modifier.testTag("screen_refresh"), enabled = enabled) {
                HzIcon(R.drawable.sym_refresh, tint = tones(Facet.DISPLAY).accent,
                    description = stringResource(R.string.refresh_reading))
            }
        }) { tone ->
        if (actual != null) Comparison(actual, tone)
        if (!state.connected) {
            Text(message ?: stringResource(if (actual == null) R.string.screen_requires_shizuku else R.string.screen_lost),
                style = MaterialTheme.typography.bodyMedium, color = tone.detail)
            if (!state.busy) ScreenAction(R.string.open_permissions, R.drawable.sym_key, "screen_access",
                enabled = enabled, onClick = onOpenPermissions)
        }
    }
}

@Composable
private fun Comparison(actual: ScreenSnapshot, tone: Tones) {
    val now = stringResource(R.string.scr_now)
    val system = stringResource(R.string.system)
    val custom = stringResource(R.string.scr_modified)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = LocalDensity.current.fontScale
        val compact = maxWidth < 326.dp * scale
        val narrow = maxWidth < 222.dp * scale
        @Composable
        fun Cell(label: String, modifier: Modifier, modified: Boolean = false, secondary: Boolean = false) {
            Row(modifier, horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (modified) {
                    HzIcon(R.drawable.sym_edit, Modifier.size(14.dp), tone.accent, custom)
                    Spacer(Modifier.width(4.dp))
                }
                Text(label, color = if (modified) tone.accent else if (secondary) tone.detail else tone.text,
                    textAlign = TextAlign.End, style = if (secondary) MaterialTheme.typography.bodyMedium
                    else MaterialTheme.typography.readout)
            }
        }
        @Composable
        fun Parameter(title: String, effective: String, default: String, modified: Boolean) {
            if (compact) Text(title, style = detailStyle, color = tone.detail)
            if (narrow) {
                Text("$now · $effective", color = if (modified) tone.accent else tone.text,
                    style = MaterialTheme.typography.readout,
                    modifier = Modifier.semantics { if (modified) stateDescription = custom })
                Text("$system · $default", color = tone.detail, style = MaterialTheme.typography.bodyMedium)
            } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (!compact) Text(title, Modifier.weight(.94f), color = tone.detail, style = MaterialTheme.typography.bodyMedium)
                Cell(effective, Modifier.weight(1.16f), modified)
                Cell(default, Modifier.weight(1f), secondary = true)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!narrow) Row(Modifier.fillMaxWidth()) {
                if (!compact) Spacer(Modifier.weight(.94f))
                Text(now, Modifier.weight(1.16f), textAlign = TextAlign.End, color = tone.detail, style = detailStyle)
                Text(system, Modifier.weight(1f), textAlign = TextAlign.End, color = tone.detail, style = detailStyle)
            }
            Parameter(stringResource(R.string.resolution), actual.size.label, actual.defaultSize.label,
                actual.overrideSize != null)
            Parameter(stringResource(R.string.density), "${actual.density} dpi", "${actual.defaultDensity} dpi",
                actual.overrideDensity != null)
        }
    }
}

@Composable
internal fun ScreenWarning() {
    val tone = tones(Facet.ACCESS)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(tone.surface).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ToneMark(R.drawable.sym_warning, Facet.ACCESS, 36)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(R.string.scr_safety), color = tone.text, style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.screen_warning), color = tone.detail, style = detailStyle)
        }
    }
}

@Composable
internal fun ScreenAction(
    label: Int, icon: Int, tag: String, enabled: Boolean, primary: Boolean = false,
    busy: Boolean = false, attention: Boolean = false, detail: String? = null, onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val pulse = feedback()
    val background = when {
        attention -> cs.errorContainer
        primary -> cs.primary
        else -> cs.secondaryContainer
    }
    val color = when {
        attention -> cs.onErrorContainer
        primary -> cs.onPrimary
        else -> cs.onSecondaryContainer
    }
    Button(onClick = { pulse(); onClick() }, enabled = enabled && !busy, interactionSource = interactions,
        modifier = Modifier.fillMaxWidth().heightIn(min = if (primary) 58.dp else 52.dp)
            .testTag(tag).pressMotion(interactions),
        shape = if (detail == null) CircleShape else RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = background, contentColor = color,
            disabledContainerColor = lerp(cs.surfaceContainerHigh, cs.surface, .26f),
            disabledContentColor = cs.onSurfaceVariant.copy(alpha = .73f))) {
        if (busy && LocalOptions.current.motion) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        else HzIcon(if (busy) R.drawable.ex_clock else icon, Modifier.size(21.dp))
        Spacer(Modifier.width(9.dp))
        Column(if (detail == null) Modifier else Modifier.weight(1f)) {
            Text(stringResource(label), textAlign = if (detail == null) TextAlign.Center else TextAlign.Start,
                style = MaterialTheme.typography.labelLarge)
            if (detail != null) Text(detail, style = detailStyle)
        }
    }
}

@Composable
internal fun RecoveryCard(
    state: ScreenControlState, editable: Boolean, applicable: Boolean, onPrevious: () -> Unit, onDefault: () -> Unit,
) {
    val previous = state.saved.recoveryOrigin ?: state.saved.recovery ?: state.saved.previous
    val snapshot = state.session.snapshot
    ScreenCard(Facet.ACCESS, R.drawable.sym_restart_alt, stringResource(R.string.restore)) { tone ->
        if (state.saved.recovery != null && !state.testing && !state.applying) {
            Text(stringResource(R.string.pending_recovery), style = MaterialTheme.typography.bodyMedium, color = cs.error)
        }
        ScreenAction(R.string.revert_previous, R.drawable.sym_history, "screen_previous",
            editable && state.connected && state.canRestore && state.storageError == null,
            detail = previous?.let { backup ->
                listOfNotNull(
                    if (backup.sizeChanged) "${backup.before.size.label} px" else null,
                    if (backup.densityChanged) "${backup.before.density} dpi" else null,
                ).joinToString(" · ")
            } ?: stringResource(R.string.no_previous), onClick = onPrevious)
        ScreenAction(R.string.restore_system, R.drawable.sym_restart_alt, "screen_system",
            enabled = applicable && snapshot != null, attention = true,
            detail = snapshot?.let { "${it.defaultSize.label} px · ${it.defaultDensity} dpi" }, onClick = onDefault)
        Text(stringResource(R.string.reset_hint), style = detailStyle, color = tone.detail)
    }
}
