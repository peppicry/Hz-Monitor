package dev.rodrigo.hzmonitor.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import dev.rodrigo.hzmonitor.settings.ColorPalette

private data class PaletteAccent(val light: Color, val dark: Color, val onDark: Color)

// Shared by the app theme and the selectable samples: the sample is the applied palette.
private val paletteSchemes: Map<ColorPalette, Pair<ColorScheme, ColorScheme>> = mapOf(
    ColorPalette.BLUE to PaletteAccent(Color(0xFF285EA8), Color(0xFFABC7FF), Color(0xFF062F65)),
    ColorPalette.VIOLET to PaletteAccent(Color(0xFF7150A4), Color(0xFFD2BBFF), Color(0xFF3D226D)),
    ColorPalette.GREEN to PaletteAccent(Color(0xFF206A50), Color(0xFF9CD8B6), Color(0xFF003825)),
    ColorPalette.GRAPHITE to PaletteAccent(Color(0xFF565D66), Color(0xFFC2C7CE), Color(0xFF293039)),
).mapValues { (_, accent) -> lightPalette(accent) to darkPalette(accent) }

internal fun namedPaletteColors(palette: ColorPalette, dark: Boolean): ColorScheme? =
    paletteSchemes[palette]?.let { if (dark) it.second else it.first }

private fun lightPalette(accent: PaletteAccent): ColorScheme {
    fun tint(amount: Float) = lerp(Color.White, accent.light, amount)
    val text = lerp(Color.Black, accent.light, 0.18f)
    val secondary = lerp(Color(0xFF555555), accent.light, 0.28f)
    return lightColorScheme(
        primary = accent.light, onPrimary = Color.White,
        primaryContainer = tint(0.16f), onPrimaryContainer = lerp(Color.Black, accent.light, 0.35f),
        secondary = secondary, onSecondary = Color.White,
        secondaryContainer = tint(0.11f), onSecondaryContainer = text,
        tertiary = secondary, onTertiary = Color.White,
        tertiaryContainer = tint(0.14f), onTertiaryContainer = text,
        background = tint(0.02f), onBackground = text,
        surface = tint(0.02f), onSurface = text,
        surfaceVariant = tint(0.15f), onSurfaceVariant = lerp(Color(0xFF4D4D4D), accent.light, 0.16f),
        surfaceContainerLowest = Color.White, surfaceContainerLow = tint(0.055f),
        surfaceContainer = tint(0.08f), surfaceContainerHigh = tint(0.11f),
        surfaceContainerHighest = tint(0.14f), surfaceBright = tint(0.02f),
        surfaceDim = tint(0.19f), outline = lerp(Color(0xFF737373), accent.light, 0.14f),
        outlineVariant = tint(0.25f), surfaceTint = accent.light,
        inverseSurface = lerp(Color(0xFF333333), accent.light, 0.18f),
        inverseOnSurface = tint(0.02f), inversePrimary = accent.dark,
    )
}

private fun darkPalette(accent: PaletteAccent): ColorScheme {
    fun surface(neutral: Long, amount: Float) = lerp(Color(neutral), accent.light, amount)
    val text = lerp(Color.White, accent.dark, 0.12f)
    val secondary = lerp(Color(0xFFC7C7C7), accent.dark, 0.25f)
    val container = surface(0xFF353535, 0.22f)
    return darkColorScheme(
        primary = accent.dark, onPrimary = accent.onDark,
        primaryContainer = surface(0xFF1D1D1D, 0.72f), onPrimaryContainer = lerp(Color.White, accent.dark, 0.5f),
        secondary = secondary, onSecondary = Color(0xFF202020),
        secondaryContainer = container, onSecondaryContainer = text,
        tertiary = secondary, onTertiary = Color(0xFF202020),
        tertiaryContainer = container, onTertiaryContainer = text,
        background = surface(0xFF131313, 0.035f), onBackground = text,
        surface = surface(0xFF131313, 0.035f), onSurface = text,
        surfaceVariant = surface(0xFF444444, 0.12f), onSurfaceVariant = lerp(Color(0xFFC8C8C8), accent.dark, 0.18f),
        surfaceContainerLowest = surface(0xFF0D0D0D, 0.025f), surfaceContainerLow = surface(0xFF1C1C1C, 0.065f),
        surfaceContainer = surface(0xFF222222, 0.08f), surfaceContainerHigh = surface(0xFF2B2B2B, 0.10f),
        surfaceContainerHighest = surface(0xFF363636, 0.12f), surfaceBright = surface(0xFF3B3B3B, 0.12f),
        surfaceDim = surface(0xFF131313, 0.035f), outline = lerp(Color(0xFF989898), accent.dark, 0.18f),
        outlineVariant = surface(0xFF454545, 0.14f), surfaceTint = accent.dark,
        inverseSurface = lerp(Color.White, accent.light, 0.08f),
        inverseOnSurface = Color(0xFF252525), inversePrimary = accent.light,
    )
}
