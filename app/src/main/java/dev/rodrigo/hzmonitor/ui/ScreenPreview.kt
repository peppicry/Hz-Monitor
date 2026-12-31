@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.rodrigo.hzmonitor.ui

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.screen.*

@Composable
internal fun ScreenPreview(current: ScreenSnapshot?, request: ScreenRequest?, connected: Boolean) {
    val proposed = request?.projection(current.takeIf { connected })
    val actual = current?.let { ScreenScale(it.size, it.density) }
    val facet = Facet.PROFILES
    val tone = tones(facet)
    val motion = MaterialTheme.motionScheme
    val pulse = feedback()
    var expanded by rememberSaveable { mutableStateOf(true) }
    val angle = expansionAngle(expanded)
    val caption = stringResource(R.string.scr_preview)
    val state = stringResource(if (expanded) R.string.expanded else R.string.collapsed)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(tone.surface)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("screen_preview")
            .semantics { stateDescription = state }.clickable(role = Role.Button) { pulse(); expanded = !expanded }
            .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToneMark(R.drawable.ex_visibility, facet, 36)
            Text(caption, Modifier.weight(1f), color = tone.text, style = MaterialTheme.typography.titleMedium)
            HzIcon(R.drawable.sym_expand_more, Modifier.graphicsLayer { rotationZ = angle }, tone.accent)
        }
        AnimatedVisibility(expanded,
            enter = expandVertically(motion.fastSpatialSpec(), expandFrom = Alignment.Top) + fadeIn(motion.fastEffectsSpec()),
            exit = shrinkVertically(motion.fastSpatialSpec(), shrinkTowards = Alignment.Top) + fadeOut(motion.fastEffectsSpec())) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (proposed != null) {
                    val currentLabel = stringResource(if (connected) R.string.scr_now else R.string.last_reading)
                    val proposedLabel = stringResource(R.string.scr_proposed)
                    val short = stringResource(R.string.scr_small)
                    // Fit both to one width. Only extremely tall custom sizes need a crop.
                    val tallest = maxOf(proposed.heightDp / proposed.widthDp,
                        actual?.let { it.heightDp / it.widthDp } ?: 0f)
                    val viewport = (224.dp / tallest).coerceIn(76.dp, 112.dp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (actual != null) MiniScreen(actual, currentLabel, tone, false, viewport, Modifier.weight(1f))
                        MiniScreen(proposed, proposedLabel, tone, true, viewport, Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(tone.accent.copy(.08f)).padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(short, Modifier.weight(1f), color = tone.detail, style = detailStyle)
                        Text("≈ ${proposed.smallestDp} dp", Modifier.testTag("screen_smallest"),
                            style = MaterialTheme.typography.readout, color = tone.text)
                    }
                } else {
                    Text(stringResource(if (request == null) R.string.check_values else R.string.scr_incomplete),
                        style = MaterialTheme.typography.bodyMedium, color = tone.detail)
                }
            }
        }
        if (!expanded && request != null) {
            Text(requestLabel(request), Modifier.padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
                color = tone.detail, style = MaterialTheme.typography.readout)
        }
    }
}

@Composable
private fun MiniScreen(
    metrics: ScreenScale, title: String, tone: Tones, proposed: Boolean, viewport: Dp, modifier: Modifier,
) {
    val surface = cs.surface
    val mark = cs.onSurface
    val primary = cs.primary
    val tiles = listOf(Facet.DISPLAY, Facet.STATUS, Facet.ACCESS, Facet.GENERAL).map { tones(it) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge,
            color = if (proposed) tone.accent else tone.detail, textAlign = TextAlign.Center)
        // The same viewport width is used on both sides. A tall screen shows a
        // cropped top section instead of shrinking the controls to fit its height.
        BoxWithConstraints(Modifier.widthIn(max = viewport).fillMaxWidth()) {
            val height = (maxWidth * (metrics.heightDp / metrics.widthDp)).coerceAtMost(224.dp)
            Canvas(Modifier.fillMaxWidth().height(height).testTag(if (proposed) "mini_proposed" else "mini_current")
                .clip(RoundedCornerShape(16.dp)).background(surface)) {
                val factor = metrics.dpScale(size.width)
                val width = metrics.widthDp
                val heightDp = metrics.heightDp
                // Coordinates below are logical dp inside the simulated display.
                // No changes to the LocalDensity, WindowManager or Android resources.
                scale(factor, pivot = Offset.Zero) {
                    clipRect(0f, 0f, width, heightDp) {
                        fun tile(x: Float, y: Float, w: Float, h: Float, radius: Float, color: Color) {
                            if (w > 0 && h > 0) drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(radius))
                        }
                        fun line(x: Float, y: Float, w: Float, h: Float, color: Color) =
                            tile(x, y, w, h, h / 2, color)
                        line(24f, 18f, 44f, 10f, mark)
                        line(width - 54f, 18f, 28f, 10f, mark)
                        drawCircle(mark, 5f, Offset(width - 65f, 23f))
                        line(22f, 65f, 135f, 20f, mark)
                        drawCircle(primary, 20f, Offset(width - 44f, 74f))
                        tile(16f, 117f, width - 32f, 140f, 32f, tiles[0].surface)
                        drawArc(tiles[0].accent, 135f, 235f, false, Offset(42f, 150f), Size(74f, 74f),
                            style = Stroke(12f, cap = StrokeCap.Round))
                        drawCircle(tiles[0].accent, 9f, Offset(79f, 186f))
                        line(145f, 161f, minOf(126f, width - 174f), 18f, tiles[0].text)
                        line(145f, 195f, minOf(80f, width - 178f), 10f, tiles[0].detail)
                        val columns = ((width - 32f) / 80f).toInt().coerceIn(1, 8)
                        repeat(columns) { i ->
                            val x = 16f + (i + .5f) * (width - 32f) / columns
                            val tint = tiles[(i + 1) % tiles.size].accent
                            tile(x - 29f, 290f, 58f, 58f, if (i % 2 == 0) 28f else 17f, tint)
                            drawCircle(ink(tint), 10f, Offset(x, 319f))
                            line(x - 23f, 363f, 46f, 8f, mark.copy(.60f))
                        }
                        val rows = ((heightDp - 496f) / 96f).toInt().coerceIn(0, 5)
                        repeat(rows) { i ->
                            val y = 405f + i * 96f
                            val colors = tiles[(i + 1) % tiles.size]
                            tile(16f, y, width - 32f, 86f, 26f, colors.surface)
                            drawCircle(colors.accent, 20f, Offset(56f, y + 43f))
                            line(92f, y + 27f, minOf(142f - i * 9f, width - 190f), 12f, colors.text)
                            line(92f, y + 51f, minOf(86f, width - 188f), 8f, colors.detail)
                            line(width - 92f, y + 27f, 52f, 32f, colors.accent)
                            drawCircle(ink(colors.accent), 10f, Offset(width - 56f, y + 43f))
                        }
                        if (heightDp > 490f && width > 194f) {
                            line(width / 2f - 88f, heightDp - 92f, 176f, 60f, primary)
                            repeat(3) { drawCircle(ink(primary), 10f, Offset(width / 2 + (it - 1) * 50f, heightDp - 62f)) }
                        }
                        line(width / 2 - 46f, heightDp - 13f, 92f, 6f, mark)
                    }
                }
            }
        }
        Text("${metrics.size.label} px\n${metrics.density} dpi", style = MaterialTheme.typography.readout,
            textAlign = TextAlign.Center, color = tone.text)
    }
}
