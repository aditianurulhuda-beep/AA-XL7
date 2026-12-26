package dev.caraalink.settings

import android.content.Context

/** Update-check and changelog settings. */
object UpdateSettings {

    fun lastUpdateCheckMs(context: Context): Long =
        prefs(context).getLong(PreferenceKeys.LAST_UPDATE_CHECK_MS, 0L)
    fun setLastUpdateCheckMs(context: Context, value: Long) =
        prefs(context).edit { putLong(PreferenceKeys.LAST_UPDATE_CHECK_MS, value) }

    fun changelogLastSeenVersion(context: Context): String =
        prefs(context).getString(PreferenceKeys.CHANGELOG_LAST_SEEN_VERSION, "").orEmpty()
    fun setChangelogLastSeenVersion(context: Context, value: String) =
        prefs(context).edit { putString(PreferenceKeys.CHANGELOG_LAST_SEEN_VERSION, value) }

    /**
     * One-time migration: installs that switched the removed "check
     * automatically" toggle off must not silently start getting the weekly
     * check. A far-future timestamp keeps them opted out without bringing the
     * toggle back.
     */
    fun migrateLegacyUpdateOptOut(context: Context) {
        val prefs = prefs(context)
        if (prefs.contains(PreferenceKeys.LAST_UPDATE_CHECK_MS)) return
        if (!prefs.getBoolean(PreferenceKeys.LEGACY_UPDATE_AUTO_CHECK, true)) {
            setLastUpdateCheckMs(context, Long.MAX_VALUE)
        }
    }
}
