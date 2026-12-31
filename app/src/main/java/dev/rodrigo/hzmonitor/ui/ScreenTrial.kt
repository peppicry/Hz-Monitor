@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.rodrigo.hzmonitor.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.screen.*

@Composable
internal fun ApplyingScreen() {
    HzDialog(facet = Facet.DISPLAY, icon = Facet.DISPLAY.icon, onDismissRequest = {},
        title = { Text(stringResource(R.string.applying)) },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (LocalOptions.current.motion) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                else HzIcon(R.drawable.ex_clock)
                Text(stringResource(R.string.checking_android))
            }
        }, confirmButton = {})
}

@Composable
internal fun ScreenTrial(
    state: ScreenControlState, nowMillis: Long, errorMessage: String?,
    onConfirm: () -> Unit, onCancel: () -> Unit,
) {
    // The remote service is the only owner of the deadline. Animations never
    // determine the number printed here or extend the confirmation window.
    val remaining = confirmationTime(state.session.deadline, nowMillis)
    val seconds = (remaining + 999L) / 1000L
    val scheme = MaterialTheme.motionScheme
    val progress = animateFloatAsState(remaining / 20_000f, scheme.fastEffectsSpec(), label = "recovery")
    val tint by animateColorAsState(if (seconds <= 5) cs.error else cs.primary, scheme.fastEffectsSpec(), label = "urgency")
    val countdown = stringResource(R.string.revert_countdown, seconds)
    val before = state.session.backup?.before
    val after = state.session.snapshot
    val amoled = LocalOptions.current.amoled
    val editorDensity = LocalDensity.current
    Dialog(onDismissRequest = { if (!state.busy) onCancel() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        // A separate dialog window otherwise replaces the editor's text scale.
        CompositionLocalProvider(LocalDensity provides editorDensity) {
            BoxWithConstraints(Modifier.safeDrawingPadding().padding(8.dp), contentAlignment = Alignment.Center) {
                val scale = LocalDensity.current.fontScale
                val tight = maxHeight < 416.dp * scale || maxWidth < 300.dp * scale
                val pad = if (tight) 12.dp else 22.dp
                Surface(Modifier.widthIn(max = 428.dp).fillMaxWidth(), shape = RoundedCornerShape(32.dp),
                    color = if (amoled) Color.Black else lerp(cs.surfaceContainerHigh, tones(Facet.DISPLAY).surface, .32f),
                    contentColor = cs.onSurface) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(pad),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(if (tight) 8.dp else 14.dp)) {
                        val timer: @Composable () -> Unit = {
                            Box(Modifier.size(if (tight) 54.dp else 104.dp).clearAndSetSemantics {
                                if (!tight) contentDescription = countdown
                            }, contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(progress = { progress.value.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxSize(), color = tint,
                                    strokeWidth = if (tight) 5.dp else 8.dp, trackColor = tint.copy(.14f))
                                if (!tight) Text(stringResource(R.string.scr_seconds, seconds),
                                    style = MaterialTheme.typography.statValue(false), color = tint)
                            }
                        }
                        val title = stringResource(R.string.keep_question)
                        if (tight) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                timer()
                                Text(countdown, Modifier.weight(1f), color = tint, style = MaterialTheme.typography.titleMedium)
                            }
                        } else {
                            timer()
                            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                        }
                        if (!tight && after != null) PreviewDifference(before, after)
                        ScreenAction(R.string.keep, R.drawable.sym_check, "screen_keep",
                            remaining > 0 && !state.busy, primary = true, onClick = onConfirm)
                        ScreenAction(R.string.revert_now, R.drawable.sym_history, "screen_revert",
                            !state.busy, attention = seconds <= 5, onClick = onCancel)
                        if (tight && after != null) PreviewDifference(before, after)
                        if (errorMessage != null) Text(errorMessage, color = cs.error, style = MaterialTheme.typography.bodyMedium)
                        Text(stringResource(R.string.keep_hint), style = detailStyle, textAlign = TextAlign.Center,
                            color = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewDifference(before: ScreenSnapshot?, after: ScreenSnapshot) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
        .background(cs.primary.copy(.08f)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (before != null) {
            Text(stringResource(R.string.scr_before) + " · ${before.size.label} px · ${before.density} dpi",
                style = detailStyle, color = cs.onSurfaceVariant)
        }
        Text(stringResource(R.string.scr_now) + " · ${after.size.label} px · ${after.density} dpi",
            style = MaterialTheme.typography.readout)
    }
}
