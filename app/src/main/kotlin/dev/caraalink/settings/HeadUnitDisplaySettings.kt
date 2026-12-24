package dev.caraalink.settings

import android.content.Context

/**
 * "Head unit display" mode: render a web page on the car's virtual
 * display instead of an Android Auto session.
 */
object HeadUnitDisplaySettings {
    /** Fixed default page shown in head unit display mode. */
    const val DEFAULT_URL = "https://m.youtube.com"

    /** Returns the stored URL, validated to an http(s) scheme. */
    fun mirrorMode(context: Context): Boolean =
        prefs(context).getBoolean(PreferenceKeys.MIRROR_MODE, false)

    /** Toggling this only updates the preference; a live session keeps its
     *  current mode until the next connect (see CarSession CONFIG_CAPTURE). */
    fun setMirrorMode(context: Context, on: Boolean) =
        prefs(context).edit { putBoolean(PreferenceKeys.MIRROR_MODE, on) }

    fun mirrorUrl(context: Context): String {
        val stored = prefs(context).getString(PreferenceKeys.MIRROR_URL, DEFAULT_URL)
            ?: DEFAULT_URL
        return if (isAllowedUrl(stored)) stored else DEFAULT_URL
    }

    /** Accepts only http(s) URLs; anything else is ignored.
     *  No UI calls this in the current release: the URL is fixed at
     *  [DEFAULT_URL]. Retained for a future settings row. */
    fun setMirrorUrl(context: Context, url: String) {
        if (!isAllowedUrl(url)) return
        prefs(context).edit { putString(PreferenceKeys.MIRROR_URL, url) }
    }

    private fun isAllowedUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) ||
            url.startsWith("http://", ignoreCase = true)
}
