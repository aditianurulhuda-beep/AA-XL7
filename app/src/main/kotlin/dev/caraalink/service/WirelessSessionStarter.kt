package dev.caraalink.service

import dev.caraalink.link.TransportEnd
import dev.caraalink.util.Threads

import android.os.Handler
import dev.caraalink.aa.AaSessionProbe
import dev.caraalink.diagnostics.DiagnosticLogger

/**
 * Owns the background-thread teardown wait for the Android Auto probe before a
 * fresh wireless handshake, plus posting session creation back to the main
 * handler. Extracted from [WirelessSessionController], which keeps ownership of
 * the shared state and delegates the actual wait here.
 */
internal class WirelessSessionStarter(
    private val handler: Handler,
    private val wirelessLog: DiagnosticLogger,
    private val host: WirelessSessionController.Host,
    private val lanMode: () -> Boolean,
) {
    private val teardownThread = Threads.startDaemonHandlerThread("WirelessAaTeardown")
    private val teardownHandler = Handler(teardownThread.looper)
    private var pendingStart: Runnable? = null

    fun start(
        reuseAaSession: Boolean,
        onReady: () -> Unit,
        onTeardownTimeout: () -> Unit,
        onSessionEnded: (String, TransportEnd) -> Unit,
    ) {
        host.currentSession?.stop()
        host.currentSession = null
        pendingStart?.let { teardownHandler.removeCallbacks(it) }
        val start = Runnable {
            val reuse = shouldReuseAaSession(reuseAaSession, AaSessionProbe.active?.isConnectionActive == true)
            val stopped = if (shouldTearDownAa(reuse)) {
                val tornDown = AaSessionProbe.stopActiveAndAwait(AA_PROBE_TEARDOWN_TIMEOUT_MS)
                wirelessLog.log(
                    "AA probe teardown ${if (tornDown) "confirmed" else "timed out"} before fresh handshake",
                )
                tornDown
            } else {
                wirelessLog.log("AA probe kept for handover -- only the car link is rebuilt")
                true
            }
            pendingStart = null
            handler.post {
                if (host.isStopping) return@post
                if (!stopped) {
                    wirelessLog.log("AA probe teardown timed out -- aborting wireless handshake")
                    onTeardownTimeout()
                    return@post
                }
                val s = host.createSession(onSessionEnded)
                host.currentSession = s
                s.startWireless(allowLan = lanMode())
                onReady()
            }
        }
        pendingStart = start
        teardownHandler.post(start)
    }

    fun cancelPending() {
        pendingStart?.let { teardownHandler.removeCallbacks(it) }
        pendingStart = null
    }

    private companion object {
        /** Teardown timeout for the AA probe before a fresh wireless handshake. */
        private const val AA_PROBE_TEARDOWN_TIMEOUT_MS = 3_000L
    }
}
