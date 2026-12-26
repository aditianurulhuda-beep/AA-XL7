package dev.caraalink.ui

import dev.caraalink.settings.NetworkSettings
import dev.caraalink.wireless.LanNetworkMode
import dev.caraalink.wireless.LanNetworkModeDetector

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.CancellationException
import android.os.SystemClock
import dev.caraalink.connection.ConnectionPhase

@Composable
internal fun HomeDeepLinkHandler(
    connectRequested: Boolean,
    connectRequestedAtMs: Long,
    args: HomeDeepLinkArgs,
) {
    LaunchedEffect(connectRequested, connectRequestedAtMs) {
        if (!connectRequested) return@LaunchedEffect
        // Consume only after validation, synchronously at the end: flipping
        // the effect key mid-suspension would cancel this coroutine before
        // the (already consumed) command could act. The block after the
        // server check contains no suspension point, so it cannot be
        // cancelled halfway.
        val freshServer = try {
            args.env.serverRunning()
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: Throwable) {
            Log.w("HomeScreen", "connect deep-link server check failed", ignored)
            false
        }
        val ageMs = if (connectRequestedAtMs == 0L) {
            0L
        } else {
            SystemClock.elapsedRealtime() - connectRequestedAtMs
        }
        // Judge actionability from the live snapshot, not the polled
        // displayState captured when this effect launched (it lags the
        // server poll and can still say READY mid-search), and not via
        // homeState() (its server-first precedence would call a streaming
        // link READY when the fresh probe momentarily misses).
        val live = args.env.snapshot()
        val actionable = !live.phase.isCarConnected() &&
            live.wireless !in CONNECT_BUSY_PHASES &&
            MockLinkSessionHolder.state == null
        if (shouldHonorConnectCommand(ageMs) && actionable) {
            val freshReady = freshServer &&
                LanNetworkModeDetector.detect(args.context) != LanNetworkMode.NONE &&
                runCatching { NetworkSettings.isBluetoothEnabled(args.context) }.getOrDefault(false)
            if (freshReady) {
                args.currentStartConnect()
            } else {
                args.prereqFlow.connectAfterPrereqs = true
                args.prereqFlow.start(false, args.context)
            }
        }
        args.onConnectConsumed()
    }
}

internal data class HomeDeepLinkArgs(
    val env: LinkEnvironment,
    val context: Context,
    val currentStartConnect: () -> Unit,
    val prereqFlow: PrereqFlowState,
    val onConnectConsumed: () -> Unit,
)
