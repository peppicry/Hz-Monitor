package dev.rodrigo.hzmonitor.notification

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.util.LruCache
import androidx.annotation.DrawableRes
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.settings.StatusBarFont
import dev.rodrigo.hzmonitor.util.RateFormat

/** Reviewed rates stay prebuilt; unsupported integer rates are rendered only when needed. */
object StatusBarIcons {
    private val dynamicIcons = LruCache<Int, Icon>(16)

    private val current = intArrayOf(R.drawable.ic_hz_10, R.drawable.ic_hz_24, R.drawable.ic_hz_30,
        R.drawable.ic_hz_48, R.drawable.ic_hz_60, R.drawable.ic_hz_80, R.drawable.ic_hz_120)
    private val racingSans = intArrayOf(R.drawable.ic_hz_racing_sans_10, R.drawable.ic_hz_racing_sans_24,
        R.drawable.ic_hz_racing_sans_30, R.drawable.ic_hz_racing_sans_48, R.drawable.ic_hz_racing_sans_60,
        R.drawable.ic_hz_racing_sans_80, R.drawable.ic_hz_racing_sans_120)
    private val kalamBold = intArrayOf(R.drawable.ic_hz_kalam_bold_10, R.drawable.ic_hz_kalam_bold_24,
        R.drawable.ic_hz_kalam_bold_30, R.drawable.ic_hz_kalam_bold_48, R.drawable.ic_hz_kalam_bold_60,
        R.drawable.ic_hz_kalam_bold_80, R.drawable.ic_hz_kalam_bold_120)
    private val bangers = intArrayOf(R.drawable.ic_hz_bangers_10, R.drawable.ic_hz_bangers_24,
        R.drawable.ic_hz_bangers_30, R.drawable.ic_hz_bangers_48, R.drawable.ic_hz_bangers_60,
        R.drawable.ic_hz_bangers_80, R.drawable.ic_hz_bangers_120)

    @DrawableRes
    fun resourceFor(rate: Float?, font: StatusBarFont): Int {
        val index = when (RateFormat.iconRate(rate)) {
            10 -> 0; 24 -> 1; 30 -> 2; 48 -> 3; 60 -> 4; 80 -> 5; 120 -> 6
            else -> return R.drawable.ic_hz_generic
        }
        return when (font) {
            StatusBarFont.CURRENT -> current[index]
            StatusBarFont.RACING_SANS -> racingSans[index]
            StatusBarFont.KALAM_BOLD -> kalamBold[index]
            StatusBarFont.BANGERS -> bangers[index]
            StatusBarFont.ANTON -> R.drawable.ic_hz_generic
        }
    }
    /**
     * Keep the reviewed vectors for existing fonts/rates. Anton and any other
     * positive integer rate are rendered in memory with the selected typeface.
     * Fractional/invalid rates continue using the generic Hz resource.
     */
    fun runtimeFallback(context: Context, rate: Float?, font: StatusBarFont): Icon? {
        val value = RateFormat.number(rate).toIntOrNull()?.takeIf { it in 1..999 } ?: return null
        if (font != StatusBarFont.ANTON && RateFormat.iconRate(rate) != null) return null
        val cacheKey = font.ordinal * 1000 + value
        synchronized(dynamicIcons) { dynamicIcons.get(cacheKey) }?.let { return it }
        val icon = renderNumber(context, value, font)
        synchronized(dynamicIcons) { dynamicIcons.put(cacheKey, icon) }
        return icon
    }

    private fun renderNumber(context: Context, value: Int, font: StatusBarFont): Icon {
        val label = value.toString()
        val size = 64
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = runtimeTypeface(context, font)
            textSize = 48f
        }
        val maxWidth = 56f
        val measured = paint.measureText(label)
        if (measured > maxWidth) {
            // Keep the reviewed one/two-digit rendering; never shrink three
            // digits vertically just to fit the fixed status-bar icon width.
            if (label.length == 3) paint.textScaleX = maxWidth / measured
            else paint.textSize *= maxWidth / measured
        }
        val metrics = paint.fontMetrics
        canvas.drawText(label, size / 2f,
            size / 2f - (metrics.ascent + metrics.descent) / 2f, paint)
        return Icon.createWithBitmap(bitmap)
    }

    private fun runtimeTypeface(context: Context, font: StatusBarFont): Typeface = when (font) {
        StatusBarFont.CURRENT -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
        StatusBarFont.RACING_SANS -> context.resources.getFont(R.font.racing_sans_one_regular)
        StatusBarFont.KALAM_BOLD -> context.resources.getFont(R.font.kalam_bold)
        StatusBarFont.BANGERS -> context.resources.getFont(R.font.bangers_regular)
        StatusBarFont.ANTON -> context.resources.getFont(R.font.anton_regular)
    }

}
