package dev.caraalink.settings

import android.content.Context
import android.content.SharedPreferences

/** The default SharedPreferences file the app writes user settings into.
 *
 *  Uses the same file name that [androidx.preference.PreferenceManager.getDefaultSharedPreferences]
 *  historically used (`<package>_preferences`) so existing user settings migrate transparently.
 *  [androidx.preference.PreferenceManager.getDefaultSharedPreferences] is deprecated since API 33.
 */
fun prefs(context: Context): SharedPreferences =
    context.getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE)

/**
 * Edits [prefs] with [block] and applies in one call, replacing the common
 * `prefs(context).edit().putXxx(...).apply()` boilerplate.
 *
 * Example:
 *     prefs(context).edit { putBoolean("setup_complete", true) }
 */
inline fun SharedPreferences.edit(block: SharedPreferences.Editor.() -> Unit) {
    edit().apply { block(); apply() }
}

/** Reads an enum pref stored as the lowercase enum name; [default] on missing/unknown values. */
inline fun <reified T : Enum<T>> enumPref(context: Context, key: String, default: T): T =
    enumValue(prefs(context).getString(key, null), default)

inline fun <reified T : Enum<T>> enumValue(raw: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: default

/** Writes an enum pref as the lowercase enum name, matching every existing stored value. */
inline fun <reified T : Enum<T>> setEnum(context: Context, key: String, value: T) =
    prefs(context).edit { putString(key, value.name.lowercase()) }
