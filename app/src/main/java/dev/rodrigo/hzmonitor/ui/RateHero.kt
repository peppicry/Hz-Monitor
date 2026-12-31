@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package dev.rodrigo.hzmonitor.ui

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.material3.toShape
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlin.math.abs
import androidx.compose.ui.res.stringResource
import dev.rodrigo.hzmonitor.R
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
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
    visible: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography
    val unavailable = stringResource(R.string.rate_unknown)
    val rate = number.replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() && it > 0 }
    val max = maxOf(1f, maxGaugeHz, rate ?: 0f)
    fun fraction(hz: Float) = (hz / max).coerceIn(0f, 1f)
    val progress = rate?.let(::fraction)
    val arc = remember { Animatable(progress ?: 0f) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val motion = LocalOptions.current.motion && visible && lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    var valid by remember { mutableStateOf(progress != null) }
    // A new reading cancels just the previous arc interpolation. No repeating clock.
    LaunchedEffect(progress, motion) {
        val transition = valid && motion
        valid = progress != null
        if (progress != null) {
            if (transition && abs(progress - arc.value) > .0005f) {
                arc.animateTo(progress, tween(160, easing = LinearOutSlowInEasing))
            } else arc.snapTo(progress)
        }
    }
    val flower = Facet.GENERAL.polygon.toShape()

    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val diameter = minOf(maxWidth, maxDiameter)
        Box(Modifier.width(diameter).height(diameter * 0.88f).testTag("current_reading")
            .clearAndSetSemantics {
                contentDescription = if (rate == null) unavailable else "$number hertz"
            }) {
            val start = 138f
            val sweep = 264f
            val track = lerp(colors.surfaceContainerHigh, colors.primary, .12f)
            val ticks = remember(availableRates, max) {
                availableRates.filter { it > 0 && it <= max }.map { fraction(it) }.sorted()
            }
            Box(Modifier.fillMaxSize().drawWithCache {
                val width = size.width
                val radius = width * .418f
                val center = Offset(width * .5f, width * .475f)
                val inset = center - Offset(radius, radius)
                val bounds = Size(radius * 2f, radius * 2f)
                val stroke = Stroke(width = width * .066f, cap = StrokeCap.Round)
                val mark = 2.dp.toPx().coerceAtMost(width * .011f)
                val tip = (width * .11f).coerceAtLeast(18.dp.toPx()).coerceAtMost(width * .135f)
                val outline = flower.createOutline(Size(tip, tip), layoutDirection, this)
                fun radial(at: Float, distance: Float): Offset {
                    val radians = Math.toRadians((start + sweep * at).toDouble())
                    return Offset(cos(radians).toFloat() * distance, sin(radians).toFloat() * distance)
                }
                // Coalesce sub-pixel neighbours such as 119.99 and 120 only on the dial.
                val stops = buildList<Pair<Offset, Offset>> {
                    for (at in ticks.asReversed()) {
                        val outer = center + radial(at, width * .37f)
                        if (isEmpty() || (last().second - outer).getDistance() > mark * 1.65f) {
                            add(center + radial(at, width * .346f) to outer)
                        }
                    }
                }
                val tickColor = colors.onSurfaceVariant.copy(alpha = .8f)
                onDrawBehind {
                    val value = if (progress == null) 0f else arc.value
                    val rest = if (progress == null) 0f else value + .056f
                    if (rest < 1f) drawArc(track, start + sweep * rest, sweep * (1f - rest),
                        false, inset, bounds, style = stroke)
                    if (value > 0f) drawArc(colors.primary, start, sweep * value, false, inset, bounds, style = stroke)
                    stops.forEach { (a, b) -> drawLine(tickColor, a, b, mark, StrokeCap.Round) }
                    if (progress != null) {
                        val end = center + radial(value, radius)
                        rotate(value * 108f, pivot = end) {
                            translate(end.x - tip / 2f, end.y - tip / 2f) {
                                drawOutline(outline, colors.primary)
                            }
                        }
                        drawCircle(colors.onPrimary, tip * .155f, end)
                    }
                }
            })
            Column(Modifier.align(Alignment.Center).offset(y = diameter * .033f)
                .width(diameter * .655f), horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText(number, Modifier.fillMaxWidth().height(diameter * .35f).wrapContentHeight(),
                    style = style.displayLarge.copy(color = colors.onSurface, textAlign = TextAlign.Center,
                        lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified),
                    maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(10.sp, 108.sp, 1.sp))
                BasicText("Hz", Modifier.width(diameter * .31f).height(diameter * .12f).wrapContentHeight(),
                    style = style.titleLarge.copy(color = colors.primary, textAlign = TextAlign.Center,
                        lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified), maxLines = 1,
                    autoSize = TextAutoSize.StepBased(10.sp, 26.sp, 1.sp))
            }
        }
    }
}
