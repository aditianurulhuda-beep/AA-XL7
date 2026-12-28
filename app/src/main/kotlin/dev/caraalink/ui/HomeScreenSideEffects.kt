package dev.caraalink.ui

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import java.net.Inet4Address
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.caraalink.settings.NetworkSettings
import dev.caraalink.settings.CarBluetoothSettings


@Composable
internal fun HomeScreenSideEffects(args: HomeScreenSideEffectsArgs) {
    val context = args.context
    val env = args.env
    val displayState = args.displayState
    val hotspotEnabled = args.hotspotEnabled
    val hotspotHint = args.hotspotHint
    val setHotspotHint = args.setHotspotHint
    val currentStartConnect = args.currentStartConnect
    val onPermissionsRevoked = args.onPermissionsRevoked
    val connectRequested = args.connectRequested
    val connectRequestedAtMs = args.connectRequestedAtMs
    val prereqFlow = args.prereqFlow
    val onConnectConsumed = args.onConnectConsumed

    // Auto-start on car Bluetooth is hoisted to MainContent so it keeps
    // running on every screen (including the head unit display / Mirror
    // screen), not only while Home is composed.

    val savedAddress = CarBluetoothSettings.carBluetoothAddress(context)
    val savedName = CarBluetoothSettings.carBluetoothName(context)
    val hasBtConnect = ContextCompat.checkSelfPermission(
        context, android.Manifest.permission.BLUETOOTH_CONNECT
    ) == PackageManager.PERMISSION_GRANTED

    // Log gate state only when it changes, not on every recomposition.
    val loggedGateState = remember { mutableStateOf("") }
    val gateState = buildString {
        append(CarBluetoothSettings.autoStartOnCarBluetooth(context))
        append("|")
        append(displayState)
        append("|")
        append(hasBtConnect)
        append("|")
        append(savedAddress)
        append("|")
        append(savedName)
    }
    if (loggedGateState.value != gateState) {
        Log.i(
            "AutoStartCarBt",
            "Home composed: enabled=${CarBluetoothSettings.autoStartOnCarBluetooth(context)} " +
                "displayState=$displayState hasBtConnect=$hasBtConnect " +
                "savedAddress=$savedAddress savedName=$savedName",
        )
        loggedGateState.value = gateState
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!permissionsGranted(context)) {
                onPermissionsRevoked()
            }
        }
    }

    LaunchedEffect(displayState, hotspotEnabled, hotspotHint) {
        if (hotspotHint && (displayState == HomeState.CONNECTED || hotspotEnabled)) {
            setHotspotHint(false)
        }
    }

    // Deep-link CONNECT (QS tile fallback / retry notification): validate
    // prerequisites fresh, connect at once when ready, otherwise arm the
    // guided flow to connect when it finishes. Never starts blindly.
    HomeDeepLinkHandler(
        connectRequested = connectRequested,
        connectRequestedAtMs = connectRequestedAtMs,
        args = HomeDeepLinkArgs(
            env = env,
            context = context,
            currentStartConnect = currentStartConnect,
            prereqFlow = prereqFlow,
            onConnectConsumed = onConnectConsumed,
        ),
    )

    LaunchedEffect(displayState) {
        if (displayState == HomeState.CONNECTED && MockLinkSessionHolder.state == null) {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val g = cm?.activeNetwork?.let { cm.getLinkProperties(it) }
                ?.routes?.mapNotNull { (it.gateway as? Inet4Address)?.hostAddress }
                ?.firstOrNull()
            if (g != null) {
                NetworkSettings.setLastConnectedGateway(context, g)
            }
        }
    }
}
