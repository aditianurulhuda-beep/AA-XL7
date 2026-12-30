package dev.caraalink.service

import android.os.Handler
import dev.caraalink.aa.AaSessionProbe
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.link.TransportEnd
import dev.caraalink.util.Threads

/**
 * Owns the background-thread teardown wait for the Android Auto probe before a
 * fresh wireless handshake, plus posting session creation back to the main
 * handler. Extracted from [WirelessSessionController], which keeps ownership of
 * the shared state and delegates the actual wait here.
 *
 * Why a dedicated thread: [WirelessSessionController.startWirelessSession] is
 * reached from `onStartCommand` on the main thread, so a 3s join there would
 * stall the UI. The teardown wait therefore runs on the `WirelessAaTeardown`
 * daemon thread and only posts the result back to the main handler.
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

    /**
     * Begin a (possibly fresh) wireless session.
     *
     * Auto-start (Bluetooth, QS tile, widget) and a network move all reach
     * this path, so a still-live AA session is reused instead of being torn
     * down; only a dead one is torn down and renegotiated. A fresh handshake
     * tears the AA probe down first because a stale socket on port 5277 leaves
     * the head unit thinking the old session is alive ("Already connected" /
     * STUCK STARTING).
     *
     * Callbacks: [onTeardownTimeout] and [onSessionEnded] run on the
     * controller's main [handler]; [onReady] runs only after
     * `startWireless()` has been called.
     */
    fun start(
        reuseAaSession: Boolean,
        onReady: () -> Unit,
        onTeardownTimeout: () -> Unit,
        onSessionEnded: (String, TransportEnd) -> Unit,
    ) {
        host.currentSession?.stop()
        host.currentSession = null
        // Cancel a still-pending start so rapid connect taps don't create
        // two sessions.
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
                // Handover: only the car link is rebuilt, the AA session lives on.
                wirelessLog.log("AA probe kept for handover -- only the car link is rebuilt")
                AaSessionProbe.active?.resumeAudio()
                true
            }
            pendingStart = null
            handler.post {
                if (host.isStopping) return@post
                // A timed-out teardown aborts instead of connecting anyway:
                // proceeding would race the still-live probe.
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

    /**
     * Cancel an AA-teardown wait that hasn't produced a session yet; otherwise
     * a stop/tap could still create a session after teardown completes.
     * Runs on whichever thread calls it; only mutates the pending runnable.
     */
    fun cancelPending() {
        pendingStart?.let { teardownHandler.removeCallbacks(it) }
        pendingStart = null
    }

    private companion object {
        /** Teardown timeout for the AA probe before a fresh wireless handshake. */
        private const val AA_PROBE_TEARDOWN_TIMEOUT_MS = 3_000L
    }
}
