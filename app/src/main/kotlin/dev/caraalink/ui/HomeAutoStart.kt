package dev.caraalink.ui

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.IntentCompat
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.caraalink.aa.AndroidAutoServer
import dev.caraalink.connection.CarLink
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.connection.ConnectionStateHolder
import dev.caraalink.settings.NetworkSettings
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
 *
 * Two Bluetooth broadcasts are observed:
 *   - [BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED] — generic adapter state change;
 *     some OEMs (e.g. MIUI/Xiaomi) deliver it without [BluetoothAdapter.EXTRA_STATE], so
 *     [BluetoothDevice.ACTION_ACL_CONNECTED] is used as the primary trigger.
 *   - [BluetoothDevice.ACTION_ACL_CONNECTED] — sent when a specific paired device's ACL
 *     link is established; no EXTRA_STATE needed, the action itself means "connected".
 *
 * BLUETOOTH_CONNECT only exists from API 31. On API 29/30 the permission is treated as
 * granted and the legacy BLUETOOTH permission (declared with maxSdkVersion="30") covers
 * reading device.address / device.name.
 */
@Composable
internal fun AutoStartOnCarBluetoothEffect(
    enabled: Boolean,
    displayState: HomeState,
    onStart: () -> Unit,
) {
    val context = LocalContext.current
    var lastAutoStart by remember { mutableLongStateOf(0L) }

    DisposableEffect(context, enabled, displayState) {
        if (!enabled || displayState != HomeState.READY) {
            onDispose { }
        } else {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent?) {
                    val action = intent?.action
                    val device = intent?.let {
                        IntentCompat.getParcelableExtra(it, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    }
                    val state = intent?.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) ?: -1
                    val prevState = intent?.getIntExtra(BluetoothAdapter.EXTRA_PREVIOUS_STATE, -1) ?: -1
                    Log.d(
                        TAG,
                        "onReceive action=$action state=$state prevState=$prevState deviceNull=${device == null} " +
                            "deviceAddress=${runCatching { device?.address }.getOrNull()} " +
                            "deviceName=${runCatching { device?.name }.getOrNull()}",
                    )

                    val isConnected = when (action) {
                        BluetoothDevice.ACTION_ACL_CONNECTED -> {
                            // ACL link established for this specific device: treat as connected.
                            true
                        }
                        BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED -> {
                            state == BluetoothAdapter.STATE_CONNECTED
                        }
                        else -> false
                    }

                    if (!isConnected || device == null) {
                        Log.d(
                            TAG,
                            "Ignore non-CONNECTED action/state (action=$action state=$state) or null device",
                        )
                        return
                    }

                    // Verify: is this the remembered head unit?
                    // BLUETOOTH_CONNECT (API 31+) is needed to read device.address /
                    // device.name; check permission first, otherwise treat as no match
                    // (avoid SecurityException). Below API 31 the permission is treated
                    // as granted.
                    val savedAddress = CarBluetoothSettings.carBluetoothAddress(ctx)
                    val savedName = CarBluetoothSettings.carBluetoothName(ctx)
                    val hasBtConnect = hasBluetoothConnect(ctx)
                    val deviceAddress = if (hasBtConnect) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            ctx.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) !=
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            null
                        } else {
                            device.address
                        }
                    } else null
                    val deviceName = if (hasBtConnect) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            ctx.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) !=
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            null
                        } else {
                            device.name
                        }
                    } else null
                    val addressMatches =
                        !savedAddress.isNullOrEmpty() && savedAddress == deviceAddress
                    val nameMatches = !savedName.isNullOrEmpty() && savedName == deviceName

                    val snap = ConnectionStateHolder.snapshot
                    val now = System.currentTimeMillis()
                    // Several reasons to skip auto-start, or null if all gates pass.
                    val skipReason: String? = run {
                        when {
                            !hasBtConnect -> "BLUETOOTH_CONNECT not granted; cannot verify device"
                            !addressMatches && !nameMatches ->
                                "device does not match remembered car Bluetooth"
                            isConnectionBusy(snap) -> {
                                "Already connected or reconnecting (link=${snap.link}, " +
                                    "phase=${snap.phase}, wireless=${snap.wireless}); " +
                                    "skipping auto-start"
                            }
                            !NetworkSettings.isLanReady(ctx) -> "LAN/Wi-Fi not ready"
                            !AndroidAutoServer.isRunning() -> "Android Auto server not running"
                            now - lastAutoStart < AUTO_START_COOLDOWN_MS -> "cooldown not elapsed"
                            else -> null
                        }
                    }
                    if (skipReason != null) {
                        Log.d(
                            TAG,
                            "Skip auto-start ($skipReason); device=$deviceName ($deviceAddress), " +
                                "savedAddress=$savedAddress, savedName=$savedName",
                        )
                    } else {
                        Log.i(TAG, "All gates passed; starting AA auto-connect")
                        lastAutoStart = now
                        onStart()
                    }
                }
            }

            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.RECEIVER_EXPORTED
            } else {
                0
            }
            ContextCompat.registerReceiver(context, receiver, filter, flags)
            onDispose { runCatching { context.unregisterReceiver(receiver) } }
        }
    }
}

private fun isConnectionBusy(snap: ConnectionSnapshot): Boolean =
    snap.link != CarLink.NONE ||
        snap.phase.isCarConnected() ||
        snap.wireless in CONNECT_BUSY_PHASES
