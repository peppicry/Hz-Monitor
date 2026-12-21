package dev.rodrigo.hzmonitor

import android.app.Notification
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Icon
import android.view.Display
import androidx.test.platform.app.InstrumentationRegistry
import dev.rodrigo.hzmonitor.model.DisplayModeInfo
import dev.rodrigo.hzmonitor.model.DisplaySnapshot
import dev.rodrigo.hzmonitor.notification.MonitorNotification
import dev.rodrigo.hzmonitor.notification.StatusBarIcons
import dev.rodrigo.hzmonitor.settings.*
import dev.rodrigo.hzmonitor.util.DiagnosticLog
import org.junit.Assert.*
import org.junit.Test

class StatusBarFontTest {
    @Test fun fontChoiceDefaultsSafelyAndSurvivesReloadWithoutChangingOtherSettings() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val isolated = object : ContextWrapper(base) {
            override fun getSharedPreferences(name: String, mode: Int) =
                base.getSharedPreferences("status_font_persistence_test", mode)
        }
        val prefs = isolated.getSharedPreferences("settings", Context.MODE_PRIVATE)
        try {
            assertTrue(prefs.edit().clear().putBoolean("auto", true).putBoolean("history", false)
                .putString("theme", "DARK").putString("palette_v140", "green").commit())
            val previous = AppSettings(autoStart = true, showHistory = false,
                theme = ThemeMode.DARK, palette = ColorPalette.GREEN)
            val store = SettingsStore(isolated)
            assertEquals(previous, store.state.value)
            StatusBarFont.entries.forEach { font ->
                store.update { it.copy(statusBarFont = font) }
                assertEquals(previous.copy(statusBarFont = font), SettingsStore(isolated).state.value)
            }
            assertTrue(prefs.edit().putString("status_bar_font", "future_or_invalid_value").commit())
            assertEquals(previous, SettingsStore(isolated).state.value)
            assertTrue(prefs.edit().remove("status_bar_font").commit())
            assertEquals(previous, SettingsStore(isolated).state.value)
        } finally { assertTrue(prefs.edit().clear().commit()) }
    }

    @Test fun everyFontRendersAllSevenRatesAndPreservesTheNotificationContract() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val renderer = MonitorNotification(context, DiagnosticLog(context))
        val mode = DisplayModeInfo(1, 1080, 2340, 120f)
        val snapshot = DisplaySnapshot(0, "Fixture", 120f, mode, listOf(mode), Display.STATE_ON)
        val resources = mutableSetOf<Int>()
        val designs = mutableSetOf<Int>()
        StatusBarFont.entries.forEach { font ->
            val settings = AppSettings(statusBarFont = font)
            for (rate in listOf(10, 24, 30, 48, 60, 80, 120)) {
                val notification = renderer.build(snapshot.copy(logicalRefreshRate = rate.toFloat()), settings)
                val icon = notification.smallIcon
                if (font == StatusBarFont.ANTON) {
                    assertEquals(Icon.TYPE_BITMAP, icon.type)
                } else {
                    assertEquals(Icon.TYPE_RESOURCE, icon.type)
                    val resourceId = icon.resId
                    val prefix = if (font == StatusBarFont.CURRENT) "ic_hz" else "ic_hz_${font.storageKey}"
                    assertEquals("${prefix}_$rate", context.resources.getResourceEntryName(resourceId))
                    assertTrue(resources.add(resourceId))
                }
                assertEquals("$rate Hz", notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
                assertNull(notification.extras.getCharSequence(Notification.EXTRA_TEXT))
                assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
                assertTrue(notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
                assertTrue(notification.actions.isNullOrEmpty())
                assertNotNull(notification.deleteIntent)
                val bitmap = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
                try {
                    checkNotNull(icon.loadDrawable(context)).apply {
                        setBounds(0, 0, 48, 48)
                        draw(Canvas(bitmap))
                    }
                    val pixels = IntArray(48 * 48)
                    bitmap.getPixels(pixels, 0, 48, 0, 0, 48, 48)
                    assertTrue("$font $rate must contain visible ink", pixels.count { Color.alpha(it) > 0 } > 16)
                    for (i in 0 until 48) {
                        assertEquals(0, Color.alpha(bitmap.getPixel(i, 0)))
                        assertEquals(0, Color.alpha(bitmap.getPixel(i, 47)))
                        assertEquals(0, Color.alpha(bitmap.getPixel(0, i)))
                        assertEquals(0, Color.alpha(bitmap.getPixel(47, i)))
                    }
                    if (rate == 120) assertTrue("Every font must have its own rendered design", designs.add(pixels.contentHashCode()))
                } finally { bitmap.recycle() }
            }
            for (rate in listOf(null, Float.NaN, 59.94f)) {
                assertEquals(R.drawable.ic_hz_generic,
                    renderer.build(snapshot.copy(logicalRefreshRate = rate), settings).smallIcon.resId)
            }
            assertEquals(R.drawable.ic_hz_generic,
                renderer.build(snapshot.copy(powerState = Display.STATE_OFF), settings).smallIcon.resId)
            assertEquals(R.drawable.ic_hz_generic, renderer.build(null, settings).smallIcon.resId)
        }
    }

    @Test fun threeDigitIconsKeepTheHeightOfSixty() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun inkHeight(rate: Float, font: StatusBarFont): Int {
            val icon = StatusBarIcons.runtimeFallback(context, rate, font)
                ?: Icon.createWithResource(context, StatusBarIcons.resourceFor(rate, font))
            val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            try {
                checkNotNull(icon.loadDrawable(context)).apply {
                    setBounds(0, 0, 64, 64)
                    draw(Canvas(bitmap))
                }
                var top = 64
                var bottom = -1
                for (y in 0 until 64) for (x in 0 until 64) {
                    if (Color.alpha(bitmap.getPixel(x, y)) >= 128) {
                        top = minOf(top, y)
                        bottom = maxOf(bottom, y)
                        assertTrue("$font $rate must keep its horizontal padding", x in 1..62)
                    }
                }
                assertTrue("$font $rate must be visible and keep its vertical padding", top > 0 && bottom in top..62)
                return bottom - top + 1
            } finally { bitmap.recycle() }
        }
        StatusBarFont.entries.forEach { font ->
            val sixty = inkHeight(60f, font)
            val oneTwenty = inkHeight(120f, font)
            assertTrue("$font: 60=$sixty px, 120=$oneTwenty px",
                kotlin.math.abs(sixty - oneTwenty) <= 1)
        }
    }

    @Test fun integerRateWithoutPrebuiltResourceUsesSelectedFont() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val renderer = MonitorNotification(context, DiagnosticLog(context))
        val mode = DisplayModeInfo(1, 1080, 2340, 120f)
        val snapshot = DisplaySnapshot(0, "Fixture", 96f, mode, listOf(mode), Display.STATE_ON)
        val designs = mutableSetOf<Int>()

        StatusBarFont.entries.forEach { font ->
            val notification = renderer.build(snapshot, AppSettings(statusBarFont = font))
            assertEquals("96 Hz",
                notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            assertEquals(Icon.TYPE_BITMAP, notification.smallIcon.type)
            val drawable = checkNotNull(notification.smallIcon.loadDrawable(context))
            val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            try {
                drawable.setBounds(0, 0, 64, 64)
                drawable.draw(Canvas(bitmap))
                val pixels = IntArray(64 * 64)
                bitmap.getPixels(pixels, 0, 64, 0, 0, 64, 64)
                assertTrue("$font 96 must contain visible ink",
                    pixels.count { Color.alpha(it) > 0 } > 16)
                assertTrue("$font must produce its own 96 Hz design",
                    designs.add(pixels.contentHashCode()))
            } finally {
                bitmap.recycle()
            }
        }
        assertEquals(StatusBarFont.entries.size, designs.size)
    }

}
