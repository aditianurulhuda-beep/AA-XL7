package dev.caraalink.settings

import android.content.Context

/**
 * Settings specific to the Bluetooth-based auto-start feature.
 *
 * Kept out of [AppSettings] to avoid inflating its function count beyond the
 * detekt [TooManyFunctions] threshold. All three preference keys live in
 * [PreferenceKeys].
 */
object CarBluetoothSettings {

    /** Auto-start AA when the remembered car's Bluetooth device connects. */
    fun autoStartOnCarBluetooth(context: Context): Boolean =
        prefs(context).getBoolean(PreferenceKeys.AUTO_START_ON_CAR_BLUETOOTH, false)
    fun setAutoStartOnCarBluetooth(context: Context, value: Boolean) =
        prefs(context).edit { putBoolean(PreferenceKeys.AUTO_START_ON_CAR_BLUETOOTH, value) }

    /** Remembered car Bluetooth MAC address; empty until the user picks a head unit. */
    fun carBluetoothAddress(context: Context): String? =
        prefs(context).getString(PreferenceKeys.CAR_BLUETOOTH_ADDRESS, null)
    fun setCarBluetoothAddress(context: Context, address: String?) =
        prefs(context).edit { putString(PreferenceKeys.CAR_BLUETOOTH_ADDRESS, address) }

    /** Remembered car Bluetooth name; fallback when MAC is not stored. */
    fun carBluetoothName(context: Context): String? =
        prefs(context).getString(PreferenceKeys.CAR_BLUETOOTH_NAME, null)
    fun setCarBluetoothName(context: Context, name: String?) =
        prefs(context).edit { putString(PreferenceKeys.CAR_BLUETOOTH_NAME, name) }
}
