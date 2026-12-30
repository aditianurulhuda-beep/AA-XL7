package dev.caraalink.ui

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.aditixl7.R
import dev.caraalink.aa.AaSessionProbe
import dev.caraalink.aa.AndroidAutoServer
import dev.caraalink.aa.ProbeFailure
import dev.caraalink.aa.ProbeStage
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.diagnostics.DiagnosisAction
import dev.caraalink.diagnostics.DiagnosisInputs
import dev.caraalink.wireless.LanNetworkMode
import kotlinx.coroutines.delay

private const val VIDEO_START_STALL_MS = 15_000L
private const val MS_PER_SECOND = 1_000L
private const val AA_PACKAGE = "com.google.android.projection.gearhead"

internal data class HomeSelfDiagnosisArgs(
    val context: Context,
    val displayState: HomeState,
    val serverRunning: Boolean,
    val usbMode: Boolean,
    val detectedMode: LanNetworkMode,
    val bluetoothEnabled: Boolean,
    val wifiEnabled: Boolean,
    val connection: ConnectionSnapshot,
    val onRetry: () -> Unit,
)

/**
 * Self-diagnosis overlay for Home: opens by itself on NOT_FOUND or when the
 * link is up but Android Auto has not sent video yet, and via the "Check" button.
 */
@Composable
internal fun HomeSelfDiagnosis(args: HomeSelfDiagnosisArgs) {
    val context = args.context
    var showDiagnosis by remember { mutableStateOf(false) }
    var connectStartedAtMs by remember { mutableLongStateOf(0L) }

    TrackConnectStart(
        displayState = args.displayState,
        currentStart = connectStartedAtMs,
        setStart = { connectStartedAtMs = it },
        onNotFound = { showDiagnosis = true },
    )

    val aaProbe = AaSessionProbe.active
    val aaSessionActive = aaProbe?.isConnectionActive ?: false
    val aaHasReceivedVideo = aaProbe?.hasReceivedVideo ?: false

    WatchStalledStart(
        displayState = args.displayState,
        aaSessionActive = aaSessionActive,
        aaHasReceivedVideo = aaHasReceivedVideo,
        connectStartedAtMs = connectStartedAtMs,
        onStalled = { showDiagnosis = true },
    )

    val inputs = DiagnosisInputs(
        serverRunning = args.serverRunning,
        aaPackageInstalled = isAndroidAutoInstalled(context),
        usbMode = args.usbMode,
        wireless = !args.usbMode,
        detectedMode = args.detectedMode,
        bluetoothEnabled = args.bluetoothEnabled,
        wifiEnabled = args.wifiEnabled,
        linkPhase = args.connection.phase,
        wirelessPhase = args.connection.wireless,
        aaSessionActive = aaSessionActive,
        aaHasReceivedVideo = aaHasReceivedVideo,
        aaStage = aaProbe?.lastAttemptStage ?: ProbeStage.CONNECT,
        aaFailure = aaProbe?.lastAttemptFailure ?: ProbeFailure.NONE,
        recoveryAction = null,
        secondsSinceConnect = elapsedSeconds(connectStartedAtMs),
        lastError = args.connection.lastError,
    )

    Box(Modifier.fillMaxSize()) {
        TextButton(
            onClick = { showDiagnosis = true },
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
        ) {
            Text(stringResource(R.string.diag_run))
        }
        if (showDiagnosis) {
            SelfDiagnosisDialog(
                inputs = inputs,
                onDismiss = { showDiagnosis = false },
                onAction = { action ->
                    showDiagnosis = false
                    handleDiagnosisAction(action, context, args.onRetry)
                },
            )
        }
    }
}

private fun elapsedSeconds(connectStartedAtMs: Long): Int {
    if (connectStartedAtMs <= 0L) return 0
    return ((SystemClock.elapsedRealtime() - connectStartedAtMs) / MS_PER_SECOND).toInt()
}

private fun isAndroidAutoInstalled(context: Context): Boolean =
    runCatching { context.packageManager.getPackageInfo(AA_PACKAGE, 0) }.isSuccess

private fun handleDiagnosisAction(action: DiagnosisAction, context: Context, onRetry: () -> Unit) {
    when (action) {
        DiagnosisAction.OPEN_AA_SETTINGS -> AndroidAutoServer.openSettings(context)
        DiagnosisAction.OPEN_WIFI_SETTINGS ->
            context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        DiagnosisAction.OPEN_BLUETOOTH_SETTINGS ->
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        DiagnosisAction.RETRY_CONNECT -> onRetry()
        DiagnosisAction.RESTART_AA_SERVER -> AndroidAutoServer.openSettings(context)
        DiagnosisAction.SEND_LOGS, DiagnosisAction.WAIT, DiagnosisAction.NONE -> Unit
    }
}

@Composable
private fun TrackConnectStart(
    displayState: HomeState,
    currentStart: Long,
    setStart: (Long) -> Unit,
    onNotFound: () -> Unit,
) {
    LaunchedEffect(displayState, currentStart) {
        val active = displayState == HomeState.SEARCHING ||
            displayState == HomeState.CONNECTING ||
            displayState == HomeState.CONNECTED
        if (active) {
            if (currentStart == 0L) {
                setStart(SystemClock.elapsedRealtime())
            }
        } else {
            setStart(0L)
        }
        if (displayState == HomeState.NOT_FOUND) {
            onNotFound()
        }
    }
}

@Composable
private fun WatchStalledStart(
    displayState: HomeState,
    aaSessionActive: Boolean,
    aaHasReceivedVideo: Boolean,
    connectStartedAtMs: Long,
    onStalled: () -> Unit,
) {
    LaunchedEffect(displayState, aaSessionActive, aaHasReceivedVideo, connectStartedAtMs) {
        if (displayState != HomeState.CONNECTED) return@LaunchedEffect
        if (!aaSessionActive) return@LaunchedEffect
        if (aaHasReceivedVideo) return@LaunchedEffect
        if (connectStartedAtMs <= 0L) return@LaunchedEffect
        val remaining = VIDEO_START_STALL_MS - (SystemClock.elapsedRealtime() - connectStartedAtMs)
        if (remaining > 0L) delay(remaining)
        onStalled()
    }
}
