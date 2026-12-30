package dev.caraalink.ui

import android.content.Context
import android.content.res.Configuration

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.StateFlow

import dev.aditixl7.R
import dev.caraalink.settings.DebugSettings
import dev.caraalink.settings.NetworkSettings

/** Perintah CONNECT yang datang bersamaan: apakah ada dan kapan tiba. */
data class ConnectCommand(val requested: Boolean = false, val atMs: Long = 0L)

@Composable
fun HomeScreen(
    args: HomeScreenArgs,
) {
    val onOpenSettings = args.onOpenSettings
    val onPermissionsRevoked = args.onPermissionsRevoked
    val primaryModeActions = args.primaryModeActions
    val onMirrorEnabledChange = args.onMirrorEnabledChange
    val connectCommand = args.connectCommand
    val onConnectConsumed = args.onConnectConsumed
    val context = LocalContext.current
    val connectRequested = connectCommand.requested
    val connectRequestedAtMs = connectCommand.atMs
    val env = linkEnvironment()
    val serverRunningState = args.serverRunningState ?: rememberServerRunning()
    val serverRunning: Boolean = serverRunningState == true
    val connection = rememberConnection()
    val speedProvider = remember(context) { SpeedProvider(context) }
    val carConnected = connection.phase.isCarConnected()
    val state = homeState(serverRunning, carConnected, connection.wireless)
    val mockMode = DebugSettings.mockMode(context)
    var showTurnOffServerPrompt by remember { mutableStateOf(false) }
    var showDiagnosis by remember { mutableStateOf(false) }
    val homeConnectivity = rememberHomeConnectivity(context, connection)
    val detectedMode = homeConnectivity.detectedMode
    val hotspotEnabled = homeConnectivity.hotspotEnabled
    val bluetoothEnabled = homeConnectivity.bluetoothEnabled
    val wifiEnabled = homeConnectivity.wifiEnabled
    val connectionMode = homeConnectivity.connectionMode
    val modeReady = homeConnectivity.modeReady
    val usbMode = homeConnectivity.usbMode
    val allPrereqsReady = homePrereqsReady(
        serverRunning = serverRunning,
        modeReady = modeReady,
        bluetoothEnabled = NetworkSettings.isBluetoothEnabled(context),
        usbMode = usbMode,
    )
    val missingPrereqs = homeMissingPrereqs(serverRunning, usbMode, modeReady, context)
    // Simulated head-unit link (debug mock mode only). While a mock session
    // is active it alone decides SEARCHING/CONNECTING/CONNECTED; with none,
    // Home shows the real state. Nothing else is faked: server polling, LAN
    // detection, the tiles, the prerequisite flow and deep-link validation
    // all keep their real values and gating, exactly as without mock mode.
    // The session lives in MockLinkSessionHolder so it survives navigating
    // away from Home, like the real link persists in its service.
    val mockSessionState = MockLinkSessionHolder.state
    HomeMockSessionEffects(mockMode, mockSessionState, serverRunningState)
    val mockSessionActive = mockMode && mockSessionState != null
    val startConnect = rememberStartConnect(context, mockMode)
    val displayState = displayHomeState(state, mockSessionState?.takeIf { mockSessionActive })
    // In mock mode the mock session also drives the speedometer: SpeedProvider
    // runs its simulated speed loop when mock mode is on, so the home ring can
    // be verified without a real link or GPS fix.
    val speedFlowState = if (mockSessionActive) displayState else state
    val speedKmhFlow = rememberSpeedFlow(speedFlowState, speedProvider)
    val currentStartConnect by rememberUpdatedState(startConnect)
    var hotspotHint by remember { mutableStateOf(false) }
    val prereqFlow = rememberPrereqFlow(startConnect) { hotspotHint = true }

    HomeScreenSideEffects(
        HomeScreenSideEffectsArgs(
            context = context,
            env = env,
            displayState = displayState,
            hotspotEnabled = hotspotEnabled,
            hotspotHint = hotspotHint,
            setHotspotHint = { hotspotHint = it },
            allPrereqsReady = allPrereqsReady,
            currentStartConnect = currentStartConnect,
            onPermissionsRevoked = onPermissionsRevoked,
            connectRequested = connectRequested,
            connectRequestedAtMs = connectRequestedAtMs,
            prereqFlow = prereqFlow,
            onConnectConsumed = onConnectConsumed,
        ),
    )

    val searchName = stringResource(R.string.nearby_your_car)

    val onRingTap = rememberHomeRingTap(
        HomeRingTapContext(
            context = context,
            modeReady = modeReady,
            serverRunning = serverRunning,
            prereqFlow = prereqFlow,
            mockSessionActive = mockSessionActive,
            currentStartConnect = currentStartConnect,
            allPrereqsReady = allPrereqsReady,
            setHotspotHint = { hotspotHint = it },
            setShowTurnOffServerPrompt = { showTurnOffServerPrompt = it },
        ),
    )
    val homeTitle = homeTitle(displayState, searchName, connection, context)
    val missingText = homeMissingText(displayState, allPrereqsReady, missingPrereqs)
    val hintRes = homeHintRes(
        HomeHintParams(
            displayState = displayState,
            serverRunning = serverRunning,
            hotspotEnabled = hotspotEnabled,
            bluetoothEnabled = bluetoothEnabled,
            connection = connection,
            mockSessionActive = mockSessionActive,
            connectionMode = connectionMode,
            detectedMode = detectedMode,
        ),
    )

    val modeTilesUi = homeModeTilesUi(
        HomeModeTilesParams(
            connectionMode = connectionMode,
            detectedMode = detectedMode,
            serverRunning = serverRunning,
            hotspotEnabled = hotspotEnabled,
            bluetoothEnabled = bluetoothEnabled,
            wifiEnabled = wifiEnabled,
            showTurnOffServerPrompt = showTurnOffServerPrompt,
            onRetry = currentStartConnect,
            onDismissTurnOffPrompt = { showTurnOffServerPrompt = false },
        ),
    )

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val layout = HomeLayoutParams(
        modeTilesUi = modeTilesUi,
        displayState = displayState,
        missingText = missingText,
        hotspotHint = hotspotHint,
        homeTitle = homeTitle,
        onRingTap = onRingTap,
        hintRes = hintRes,
        connection = connection,
        speedKmhFlow = speedKmhFlow,
        onOpenSettings = onOpenSettings,
        primaryModeActions = primaryModeActions,
        onMirrorEnabledChange = onMirrorEnabledChange,
        onOpenSelfDiagnosis = { showDiagnosis = true },
    )
    Box(Modifier.fillMaxSize()) {
        HomeScreenContent(layout, isLandscape)
        HomeSelfDiagnosis(
            HomeSelfDiagnosisArgs(
                context = context,
                displayState = displayState,
                serverRunning = serverRunning,
                usbMode = usbMode,
                detectedMode = detectedMode,
                bluetoothEnabled = bluetoothEnabled,
                wifiEnabled = wifiEnabled,
                connection = connection,
                onRetry = currentStartConnect,
                showDiagnosis = showDiagnosis,
                onShowDiagnosisChange = { showDiagnosis = it },
            ),
        )
    }
}

