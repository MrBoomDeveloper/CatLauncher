package com.mrboomdev.catlauncher.data

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import android.content.res.Configuration
import java.util.Locale

/**
 * Language of the launcher only, independent of the system language.
 *
 * Android 13 has a per-app language API, which is used directly. On older
 * releases the chosen locale is applied by wrapping the activity context.
 */
object AppLocale {
    /** Empty tag means "follow the system language". */
    const val SYSTEM = ""

    /** Languages shipped by the launcher, in the order they are offered. */
    val SUPPORTED = listOf(SYSTEM, "en", "ru")

    private const val PREFS_NAME = "launcher_appearance"
    private const val KEY_LANGUAGE = "app_language"

    fun readTag(context: Context): String {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, null)
            ?: SYSTEM
    }

    fun apply(context: Context, tag: String) {
        val appContext = context.applicationContext

        // Committed synchronously: the activity is recreated right after the
        // picker closes and has to read the new language back.
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, tag)
            .commit()

        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.getSystemService(LocaleManager::class.java).applicationLocales =
                if(tag.isEmpty()) {
                    LocaleList.getEmptyLocaleList()
                } else LocaleList.forLanguageTags(tag)
        }
    }

    /**
     * Applies the chosen language to a context on releases without the
     * per-app locale manager. On Android 13+ the system does it itself.
     */
    fun wrap(base: Context): Context {
        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return base
        }

        val tag = readTag(base)

        if(tag.isEmpty()) {
            return base
        }

        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)

        val configuration = Configuration(base.resources.configuration)
        configuration.setLocale(locale)

        return base.createConfigurationContext(configuration)
    }
}
