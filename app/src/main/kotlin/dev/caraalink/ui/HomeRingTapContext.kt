package dev.caraalink.ui

import android.content.Context
import android.util.Log

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

import dev.caraalink.connection.ConnectionPhase
import dev.caraalink.connection.ConnectionStateHolder
import dev.caraalink.connection.WirelessPhase
import dev.caraalink.diagnostics.ConnectionMetrics
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.settings.NetworkSettings

internal data class HomeRingTapContext(
    val context: Context,
    val modeReady: Boolean,
    val serverRunning: Boolean,
    val prereqFlow: PrereqFlowState,
    val mockSessionActive: Boolean,
    val currentStartConnect: () -> Unit,
    val allPrereqsReady: Boolean,
    val setHotspotHint: (Boolean) -> Unit,
    val setShowTurnOffServerPrompt: (Boolean) -> Unit,
)

private fun homeRingTap(c: HomeRingTapContext): (HomeState) -> Unit = { tapped ->
    DiagnosticLogger(c.context, "ui").log("home ring tap: $tapped")
    when (tapped) {
        HomeState.READY -> {
            if (c.modeReady && c.serverRunning && NetworkSettings.isBluetoothEnabled(c.context)) {
                ConnectionMetrics.recordConnectTap(c.context)
                c.currentStartConnect()
            } else {
                c.prereqFlow.start(true, c.context)
            }
        }
        HomeState.SEARCHING, HomeState.CONNECTING -> {
            Log.i("HomeScreen", "tap stop while $tapped")
            if (c.mockSessionActive) {
                MockLinkSessionHolder.state = null
            } else {
                ConnectionStateHolder.update {
                    it.copy(phase = ConnectionPhase.DISCONNECTED, wireless = WirelessPhase.IDLE)
                }
                stopLink(c.context)
            }
        }
        HomeState.CONNECTED -> {
            if (c.mockSessionActive) {
                MockLinkSessionHolder.state = null
            } else {
                // Dropping the car link is not the end of the AA session: the
                // local session is kept for the next connect / network move.
                stopLink(c.context, keepAa = true)
            }
            c.setShowTurnOffServerPrompt(true)
        }
        HomeState.NOT_FOUND -> {
            if (!c.allPrereqsReady) {
                c.prereqFlow.start(true, c.context)
            } else if (NetworkSettings.isLanReady(c.context)) {
                ConnectionMetrics.recordConnectTap(c.context)
                c.currentStartConnect()
            } else {
                c.setHotspotHint(true)
            }
        }
        HomeState.WIFI_OFF -> Unit
    }
}

@Composable
internal fun rememberHomeRingTap(c: HomeRingTapContext): (HomeState) -> Unit = remember(
    c.context, c.modeReady, c.serverRunning, c.prereqFlow, c.mockSessionActive,
    c.currentStartConnect, c.allPrereqsReady,
) {
    homeRingTap(c)
}
