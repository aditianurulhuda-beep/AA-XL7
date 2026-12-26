package dev.caraalink.settings

import android.content.Context
import android.util.Log

/** Standby (background watch) settings. */
object StandbySettings {

    private const val TAG = "StandbySettings"

    fun standbyEnabled(context: Context): Boolean =
        prefs(context).getBoolean(PreferenceKeys.STANDBY_ENABLED, false)
    fun setStandbyEnabled(context: Context, value: Boolean) =
        prefs(context).edit { putBoolean(PreferenceKeys.STANDBY_ENABLED, value) }

    /**
     * Synchronous-write variant for the QS tile -> trampoline hand-off: the
     * tile writes `true` and immediately launches the trampoline activity,
     * whose entry guard reads the pref back. With async `apply()`, a process
     * death in between could restart the trampoline against the stale `false`
     * on disk and silently skip the user's tap; `commit()` makes the write
     * durable before the launch. Disk writes here are a single boolean, so
     * the synchronous cost is negligible; other callers keep `apply()`.
     */
    fun setStandbyEnabledCommitted(context: Context, value: Boolean) {
        // Platform Editor.commit() (the local edit{} helper only applies).
        // The return value is the whole point of this variant: a failed write
        // silently reopens the hand-off race, so make it diagnosable.
        val committed = prefs(context).edit()
            .putBoolean(PreferenceKeys.STANDBY_ENABLED, value)
            .commit()
        if (!committed) Log.w(TAG, "standby_enabled=$value write did not reach disk")
    }

    /** Last standby-triggered connect attempt; persisted so the cooldown survives service restarts. */
    fun standbyLastAttemptMs(context: Context): Long =
        prefs(context).getLong(PreferenceKeys.STANDBY_LAST_ATTEMPT_MS, 0L)
    fun setStandbyLastAttemptMs(context: Context, value: Long) =
        prefs(context).edit { putLong(PreferenceKeys.STANDBY_LAST_ATTEMPT_MS, value) }

    /** Last "AA server is off" standby reminder, to throttle repeats. */
    fun standbyLastServerDeadNotifMs(context: Context): Long =
        prefs(context).getLong(PreferenceKeys.STANDBY_LAST_SERVER_DEAD_NOTIF_MS, 0L)
    fun setStandbyLastServerDeadNotifMs(context: Context, value: Long) =
        prefs(context).edit { putLong(PreferenceKeys.STANDBY_LAST_SERVER_DEAD_NOTIF_MS, value) }

    /** Consecutive standby-triggered attempts that did not stream, for [standbyFailureSignature]. */
    fun standbyFailures(context: Context): Int =
        prefs(context).getInt(PreferenceKeys.STANDBY_FAILURES, 0)
    fun setStandbyFailures(context: Context, value: Int) =
        prefs(context).edit { putInt(PreferenceKeys.STANDBY_FAILURES, value) }

    /** Network signature the standby failure count belongs to; a different network resets the budget. */
    fun standbyFailureSignature(context: Context): String =
        prefs(context).getString(PreferenceKeys.STANDBY_FAILURE_SIGNATURE, null).orEmpty()
    fun setStandbyFailureSignature(context: Context, value: String) =
        prefs(context).edit { putString(PreferenceKeys.STANDBY_FAILURE_SIGNATURE, value) }
}
