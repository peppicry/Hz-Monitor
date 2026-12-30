package dev.rodrigo.hzmonitor.ui

import androidx.compose.ui.res.stringResource
import dev.rodrigo.hzmonitor.R

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import kotlin.math.cos
import kotlin.math.sin

/** Only the stroke moves. Neither text nor accessibility ever sees interpolated Hz. */
@Composable
fun RateHero(
    number: String,
    modifier: Modifier = Modifier,
    maxGaugeHz: Float = 120f,
    maxDiameter: Dp = 276.dp,
    availableRates: List<Float> = emptyList(),
) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography
    val unavailable = stringResource(R.string.rate_unknown)
    val rate = number.replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() && it > 0 }
    val max = maxOf(120f, maxGaugeHz, rate ?: 0f)
    fun fraction(hz: Float) = ((hz - 10f) / (max - 10f)).coerceIn(0f, 1f)
    val progress = rate?.let(::fraction)
    val arc = remember { Animatable(progress ?: 0f) }
    // Successive samples interrupt the stroke, never queue animations or start a timer.
    var lastChange by remember { mutableLongStateOf(0L) }
    var hadReading by remember { mutableStateOf(progress != null) }
    LaunchedEffect(progress) {
        val now = android.os.SystemClock.uptimeMillis()
        if (progress != null) {
            if (hadReading && lastChange != 0L && now - lastChange >= 250L) {
                arc.animateTo(progress, tween(125))
            } else arc.snapTo(progress)
        }
        hadReading = progress != null
        lastChange = now
    }

    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val diameter = minOf(maxWidth, maxDiameter)
        Box(Modifier.width(diameter).height(diameter * 0.88f).testTag("current_reading")
            .clearAndSetSemantics {
                contentDescription = if (rate == null) unavailable else "$number hertz"
            }) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.width / 2f)
                val radius = size.width * 0.464f
                val start = 137f
                val sweep = 266f
                val inset = center - Offset(radius, radius)
                val bounds = Size(radius * 2f, radius * 2f)
                fun position(f: Float, r: Float): Offset {
                    val angle = Math.toRadians((start + sweep * f).toDouble())
                    return center + Offset(cos(angle).toFloat() * r, sin(angle).toFloat() * r)
                }
                val stroke = Stroke(width = size.width * .038f, cap = StrokeCap.Round)
                val value = if (progress == null) 0f else arc.value
                val rest = if (progress == null) 0f else value + .033f
                if (rest < 1f) drawArc(colors.outlineVariant, start + sweep * rest, sweep * (1f - rest),
                    false, inset, bounds, style = stroke)
                // Marks correspond only to modes actually exposed at the current resolution.
                availableRates.forEach { hz ->
                    if (hz !in 10f..max) return@forEach
                    val f = fraction(hz)
                    drawLine(colors.onSurfaceVariant.copy(alpha = 0.68f),
                        position(f, radius * .88f), position(f, radius * .92f),
                        2.dp.toPx(), StrokeCap.Round)
                }
                if (progress != null) {
                    if (value > 0f) drawArc(colors.primary, start, sweep * value, false, inset, bounds, style = stroke)
                    val tip = position(value, radius)
                    drawCircle(colors.primary, size.width * .032f, tip)
                    drawCircle(colors.onPrimary, size.width * .012f, tip)
                }
            }
            Column(Modifier.align(Alignment.Center).offset(y = diameter * .053f)
                .width(diameter * .75f), horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText(number, Modifier.fillMaxWidth().height(diameter * .39f).wrapContentHeight(),
                    style = style.displayLarge.copy(color = colors.onSurface, textAlign = TextAlign.Center,
                        lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified),
                    maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(14.sp, 96.sp, 1.sp))
                Text("Hz", style = style.titleLarge, color = colors.primary)
            }
        }
    }
}
