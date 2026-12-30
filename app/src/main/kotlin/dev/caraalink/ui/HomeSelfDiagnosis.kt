package dev.caraalink.ui

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.caraalink.aa.AaSessionProbe
import dev.caraalink.aa.AndroidAutoServer
import dev.caraalink.aa.ProbeFailure
import dev.caraalink.aa.ProbeStage
import dev.caraalink.aa.RecoveryAction
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.diagnostics.DiagnosisAction
import dev.caraalink.diagnostics.ConnectionDoctor
import dev.caraalink.diagnostics.DiagnosisInputs
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.wireless.LanNetworkMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MS_PER_SECOND = 1_000L
private const val PROBE_POLL_MS = 1_000L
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
    val showDiagnosis: Boolean,
    val onShowDiagnosisChange: (Boolean) -> Unit,
)

/**
 * Self-diagnosis overlay for Home: opens by itself on NOT_FOUND or when the
 * link is up but Android Auto has not sent video yet, and via the "Check" button.
 */
@Composable
internal fun HomeSelfDiagnosis(args: HomeSelfDiagnosisArgs) {
    val context = args.context
    val scope = rememberCoroutineScope()
    var connectStartedAtMs by remember { mutableLongStateOf(0L) }

    TrackConnectStart(
        displayState = args.displayState,
        currentStart = connectStartedAtMs,
        setStart = { connectStartedAtMs = it },
        onNotFound = { args.onShowDiagnosisChange(true) },
    )

    // Probe state lives in @Volatile fields on AaSessionProbe; observe it by
    // polling so recomposition (and WatchStalledStart) can react to flips.
    var aaSessionActive by remember { mutableStateOf(AaSessionProbe.active?.isConnectionActive ?: false) }
    var aaHasReceivedVideo by remember { mutableStateOf(AaSessionProbe.active?.hasReceivedVideo ?: false) }
    var aaStage by remember { mutableStateOf(AaSessionProbe.active?.lastAttemptStage ?: ProbeStage.CONNECT) }
    var aaFailure by remember { mutableStateOf(AaSessionProbe.active?.lastAttemptFailure ?: ProbeFailure.NONE) }
    var recoveryAction by remember { mutableStateOf(AaSessionProbe.active?.lastRecoveryAction) }

    LaunchedEffect(Unit) {
        while (true) {
            val probe = AaSessionProbe.active
            aaSessionActive = probe?.isConnectionActive ?: false
            aaHasReceivedVideo = probe?.hasReceivedVideo ?: false
            aaStage = probe?.lastAttemptStage ?: ProbeStage.CONNECT
            aaFailure = probe?.lastAttemptFailure ?: ProbeFailure.NONE
            recoveryAction = probe?.lastRecoveryAction
            kotlinx.coroutines.delay(PROBE_POLL_MS)
        }
    }

    WatchStalledStart(
        displayState = args.displayState,
        aaSessionActive = aaSessionActive,
        aaHasReceivedVideo = aaHasReceivedVideo,
        connectStartedAtMs = connectStartedAtMs,
        onStalled = { args.onShowDiagnosisChange(true) },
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
        aaStage = aaStage,
        aaFailure = aaFailure,
        recoveryAction = recoveryAction,
        secondsSinceConnect = elapsedSeconds(connectStartedAtMs),
        lastError = args.connection.lastError,
    )

    if (args.showDiagnosis) {
        SelfDiagnosisDialog(
            inputs = inputs,
            onDismiss = { args.onShowDiagnosisChange(false) },
            onAction = { action ->
                args.onShowDiagnosisChange(false)
                if (action == DiagnosisAction.SEND_LOGS) {
                    scope.launch { shareLogs(context) }
                } else {
                    handleDiagnosisAction(action, context, args.onRetry)
                }
            },
        )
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

private suspend fun shareLogs(context: Context, ioDispatcher: CoroutineDispatcher = Dispatchers.IO) {
    runCatching { withContext(ioDispatcher) { DiagnosticLogger(context, "app").shareAllLogsIntent() } }
        .onSuccess {
            context.startActivity(
                Intent.createChooser(it, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        .onFailure { Toast.makeText(context, it.toString(), Toast.LENGTH_LONG).show() }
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
        val stallMs = ConnectionDoctor.VIDEO_STALL_SECONDS * MS_PER_SECOND
        val remaining = stallMs - (SystemClock.elapsedRealtime() - connectStartedAtMs)
        if (remaining > 0L) delay(remaining)
        onStalled()
    }
}
