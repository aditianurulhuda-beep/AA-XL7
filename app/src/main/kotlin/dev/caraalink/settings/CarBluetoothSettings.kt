package dev.caraalink.settings

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat

private const val TAG = "CarBluetoothSettings"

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

    /** Clear the remembered car Bluetooth selection. */
    fun clearCarBluetooth(context: Context) =
        prefs(context).edit {
            putString(PreferenceKeys.CAR_BLUETOOTH_ADDRESS, null)
            putString(PreferenceKeys.CAR_BLUETOOTH_NAME, null)
        }

    /**
     * Returns paired Bluetooth devices whose name is not blank, sorted by name.
     * Returns empty list if Bluetooth is off or [BLUETOOTH_CONNECT] is not granted.
     * Below API 31 the permission is treated as granted (legacy BLUETOOTH covers reads).
     */
    // hasBluetoothConnect() guards BLUETOOTH_CONNECT / legacy BLUETOOTH below API 31.
    fun pairedDevices(context: Context): List<PairedDevice> {
        val hasPermission = hasBluetoothConnect(context)
        val adapter = if (hasPermission) {
            context.getSystemService(BluetoothManager::class.java)?.adapter
        } else {
            null
        }
        return if (!hasPermission || adapter == null || !adapter.isEnabled) {
            emptyList()
        } else {
            // hasBluetoothConnect() verified BLUETOOTH_CONNECT (API 31+) or that the legacy
            // BLUETOOTH permission applies (pre-31); revoke between the check and here is
            // the only residual case, handled by the runCatching below.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return emptyList()
            }
            runCatching {
                adapter.bondedDevices.toList()
                    .mapNotNull { d ->
                        val name = runCatching { d.name }.getOrNull()
                        val address = runCatching { d.address }.getOrNull()
                        if (!name.isNullOrBlank() && !address.isNullOrBlank()) {
                            PairedDevice(name, address)
                        } else {
                            null
                        }
                    }
                    .sortedBy { it.name }
            }.getOrDefault(emptyList())
        }
    }

    /** True when BLUETOOTH_CONNECT can be checked/granted (API 31+). Below API 31 it is treated as granted. */
    private fun hasBluetoothConnect(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    /** Remember a paired Bluetooth device as the car's head unit. */
    fun rememberCarBluetoothDevice(context: Context, device: PairedDevice) {
        setCarBluetoothAddress(context, device.address)
        setCarBluetoothName(context, device.name)
        Log.i(TAG, "Remembered car Bluetooth device: ${device.name} (${device.address})")
    }

    /** A paired Bluetooth device candidate for the car head unit. */
    data class PairedDevice(val name: String, val address: String)
}
