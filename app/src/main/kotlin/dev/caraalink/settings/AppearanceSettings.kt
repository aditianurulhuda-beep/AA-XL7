package dev.caraalink.settings

import android.content.Context
import android.content.SharedPreferences

typealias ThemeMode = AppSettings.ThemeMode
typealias UiOrientation = AppSettings.UiOrientation

/** Appearance-related settings: car display name, theme, UI orientation. */
object AppearanceSettings {

    fun carDisplayName(context: Context): String =
        prefs(context).getString(PreferenceKeys.CAR_DISPLAY_NAME, "Suzuki XL7") ?: "Suzuki XL7"
    fun setCarDisplayName(context: Context, name: String) =
        prefs(context).edit { putString(PreferenceKeys.CAR_DISPLAY_NAME, name) }

    fun themeMode(context: Context): ThemeMode = themeMode(prefs(context))
    /** Same mapping as [themeMode], for callers that already hold the preferences. */
    fun themeMode(preferences: SharedPreferences): ThemeMode =
        enumValue(preferences.getString(PreferenceKeys.THEME_MODE, null), ThemeMode.SYSTEM)
    fun setThemeMode(context: Context, value: ThemeMode) =
        setEnum(context, PreferenceKeys.THEME_MODE, value)

    fun uiOrientation(context: Context): UiOrientation =
        enumPref(context, PreferenceKeys.UI_ORIENTATION, UiOrientation.AUTO)
    fun setUiOrientation(context: Context, value: UiOrientation) =
        setEnum(context, PreferenceKeys.UI_ORIENTATION, value)
}

/** The [android.content.pm.ActivityInfo] orientation this mode locks the app to. */
fun AppSettings.UiOrientation.activityInfoOrientation(): Int = when (this) {
    AppSettings.UiOrientation.AUTO -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    AppSettings.UiOrientation.LANDSCAPE -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    AppSettings.UiOrientation.PORTRAIT -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
}
