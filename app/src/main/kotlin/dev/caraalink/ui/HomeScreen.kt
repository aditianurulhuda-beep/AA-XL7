package dev.caraalink.ui

import dev.caraalink.settings.NetworkSettings
import dev.caraalink.settings.DebugSettings
import dev.caraalink.settings.AppearanceSettings

import android.content.Context
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import android.content.res.Configuration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.aditixl7.R
import dev.caraalink.connection.CarLink
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.connection.ConnectionStateHolder
import dev.caraalink.connection.ConnectionPhase
import dev.caraalink.connection.WirelessPhase
import dev.caraalink.diagnostics.ConnectionMetrics
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.ui.theme.Dash
import dev.caraalink.wireless.LanNetworkMode
import dev.caraalink.wireless.WifiGateway
import dev.caraalink.wireless.LanNetworkModeDetector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import android.net.wifi.WifiManager
import android.os.SystemClock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedIconButton

/** Perintah CONNECT yang datang bersamaan: apakah ada dan kapan tiba. */
data class ConnectCommand(val requested: Boolean = false, val atMs: Long = 0L)

@OptIn(ExperimentalMaterial3Api::class)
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
    val serverRunningState = rememberServerRunning()
    val serverRunning: Boolean = serverRunningState == true
    val connection = rememberConnection()
    val carConnected = connection.phase.isCarConnected()
    val state = homeState(serverRunning, carConnected, connection.wireless)
    val mockMode = DebugSettings.mockMode(context)
    var showTurnOffServerPrompt by remember { mutableStateOf(false) }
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
        onOpenSettings = onOpenSettings,
        primaryModeActions = primaryModeActions,
        onMirrorEnabledChange = onMirrorEnabledChange,
    )
    HomeScreenContent(layout, isLandscape)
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



