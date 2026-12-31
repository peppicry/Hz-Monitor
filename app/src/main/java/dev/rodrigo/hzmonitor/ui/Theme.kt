@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package dev.rodrigo.hzmonitor.ui

import android.app.Activity
import android.content.Context
import android.annotation.SuppressLint
import android.content.res.Resources
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.settings.*

private val LightColors = lightColorScheme(
    primary = Color(0xFFB62645), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDADF), onPrimaryContainer = Color(0xFF6F1429),
    secondary = Color(0xFF76565D), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDADF), onSecondaryContainer = Color(0xFF2D151D),
    tertiary = Color(0xFF775930), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDEAB), onTertiaryContainer = Color(0xFF2A1800),
    background = Color(0xFFFFFAFA), onBackground = Color(0xFF25191D),
    surface = Color(0xFFFFFAFA), onSurface = Color(0xFF25191D),
    surfaceVariant = Color(0xFFF4DFE3), onSurfaceVariant = Color(0xFF584248),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF9F2F3),
    surfaceContainer = Color(0xFFF6EEF0), surfaceContainerHigh = Color(0xFFF5E4E8),
    surfaceContainerHighest = Color(0xFFF0DEE3), surfaceBright = Color(0xFFFFFAFA),
    surfaceDim = Color(0xFFE8D6DC), outline = Color(0xFF8B7078), outlineVariant = Color(0xFFDBC0C7),
    inverseSurface = Color(0xFF3B2D32), inverseOnSurface = Color(0xFFFFECF1), inversePrimary = Color(0xFFFFB1BE),
)
// All roles keep sp metrics and the platform font resolver, including its weight adjustment.
private val BaseTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontSize = 88.sp, lineHeight = 94.sp,
            letterSpacing = (-1.6).sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-.45).sp, lineHeight = 36.sp),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-.3).sp, lineHeight = 31.sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-.2).sp, lineHeight = 28.sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp, lineHeight = 22.sp),
        titleSmall = titleSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp, lineHeight = 20.sp),
        bodyLarge = bodyLarge.copy(fontWeight = FontWeight.Normal, letterSpacing = 0.sp, lineHeight = 23.sp),
        bodyMedium = bodyMedium.copy(fontWeight = FontWeight.Normal, letterSpacing = .05.sp, lineHeight = 20.sp),
        bodySmall = bodySmall.copy(fontWeight = FontWeight.Normal, letterSpacing = .1.sp, lineHeight = 17.sp),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.sp, lineHeight = 20.sp),
        labelMedium = labelMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = .05.sp,
            fontSize = 13.sp, lineHeight = 18.sp),
        labelSmall = labelSmall.copy(fontWeight = FontWeight.Medium, letterSpacing = .1.sp, lineHeight = 16.sp),
    )
}

// Derived from the active typography so Manrope and the system family share the same scale.
internal val Typography.screenTitle get() = headlineSmall.copy(fontWeight = FontWeight.Bold)
internal val Typography.readout get() = bodyMedium.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
internal val Typography.rateLabel get() = bodyLarge.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
internal val Typography.statCaption get() = labelMedium.copy(fontWeight = FontWeight.Normal)
internal fun Typography.statValue(compact: Boolean) = headlineSmall.copy(
    fontWeight = FontWeight.Bold, fontSize = if (compact) 20.sp else 26.sp,
    lineHeight = 32.sp, fontFeatureSettings = "tnum",
)

