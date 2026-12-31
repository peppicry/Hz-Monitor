// Adapted for Hz Monitor from peppicry/Spectra (7eacff5), Apache-2.0.
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package dev.rodrigo.hzmonitor.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

internal val cs: ColorScheme @Composable get() = MaterialTheme.colorScheme
internal data class UiOptions(val motion: Boolean = true, val haptics: Boolean = true, val amoled: Boolean = false)
internal val LocalOptions = compositionLocalOf { UiOptions() }

@Composable
internal fun feedback(): () -> Unit {
    val view = LocalView.current
    val enabled = LocalOptions.current.haptics
    return remember(view, enabled) {
        { if (enabled) view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
            Unit
        }
    }
}

internal val detailStyle @Composable get() = MaterialTheme.typography.bodySmall

internal fun ink(bg: Color) = if (bg.luminance() > .179f) Color.Black else Color.White
internal fun legible(color: Color, surface: Color, target: Float = 4.6f): Color {
    var c = color
    val y = surface.luminance()
    val foreground = if (y > .179f) Color.Black else Color.White
    repeat(24) {
        val x = c.luminance()
        if ((maxOf(x, y) + .05f) / (minOf(x, y) + .05f) >= target) return c
        c = lerp(c, foreground, .1f)
    }
    return foreground
}

internal object Instant : MotionScheme {
    override fun <T> defaultSpatialSpec() = snap<T>()
    override fun <T> fastSpatialSpec() = snap<T>()
    override fun <T> slowSpatialSpec() = snap<T>()
    override fun <T> defaultEffectsSpec() = snap<T>()
    override fun <T> fastEffectsSpec() = snap<T>()
    override fun <T> slowEffectsSpec() = snap<T>()
}

// Tint surfaces very lightly. Leave the background (including pure black) alone.
internal fun expressiveScheme(base: ColorScheme): ColorScheme {
    val low = lerp(base.surfaceContainer,base.primary,.035f)
    val high = lerp(base.surfaceContainerHigh,base.primary,.05f)
    val primary = legible(base.primary,high)
    return base.copy(surfaceContainer=low,surfaceContainerHigh=high,
        surface=lerp(base.surface,primary,.02f),primary=primary,onPrimary=ink(primary),
        onSurfaceVariant=legible(base.onSurfaceVariant,high),outline=legible(base.outline,high,3f))
}

// Rotate a single accent around the color wheel without changing the saved palette.
internal enum class Facet(val offset: Float) {
    PALETTE(0f), GENERAL(104f), ACCESS(60f), DISPLAY(183f), STATUS(236f),
    MONITOR(131f), UPDATES(-48f), PROFILES(277f), ABOUT(30f);

    // The mapping between the two outlines is immutable. Reuse it across
    // destinations and list items, keeping the drawing path local to each icon.
    val morph by lazy { Morph(MaterialShapes.Circle, polygon) }
}

internal data class Tones(val surface: Color, val text: Color, val detail: Color, val accent: Color)

internal fun facetColors(seed: Color, dark: Boolean, facet: Facet): Tones {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seed.toArgb(), hsl)
    val hue = ((if (hsl[1] < .05f) 78f else hsl[0]) + facet.offset + 360f) % 360f
    val chroma = .38f + .18f * hsl[1]
    val surface = Color.hsl(hue, chroma, if (dark) .185f else .895f)
    val text = Color.hsl(hue, .65f, if (dark) .94f else .115f)
    val accent = legible(Color.hsl(hue, .86f, if (dark) .78f else .29f), surface)
    return Tones(surface, legible(text, surface), legible(lerp(text, surface, .23f), surface), accent)
}

@Composable
internal fun tones(facet: Facet): Tones {
    val seed = cs.primary
    val dark = cs.background.luminance() < .18f
    return remember(seed,dark,facet) { facetColors(seed,dark,facet) }
}

internal val Facet.polygon get() = when (this) {
    Facet.PALETTE -> MaterialShapes.Flower
    Facet.GENERAL -> MaterialShapes.Cookie9Sided
    Facet.ACCESS -> MaterialShapes.Gem
    Facet.DISPLAY -> MaterialShapes.SoftBurst
    Facet.STATUS -> MaterialShapes.Clover4Leaf
    Facet.MONITOR -> MaterialShapes.Cookie6Sided
    Facet.UPDATES -> MaterialShapes.Sunny
    Facet.PROFILES -> MaterialShapes.PuffyDiamond
    Facet.ABOUT -> MaterialShapes.Triangle
}

@Composable
internal fun Modifier.pressMotion(source: MutableInteractionSource): Modifier {
    if (!LocalOptions.current.motion) return this
    val down by source.collectIsPressedAsState()
    val scale = animateFloatAsState(if (down) .975f else 1f,
        MaterialTheme.motionScheme.fastSpatialSpec(),label="press")
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

// MaterialShapes coordinates are normalized. Interpolate only the background,
// keeping the icon and the touch target still. No clock runs at rest.
@Composable
internal fun Modifier.facetBackground(facet: Facet, color: Color, formed: Boolean = true): Modifier {
    val polygon = remember(facet) { facet.polygon }
    if (!LocalOptions.current.motion) {
        val shape = polygon.toShape()
        return background(color, if (formed) shape else CircleShape)
    }
    val morph = facet.morph
    val progress = animateFloatAsState(if (formed) 1f else 0f,
        MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "facet")
    val matrix = remember { android.graphics.Matrix() }
    val path = remember { android.graphics.Path() }
    val outline = remember { path.asComposePath() }
    return drawWithCache {
        matrix.setScale(size.width, size.height)
        morph.toPath(progress.value.coerceIn(0f,1f), path)
        path.transform(matrix)
        onDrawBehind { drawPath(outline,color) }
    }
}

@Composable
internal fun actionShape(first: Boolean, stacked: Boolean = false) =
    if (stacked) CircleShape
    else if (first) RoundedCornerShape(50,16,16,50) else RoundedCornerShape(16,50,50,16)

@Composable
internal fun expansionAngle(open: Boolean): Float {
    val angle = if (open) 180f else 0f
    if (!LocalOptions.current.motion) return angle
    return animateFloatAsState(angle,MaterialTheme.motionScheme.fastSpatialSpec(),label="disclosure").value
}

@Composable
internal fun LoadingBar() {
    when {
        LocalOptions.current.motion -> LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        else -> Box(Modifier.fillMaxWidth().height(4.dp).progressSemantics().background(cs.primary,CircleShape))
    }
}

@Composable
internal fun MessageHost(state: SnackbarHostState) {
    SnackbarHost(state) { data ->
        Snackbar(data, shape = MaterialTheme.shapes.large,
            containerColor=cs.inverseSurface,contentColor=cs.inverseOnSurface, actionColor=cs.inversePrimary)
    }
}

@Composable
internal fun BoxScope.CornerMark(
    facet: Facet,
    color: Color,
    wide: Boolean = false,
    compact: Boolean = false,
) {
    val shape = facet.polygon.toShape()
    val diameter = when {
        compact -> 80.dp
        wide -> 128.dp
        else -> 112.dp
    }
    Box(Modifier.matchParentSize(), contentAlignment = Alignment.BottomEnd) {
        Box(Modifier.offset(if (compact) 24.dp else 30.dp, if (compact) 25.dp else 32.dp)
            .requiredSize(diameter)
            .background(color.copy(alpha = if (compact) .078f else .115f), shape))
    }
}

@Composable
internal fun FacetTitle(title: String, facet: Facet, icon: Int, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ToneMark(icon, facet, 42)
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    }
}
