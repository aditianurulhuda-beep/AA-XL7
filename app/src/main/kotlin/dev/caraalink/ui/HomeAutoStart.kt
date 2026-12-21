package dev.caraalink.ui

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.caraalink.connection.CarLink
import dev.caraalink.connection.ConnectionStateHolder
import dev.caraalink.connection.WirelessPhase
import dev.caraalink.aa.AndroidAutoServer
import dev.caraalink.settings.AppSettings
import dev.caraalink.settings.CarBluetoothSettings

private const val TAG = "AutoStartCarBt"
private const val AUTO_START_COOLDOWN_MS = 10_000L

/**
 * Auto-starts when the remembered car's Bluetooth device connects.
 *
 * Gate: feature enabled, device matches stored MAC/name, not already connected,
 * LAN/Wi-Fi ready, Android Auto server running, cooldown elapsed, display READY.
 * Replaces the Wi-Fi-gateway-based auto-start; a match on an unrelated Bluetooth
 * device (headset, watch, speaker) never triggers.
 */
@Composable
internal fun rememberAutoStartOnCarBluetooth(
    enabled: Boolean,
    displayState: HomeState,
    onStart: () -> Unit,
) {
    val context = LocalContext.current
    var lastAutoStart by remember { mutableStateOf(0L) }

    DisposableEffect(context, enabled, displayState) {
        if (!enabled || displayState != HomeState.READY) {
            onDispose { }
        } else {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent?) {
                    if (intent?.action != BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED) return

                    val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)

                    if (state != BluetoothAdapter.STATE_CONNECTED || device == null) return

                    // Verifikasi: apakah ini head unit yang tersimpan?
                    // BLUETOOTH_CONNECT (API 31+) dibutuhkan untuk membaca
                    // device.address / device.name; cek izin dulu, tidak maka
                    // treat sebagai tidak cocok (hindari SecurityException).
                    val savedAddress = CarBluetoothSettings.carBluetoothAddress(ctx)
                    val savedName = CarBluetoothSettings.carBluetoothName(ctx)
                    val hasBtConnect = ContextCompat.checkSelfPermission(
                        ctx, android.Manifest.permission.BLUETOOTH_CONNECT
                    ) == PackageManager.PERMISSION_GRANTED
                    val deviceAddress = if (hasBtConnect) device.address else null
                    val deviceName = if (hasBtConnect) device.name else null
                    val addressMatches = !savedAddress.isNullOrEmpty() && savedAddress == deviceAddress
                    val nameMatches = !savedName.isNullOrEmpty() && savedName == deviceName

                    if (!hasBtConnect) {
                        Log.w(TAG, "BLUETOOTH_CONNECT not granted; cannot verify device")
                        return
                    }
                    Log.d(TAG, "Bluetooth device connected: $deviceName ($deviceAddress), savedAddress=$savedAddress, savedName=$savedName, addressMatches=$addressMatches, nameMatches=$nameMatches")
                    if (!addressMatches && !nameMatches) {
                        Log.d(TAG, "Device does not match remembered car Bluetooth")
                        return
                    }

                    // Semua gate harus lulus baru mulai koneksi.
                    val snap = ConnectionStateHolder.snapshot
                    val now = System.currentTimeMillis()
                    // Jangan pernah bentrok dengan sesi aktif atau auto-reconnect:
                    // link apa pun selain NONE berarti sudah ada koneksi/percobaan,
                    // phase terhubung mencakup ATTACHED/STREAMING/RECONNECTING,
                    // dan fase wireless SEARCHING/CONNECTING/RECONNECTING adalah
                    // window reconnect milik service.
                    if (snap.link != CarLink.NONE ||
                        snap.phase.isCarConnected() ||
                        snap.wireless == WirelessPhase.SEARCHING ||
                        snap.wireless == WirelessPhase.CONNECTING ||
                        snap.wireless == WirelessPhase.RECONNECTING
                    ) {
                        Log.d(TAG, "Already connected or reconnecting (link=${snap.link}, phase=${snap.phase}, wireless=${snap.wireless}); skipping auto-start")
                        return
                    }
                    if (!AppSettings.isLanReady(ctx)) {
                        Log.d(TAG, "LAN/Wi-Fi not ready; skipping auto-start")
                        return
                    }
                    if (!AndroidAutoServer.isRunning()) {
                        Log.d(TAG, "Android Auto server not running; skipping auto-start")
                        return
                    }
                    if (now - lastAutoStart < AUTO_START_COOLDOWN_MS) {
                        Log.d(TAG, "Cooldown not elapsed; skipping auto-start")
                        return
                    }

                    Log.i(TAG, "All gates passed; starting AA auto-connect")
                    lastAutoStart = now
                    onStart()
                }
            }

            val filter = IntentFilter(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            onDispose { runCatching { context.unregisterReceiver(receiver) } }
        }
    }
}
