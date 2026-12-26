package dev.caraalink.settings

import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.diagnostics.logSwallowedFailure
import dev.caraalink.wireless.LanNetworkMode
import dev.caraalink.wireless.LanNetworkModeDetector
import dev.caraalink.wireless.RememberedCar
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.provider.Settings

/** Network and connection-mode settings. */
object NetworkSettings {

    enum class ConnectionMode { AUTO, USB, WIRELESS }

    fun wirelessCar(context: Context): RememberedCar? {
        val p = prefs(context)
        val address = p.getString(PreferenceKeys.WIRELESS_CAR_ADDRESS, null) ?: return null
        return RememberedCar(p.getString(PreferenceKeys.WIRELESS_CAR_NAME, null) ?: address, address)
    }
    fun setWirelessCar(context: Context, car: RememberedCar?) = prefs(context).edit {
        putString(PreferenceKeys.WIRELESS_CAR_NAME, car?.name)
        putString(PreferenceKeys.WIRELESS_CAR_ADDRESS, car?.address)
    }

    fun connectionModeOverride(context: Context): ConnectionMode =
        enumPref(context, PreferenceKeys.CONNECTION_MODE_OVERRIDE, ConnectionMode.AUTO)
    fun setConnectionModeOverride(context: Context, mode: ConnectionMode) =
        setEnum(context, PreferenceKeys.CONNECTION_MODE_OVERRIDE, mode)

    /** True when Wi-Fi is turned on (regardless of whether connected to a network). */
    fun isWifiEnabled(context: Context): Boolean {
        val wifi = context.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return false
        return runCatching { wifi.isWifiEnabled }
            .logSwallowedFailure(context, "app-settings")
            .getOrDefault(false)
    }

    /**
     * True when a LAN path exists: joined to Wi-Fi or hosting a hotspot.
     * Delegates to [LanNetworkModeDetector] so the UI and the transport
     * always agree on what "ready" means (single source of truth).
     */
    fun isLanReady(context: Context): Boolean =
        LanNetworkModeDetector.detect(context) != LanNetworkMode.NONE

    /** True when Bluetooth is turned on. */
    fun isBluetoothEnabled(context: Context): Boolean {
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
        // On API 31+, adapter.isEnabled needs BLUETOOTH_CONNECT and throws
        // SecurityException when it was never granted; treat that as "off".
        return runCatching { bm?.adapter?.isEnabled == true }.getOrDefault(false)
    }

    /**
     * Opens system Bluetooth settings. There is no public Settings Panel for
     * Bluetooth, so this is the full settings activity; the caller relies on
     * resuming afterwards to continue any setup flow.
     */
    fun openBluetoothSettings(context: Context) {
        DiagnosticLogger(context, "ui").log("open system settings: bluetooth")
        val intent = Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /**
     * Opens the Wi-Fi panel (an overlay the user dismisses back into this
     * app) when the device exposes it, else the full Wi-Fi settings screen.
     */
    fun openWifiSettings(context: Context) {
        DiagnosticLogger(context, "ui").log("open system settings: wifi")
        val panel = Intent(Settings.Panel.ACTION_WIFI).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val intent = if (panel.resolveActivity(context.packageManager) != null) {
            panel
        } else {
            Intent(android.provider.Settings.ACTION_WIFI_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(intent)
    }

    /** Opens the system hotspot / tethering settings so the user can turn the phone hotspot on manually. */
    fun openHotspotSettings(context: Context) {
        DiagnosticLogger(context, "ui").log("open system settings: hotspot")
        // Settings.Panel has no dedicated hotspot action, so use the tethering
        // settings intent; fall back to the Internet connectivity panel (API 29+)
        // on devices where the OEM doesn't expose that activity.
        val intent = Intent("android.settings.TETHER_SETTINGS").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (intent.resolveActivity(context.packageManager) == null) {
            intent.action = Settings.Panel.ACTION_INTERNET_CONNECTIVITY
        }
        context.startActivity(intent)
    }

    fun lastConnectedGateway(context: Context): String =
        prefs(context).getString(PreferenceKeys.LAST_CONNECTED_GATEWAY, "").orEmpty()
    fun setLastConnectedGateway(context: Context, gw: String) =
        prefs(context).edit { putString(PreferenceKeys.LAST_CONNECTED_GATEWAY, gw) }

    /** Signature (mode + gateway/subnet) of the network that last carried a successful LAN connection. */
    fun lastSuccessNetworkSignature(context: Context): String =
        prefs(context).getString(PreferenceKeys.LAST_SUCCESS_NETWORK_SIGNATURE, null).orEmpty()
    fun setLastSuccessNetworkSignature(context: Context, value: String) =
        prefs(context).edit { putString(PreferenceKeys.LAST_SUCCESS_NETWORK_SIGNATURE, value) }
}
