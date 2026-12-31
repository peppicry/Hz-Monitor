package dev.rodrigo.hzmonitor

import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** Full screen evidence: refuse captures behind any system dialog or another app. */
object TestScreenshots {
    fun capture(name: String, expectedDark: Boolean? = null, expectedPackage: String? = null, sheet: Boolean = false) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val automation = instrumentation.uiAutomation
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        }
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            val root = automation.rootInActiveWindow
            check(root?.findAccessibilityNodeInfosByViewId("android:id/aerr_wait").isNullOrEmpty()) {
                "Android ANR dialog obstructs the screenshot"
            }
            if (root?.packageName?.toString() == (expectedPackage ?: instrumentation.targetContext.packageName)) {
                val bitmap = automation.takeScreenshot()
                if (bitmap != null) {
                    try {
                        // A Compose semantics assertion can pass before SurfaceFlinger shows
                        // the first frame. Reject a blank body, keeping the full image intact.
                        if (hasRenderedBody(bitmap) && matchesTheme(bitmap, expectedDark, sheet)) {
                            val file = File(instrumentation.targetContext.getExternalFilesDir("screenshots"), "$name.png")
                            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                            return
                        }
                    } finally { bitmap.recycle() }
                }
            }
            SystemClock.sleep(100)
        }
        error("The app has no rendered, unobstructed screen to capture")
    }

    private fun matchesTheme(bitmap: Bitmap, expectedDark: Boolean?, sheet: Boolean): Boolean {
        if (expectedDark == null) return true
        // Background margin in the controlled, non-dynamic light/dark fixtures. Wait for
        // the actual rendered theme, not merely the updated StateFlow or semantics tree.
        // For a bottom sheet, sample its margin below the scrim, which darkens the page behind it.
        val color = bitmap.getPixel(bitmap.width / 50, if (sheet) bitmap.height * 85 / 100 else bitmap.height / 2)
        val brightness = (Color.red(color) + Color.green(color) + Color.blue(color)) / 3
        return if (expectedDark) brightness < 128 else brightness > 180
    }

    private fun hasRenderedBody(bitmap: Bitmap): Boolean {
        val colors = mutableSetOf<Int>()
        val stepX = (bitmap.width / 100).coerceAtLeast(1)
        val stepY = (bitmap.height / 100).coerceAtLeast(1)
        for (y in bitmap.height / 5 until bitmap.height * 4 / 5 step stepY) {
            for (x in bitmap.width / 10 until bitmap.width * 9 / 10 step stepX) {
                colors += bitmap.getPixel(x, y)
                if (colors.size > 8) return true
            }
        }
        return false
    }
}
