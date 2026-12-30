package dev.rodrigo.hzmonitor.settings

import android.annotation.SuppressLint
import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.core.content.edit
import java.util.Locale

/** Empty tag follows the system. Prefer the system's app language service when present. */
@SuppressLint("InlinedApi")
object AppLanguage {
    val names = linkedMapOf("pt" to "Português", "en" to "English", "de" to "Deutsch")
    private const val KEY = "language"
    private fun preferences(context: Context) =
        context.getSharedPreferences("app_language", Context.MODE_PRIVATE)

    @SuppressLint("NewApi")
    fun selected(context: Context): String {
        if (context.getSystemService(Context.LOCALE_SERVICE) != null) {
            return Platform.selected(context)
        }
        return preferences(context).getString(KEY, "").orEmpty()
    }

    /** Compatibility path for systems without the per-app locale service. */
    fun contextFor(context: Context): Context {
        if (context.getSystemService(Context.LOCALE_SERVICE) != null) return context
        val tag = selected(context)
        if (tag !in names || context.resources.configuration.locales[0].language == tag) return context
        val config = Configuration()
        config.setLocales(LocaleList(Locale.forLanguageTag(tag)))
        return context.createConfigurationContext(config)
    }

    fun select(activity: Activity, tag: String) {
        require(tag.isEmpty() || tag in names)
        if (selected(activity) == tag) return
        if (activity.getSystemService(Context.LOCALE_SERVICE) != null) {
            Platform.select(activity, tag)
        } else {
            preferences(activity).edit { putString(KEY, tag) }
            activity.recreate()
        }
    }

    @SuppressLint("NewApi")
    private object Platform {
        fun selected(context: Context): String {
            val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
            return if (locales.isEmpty) "" else locales[0].language
        }

        fun select(context: Context, tag: String) {
            context.getSystemService(LocaleManager::class.java).applicationLocales =
                if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        }
    }
}
