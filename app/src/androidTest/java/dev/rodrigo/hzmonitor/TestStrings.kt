package dev.rodrigo.hzmonitor

import androidx.annotation.StringRes
import androidx.test.platform.app.InstrumentationRegistry
import dev.rodrigo.hzmonitor.settings.AppLanguage

internal fun testString(@StringRes id: Int, vararg args: Any): String {
    val context = AppLanguage.contextFor(InstrumentationRegistry.getInstrumentation().targetContext)
    return context.getString(id, *args)
}
