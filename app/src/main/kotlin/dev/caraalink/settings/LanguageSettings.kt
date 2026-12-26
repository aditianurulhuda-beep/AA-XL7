package dev.caraalink.settings

import android.content.Context

/** App language override settings. */
object LanguageSettings {

    /** Persisted app language: "en", "in", or "" (follow system). */
    fun appLanguage(context: Context): String =
        normalizeLanguage(prefs(context).getString(PreferenceKeys.APP_LANGUAGE, ""))

    fun setAppLanguage(context: Context, lang: String) =
        prefs(context).edit { putString(PreferenceKeys.APP_LANGUAGE, normalizeLanguage(lang)) }

    /**
     * Map a stored/raw value onto the supported language tag. Both the modern
     * "id" and the legacy "in" code resolve to "in" (Android's resource
     * qualifier for Indonesian).
     */
    internal fun normalizeLanguage(raw: String?): String = when (raw?.lowercase()) {
        "en" -> "en"
        "id", "in" -> "in"
        else -> ""
    }

    /** The stored language override, or "" when following the system. */
    fun effectiveLanguage(context: Context): String {
        val stored = appLanguage(context)
        if (stored.isNotBlank()) return stored
        // Follow the system: do not force a locale, so Android's own
        // Indonesian configuration (stored under the "in" qualifier) is used.
        // Forcing a Java Locale normalises "in" to "id", which does not
        // match values-in/.
        return ""
    }

    /**
     * A context whose resources use [lang] ("en" or "in").
     *
     * Applied to the Compose content context rather than through
     * AppCompatDelegate.setApplicationLocales(): that API recreates the whole
     * activity (visible black flash) and on some OEM skins never swaps the
     * resources at all. The tag is passed through LocaleList; Android resolves
     * "in" to values-in/.
     */
    fun contextWithLanguage(context: Context, lang: String): Context {
        if (lang.isBlank()) return context
        val config = android.content.res.Configuration(context.resources.configuration)
        config.setLocales(android.os.LocaleList.forLanguageTags(lang))
        return context.createConfigurationContext(config)
    }
}