/**
 * Starts [speedProvider] only while [state] is [HomeState.CONNECTED] and the
 * lifecycle is started, returning its speed flow so the home ring can show it.
 * When not connected the flow is `null` and the ring falls back to the status
 * ring. This keeps the idle home screen from running a high-accuracy GPS fix
 * all the time. The caller passes the effective state: in mock mode that is
 * the mock display state, so the simulated speed loop can run without a real
 * link or GPS fix.
 */
@Composable
fun rememberSpeedFlow(
    state: HomeState,
    speedProvider: SpeedProvider,
): StateFlow<Float>? {
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    DisposableEffect(state, lifecycle, speedProvider) {
        if (state != HomeState.CONNECTED) {
            return@DisposableEffect onDispose { }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> speedProvider.start()
                Lifecycle.Event.ON_STOP -> speedProvider.stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            speedProvider.start()
        }
        onDispose {
            lifecycle.removeObserver(observer)
            speedProvider.stop()
        }
    }

    return if (state == HomeState.CONNECTED) speedProvider.speedKmh else null
}

internal data class HomeScreenSideEffectsArgs(
    val context: Context,
    val env: LinkEnvironment,
    val displayState: HomeState,
    val hotspotEnabled: Boolean,
    val hotspotHint: Boolean,
    val setHotspotHint: (Boolean) -> Unit,
    val allPrereqsReady: Boolean,
    val currentStartConnect: () -> Unit,
    val onPermissionsRevoked: () -> Unit,
    val connectRequested: Boolean,
    val connectRequestedAtMs: Long,
    val prereqFlow: PrereqFlowState,
    val onConnectConsumed: () -> Unit,
)
