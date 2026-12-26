package dev.caraalink.settings

import android.content.Context

/** Setup and first-run flags. */
object SetupSettings {

    fun setupComplete(context: Context): Boolean = prefs(context).getBoolean(PreferenceKeys.SETUP_COMPLETE, false)
    fun setSetupComplete(context: Context, value: Boolean) =
        prefs(context).edit { putBoolean(PreferenceKeys.SETUP_COMPLETE, value) }

    fun devModeConfirmed(context: Context): Boolean =
        prefs(context).getBoolean(PreferenceKeys.DEV_MODE_CONFIRMED, false)
    fun setDevModeConfirmed(context: Context, value: Boolean) =
        prefs(context).edit { putBoolean(PreferenceKeys.DEV_MODE_CONFIRMED, value) }

    fun carConnectedOnce(context: Context): Boolean =
        prefs(context).getBoolean(PreferenceKeys.CAR_CONNECTED_ONCE, false)
    fun setCarConnectedOnce(context: Context) =
        prefs(context).edit { putBoolean(PreferenceKeys.CAR_CONNECTED_ONCE, true) }
}
