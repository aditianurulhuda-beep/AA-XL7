package dev.caraalink.settings

import dev.aditixl7.BuildConfig
import android.content.Context

/**
 * Experimental "mirror" mode: render a web page on the car's virtual display
 * instead of an Android Auto session. Debug-only for now.
 */
object HeadUnitDisplaySettings {
    fun mirrorMode(context: Context): Boolean =
        BuildConfig.DEBUG && prefs(context).getBoolean(PreferenceKeys.MIRROR_MODE, false)

    fun setMirrorMode(context: Context, on: Boolean) =
        prefs(context).edit { putBoolean(PreferenceKeys.MIRROR_MODE, on) }

    fun mirrorUrl(context: Context): String =
        prefs(context).getString(PreferenceKeys.MIRROR_URL, "https://m.youtube.com")
            ?: "https://m.youtube.com"

    fun setMirrorUrl(context: Context, url: String) =
        prefs(context).edit { putString(PreferenceKeys.MIRROR_URL, url) }
}