// The bundled variable font defaults to 200. Match each requested weight to its wght axis.
@OptIn(ExperimentalTextApi::class)
private fun manrope(weight: FontWeight) = Font(
    R.font.manrope_variable,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

internal val ManropeFamily = FontFamily(
    manrope(FontWeight.Normal), manrope(FontWeight.Medium),
    manrope(FontWeight.SemiBold), manrope(FontWeight.Bold), manrope(FontWeight.ExtraBold),
)
private fun Typography.withFontFamily(family: FontFamily): Typography = copy(
    displayLarge = displayLarge.copy(fontFamily = family),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    headlineLarge = headlineLarge.copy(fontFamily = family),
    headlineMedium = headlineMedium.copy(fontFamily = family),
    headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family),
)
private val ManropeTypography = BaseTypography.withFontFamily(ManropeFamily)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFAEBB), onPrimary = Color(0xFF650D27),
    primaryContainer = Color(0xFF84263A), onPrimaryContainer = Color(0xFFFFDADF),
    secondary = Color(0xFFE6BDC7), onSecondary = Color(0xFF432931),
    secondaryContainer = Color(0xFF5D3F49), onSecondaryContainer = Color(0xFFFFDADF),
    tertiary = Color(0xFFE7C18D), onTertiary = Color(0xFF422C09),
    tertiaryContainer = Color(0xFF5D421D), onTertiaryContainer = Color(0xFFFFDEAB),
    background = Color(0xFF000000), onBackground = Color(0xFFF3DDE3),
    surface = Color(0xFF000000), onSurface = Color(0xFFF3DDE3),
    surfaceVariant = Color(0xFF584248), onSurfaceVariant = Color(0xFFDFC2CA),
    surfaceContainerLowest = Color(0xFF0E0D0E), surfaceContainerLow = Color(0xFF161416),
    surfaceContainer = Color(0xFF1E1B1E), surfaceContainerHigh = Color(0xFF282427),
    surfaceContainerHighest = Color(0xFF393337), surfaceBright = Color(0xFF3F353A),
    surfaceDim = Color(0xFF000000), outline = Color(0xFFA98A95), outlineVariant = Color(0xFF59434C),
    inverseSurface = Color(0xFFF3DDE3), inverseOnSurface = Color(0xFF3B2D32), inversePrimary = Color(0xFFB33045),
)

@Composable
internal fun usesDarkTheme(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK, ThemeMode.AMOLED -> true
}

private val HzShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

// Resolve the actual framework colors. A missing palette only affects this choice.
@SuppressLint("NewApi")
internal fun systemPalette(context: Context, dark: Boolean): ColorScheme? = try {
    if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
} catch (_: Resources.NotFoundException) {
    null
} catch (_: LinkageError) {
    null
}

internal fun paletteColorScheme(context: Context, palette: ColorPalette, dark: Boolean): ColorScheme {
    val dynamic = if (palette == ColorPalette.DYNAMIC) systemPalette(context, dark) else null
    val scheme = dynamic ?: namedPaletteColors(palette, dark) ?: if (dark) DarkColors else LightColors
    return if (dark) scheme.copy(background = Color.Black, surface = Color.Black) else scheme
}

@Composable
internal fun rememberPaletteColors(palette: ColorPalette, dark: Boolean): ColorScheme {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration, palette, dark) { paletteColorScheme(context, palette, dark) }
}

@Composable
fun HzTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = usesDarkTheme(settings.theme)
    val context = LocalContext.current
    val base = rememberPaletteColors(settings.palette, dark)
    val black = settings.theme == ThemeMode.AMOLED || settings.theme == ThemeMode.SYSTEM && dark
    val colors = remember(base, dark, black) {
        val tinted = expressiveScheme(base)
        when {
            black -> tinted.copy(background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black)
            dark -> {
                val bg = androidx.compose.ui.graphics.lerp(Color.Black, base.surfaceContainerHigh, .43f)
                tinted.copy(background = bg, surface = bg)
            }
            else -> tinted
        }
    }
    val motion = settings.motion && android.animation.ValueAnimator.areAnimatorsEnabled()
    val scheme = remember(motion) { if (motion) MotionScheme.expressive() else Instant }
    val options = remember(motion, settings.haptics, black) { UiOptions(motion, settings.haptics, black) }
    val view = LocalView.current
    SideEffect {
        (context as? Activity)?.window?.let {
            WindowCompat.getInsetsController(it, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val typography = if (settings.appFont == AppFont.MANROPE) ManropeTypography else BaseTypography
    CompositionLocalProvider(LocalOptions provides options) {
        MaterialExpressiveTheme(colorScheme = colors, typography = typography, shapes = HzShapes,
            motionScheme = scheme, content = content)
    }
}

// Material sheets have a separate window. Match its system icons to the app theme.
@Composable
internal fun SheetSystemBars() {
    val view = LocalView.current
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    LaunchedEffect(view, light) {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
}
