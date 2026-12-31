package dev.rodrigo.hzmonitor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.settings.ColorPalette
import dev.rodrigo.hzmonitor.settings.ThemeMode

@Composable
fun PalettePicker(palette: ColorPalette, theme: ThemeMode, onSelect: (ColorPalette) -> Unit) {
    val dark = usesDarkTheme(theme)
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val dynamic = remember(context, config, dark) { systemPalette(context, dark) }
    val dynamicAvailable = dynamic != null
    val selected = if (palette == ColorPalette.DYNAMIC && !dynamicAvailable) ColorPalette.ORIGINAL else palette
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val minimumWidth = 60.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val columns = when {
            maxWidth >= minimumWidth * 5 + 16.dp -> 5
            maxWidth >= minimumWidth * 3 + 8.dp -> 3
            maxWidth >= minimumWidth * 2 + 4.dp -> 2
            else -> 1
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ColorPalette.entries.filter { it != ColorPalette.DYNAMIC }.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { choice ->
                        PaletteOption(choice, rememberPaletteColors(choice, dark), choice == selected,
                            { onSelect(choice) }, Modifier.weight(1f))
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            SystemPaletteOption(dynamic ?: MaterialTheme.colorScheme,
                selected == ColorPalette.DYNAMIC, dynamicAvailable) { onSelect(ColorPalette.DYNAMIC) }
        }
    }
}

@Composable
private fun PaletteOption(palette: ColorPalette, sample: ColorScheme, selected: Boolean,
                          onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val pulse = feedback()
    val scale = animateFloatAsState(if (selected) 1.09f else 1f,
        if (LocalOptions.current.motion) tween(150) else snap(), label = "swatch")
    Column(modifier.testTag("palette_${palette.name}")
        .selectable(selected = selected, role = Role.RadioButton, onClick = { pulse(); onClick() })
        .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(52.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value }.clearAndSetSemantics {}
            .then(if (selected) Modifier.border(2.dp, colors.primary, CircleShape) else Modifier)
            .padding(5.dp).facetBackground(Facet.PALETTE, sample.primary, selected), contentAlignment = Alignment.Center) {
            if (selected) {
                HzIcon(R.drawable.sym_check, Modifier.size(22.dp), sample.onPrimary)
            }
        }
        Text(stringResource(palette.labelRes), style = MaterialTheme.typography.labelMedium, color = colors.onSurface,
            textAlign = TextAlign.Center)
    }
}

@Composable
private fun SystemPaletteOption(sample: ColorScheme, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val pulse = feedback()
    Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().testTag("palette_DYNAMIC")
            .alpha(if (enabled) 1f else 0.45f)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = { pulse(); onClick() })
            .heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Canvas(Modifier.size(32.dp).clearAndSetSemantics {}) {
                listOf(sample.primary, sample.secondary, sample.tertiary, sample.primaryContainer)
                    .forEachIndexed { index, color -> drawArc(color, index * 90f, 90f, useCenter = true) }
            }
            Text(if (enabled) stringResource(ColorPalette.DYNAMIC.labelRes) else stringResource(R.string.dynamic_unavailable),
                Modifier.weight(1f), style = if (selected) MaterialTheme.typography.readout else MaterialTheme.typography.bodyMedium,
                color = colors.onSurface)
            RadioButton(selected = selected, onClick = null, enabled = enabled)
        }
    }
}
