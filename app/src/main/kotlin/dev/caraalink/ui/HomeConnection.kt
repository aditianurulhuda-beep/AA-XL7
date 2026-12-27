package dev.caraalink.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat

import dev.aditixl7.R
import dev.caraalink.aa.AndroidAutoServer
import dev.caraalink.connection.CarLink
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.connection.WirelessPhase
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.service.ServiceStartApi
import dev.caraalink.service.UsbLinkForegroundService
import dev.caraalink.settings.NetworkSettings
import dev.caraalink.wireless.LanNetworkMode

/** How long a deep-link CONNECT stays actionable after it arrives. */
internal const val CONNECT_COMMAND_TTL_MS = 120_000L

/** True when a deep-link command aged [ageMs] is still fresh enough to honor. */
internal fun shouldHonorConnectCommand(ageMs: Long, ttlMs: Long = CONNECT_COMMAND_TTL_MS): Boolean =
    ageMs in 0..ttlMs

/** Wireless phases during which a deep-link CONNECT must be dropped, not queued.
 *
 * Also backs the auto-start busy check in [HomeAutoStart], so a CONNECT that
 * arrives while the wireless link is busy is held off until the link settles.
 */
internal val CONNECT_BUSY_PHASES = setOf(
    WirelessPhase.SEARCHING,
    WirelessPhase.CONNECTING,
    WirelessPhase.RECONNECTING,
)

/** The override wins; AUTO follows the live link (cable wins only when actually on cable). */
internal fun resolveConnectionMode(
    override: NetworkSettings.ConnectionMode,
    link: CarLink,
): NetworkSettings.ConnectionMode = when (override) {
    NetworkSettings.ConnectionMode.AUTO ->
        if (link == CarLink.CABLE) NetworkSettings.ConnectionMode.USB else NetworkSettings.ConnectionMode.WIRELESS
    else -> override
}

/**
 * LAN mode: phone and head unit on the same Wi-Fi network (home router,
 * hotspot, MiFi). The car's IP changes per network, so it is discovered each
 * time instead of remembered.
 */
fun startLan(context: Context) {
    context.startForegroundService(
        Intent(context, UsbLinkForegroundService::class.java).setAction(UsbLinkForegroundService.ACTION_START_LAN),
    )
}

/**
 * [keepAa] is true for the ring tap while CONNECTED: the car link is dropped
 * but the loopback AA session stays up for the next connect (car menu, reverse
 * camera, or a network move). Stopping a search still ends the service fully.
 */
internal fun stopLink(context: Context, keepAa: Boolean = false) {
    val action =
        if (keepAa) UsbLinkForegroundService.ACTION_DISCONNECT
        else UsbLinkForegroundService.ACTION_STOP
    val intent = Intent(context, UsbLinkForegroundService::class.java).setAction(action)
    if (ServiceStartApi.requiresForeground(action)) {
        context.startForegroundService(intent)
    } else {
        context.startService(intent)
    }
}

/** True when BLUETOOTH_CONNECT can be checked/granted (API 31+). Below API 31 it is treated as granted. */
internal fun hasBluetoothConnect(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.BLUETOOTH_CONNECT,
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

/** Opens the system settings for one guided-flow step; false when nothing could be opened. */
internal fun openPrereqSettings(step: PrereqStep, context: Context): Boolean = when (step) {
    PrereqStep.SERVER -> AndroidAutoServer.openSettings(context)
    PrereqStep.NETWORK -> {
        NetworkSettings.openHotspotSettings(context)
        true
    }
    PrereqStep.BLUETOOTH -> {
        NetworkSettings.openBluetoothSettings(context)
        true
    }
}

internal data class HomeConnectivity(
    val detectedMode: LanNetworkMode,
    val hotspotEnabled: Boolean,
    val bluetoothEnabled: Boolean,
    val wifiEnabled: Boolean,
    val connectionMode: NetworkSettings.ConnectionMode,
    val modeReady: Boolean,
    val usbMode: Boolean,
)

@Composable
internal fun rememberHomeConnectivity(context: Context, connection: ConnectionSnapshot): HomeConnectivity {
    val connectivity = rememberConnectivityState()
    val connectionMode = resolveConnectionMode(NetworkSettings.connectionModeOverride(context), connection.link)
    val modeReady = connectivity.detectedMode != LanNetworkMode.NONE
    val usbMode = connectionMode == NetworkSettings.ConnectionMode.USB
    return HomeConnectivity(
        detectedMode = connectivity.detectedMode,
        hotspotEnabled = connectivity.hotspotEnabled,
        bluetoothEnabled = connectivity.bluetoothEnabled,
        wifiEnabled = connectivity.wifiEnabled,
        connectionMode = connectionMode,
        modeReady = modeReady,
        usbMode = usbMode,
    )
}

@Composable
internal fun rememberStartConnect(context: Context, mockMode: Boolean): () -> Unit =
    remember(context, mockMode) {
        {
            DiagnosticLogger(context, "ui").log("start connect (mock=$mockMode)")
            if (mockMode) {
                MockLinkSessionHolder.sawServerRunning = false
                MockLinkSessionHolder.state = HomeState.SEARCHING
            } else {
                startLan(context)
            }
        }
    }

/** Helper result for the connect/disconnect button: click action + content description resource. */
internal data class ConnectDisconnectControl(
    val onClick: () -> Unit,
    val contentDescriptionRes: Int,
)

/** Builds the shared connect/disconnect action for the Home, dashboard, and HUD remote screens.
 *
 * Busy wireless phases use [CONNECT_BUSY_PHASES]. In mock mode the start action
 * goes through [rememberStartConnect] so `MockLinkSessionHolder.sawServerRunning`
 * is reset correctly (it is not assigned to `state` directly, which could end the
 * next mock session by accident).
 */
@Composable
internal fun rememberConnectDisconnectControl(
    context: Context,
    mockMode: Boolean,
    connection: ConnectionSnapshot,
): ConnectDisconnectControl {
    val startConnect = rememberStartConnect(context, mockMode)
    return remember(context, mockMode, connection.phase, connection.wireless) {
        val connectDisconnectOnClick: () -> Unit = {
            if (mockMode && MockLinkSessionHolder.state != null) {
                val s = MockLinkSessionHolder.state
                if (s == HomeState.SEARCHING || s == HomeState.CONNECTING || s == HomeState.CONNECTED) {
                    MockLinkSessionHolder.state = null
                } else {
                    startConnect()
                }
            } else if (connection.phase.isCarConnected() || connection.wireless in CONNECT_BUSY_PHASES) {
                stopLink(context, keepAa = connection.phase.isCarConnected())
            } else {
                startConnect()
            }
        }
        ConnectDisconnectControl(
            onClick = connectDisconnectOnClick,
            contentDescriptionRes = connectDisconnectContentDescriptionRes(mockMode, connection),
        )
    }
}

/** Content description untuk tombol connect/putuskan menurut fase mock dan sambungan nyata. */
private fun connectDisconnectContentDescriptionRes(mockMode: Boolean, connection: ConnectionSnapshot): Int =
    if (mockMode && MockLinkSessionHolder.state != null) {
        when (MockLinkSessionHolder.state) {
            HomeState.SEARCHING, HomeState.CONNECTING -> R.string.ring_searching
            HomeState.CONNECTED -> R.string.ring_connected
            else -> R.string.ring_ready
        }
    } else if (connection.phase.isCarConnected()) {
        R.string.ring_connected
    } else if (connection.wireless in CONNECT_BUSY_PHASES) {
        R.string.ring_searching
    } else {
        R.string.ring_ready
    }
