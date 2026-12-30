package dev.caraalink.service

import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbManager
import android.os.Handler
import android.util.Log
import androidx.core.content.IntentCompat
import dev.caraalink.connection.CarLink
import dev.caraalink.connection.ConnectionPhase
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.connection.ConnectionStateHolder
import dev.caraalink.connection.WirelessPhase
import dev.caraalink.diagnostics.AdbHandshakeProbe
import dev.caraalink.diagnostics.UsbSnifferDiagnostic
import dev.caraalink.link.CarSession
import dev.caraalink.link.TransportEnd

/**
 * Owns the USB (cable) side of the foreground service: the accessory-start
 * preamble, sniffing/ADB probes, the cable [CarSession], the transport
 * reconnect scheduler and the "fresh ERROR stops the service" rule.
 *
 * Extracted from [UsbLinkForegroundService] so the service keeps the
 * foreground/wireless/teardown orchestration while the cable lifecycle lives
 * here. The service is the [Host] for the mutable session slot and the
 * service-lifecycle callbacks.
 */
internal class UsbAccessoryStarter(
    private val context: Context,
    private val handler: Handler,
    private val host: Host,
    private val usbMetrics: UsbMetrics,
    private val foregroundPolicy: ForegroundTypePolicy,
    private val receivers: UsbLinkReceiver,
) {
    /** What the starter needs from the owning foreground service. */
    interface Host {
        /** The service's current CarSession slot (shared with the wireless path). */
        var currentSession: CarSession?

        /** Whether the service is stopping. */
        var isStopping: Boolean

        fun acquireWakeLock()
        fun releaseWakeLock()

        /** Stops the service with the shared teardown (session/diagnostics/reconnect). */
        fun stopSelfCleanly()

        /** Stops without teardown; preserves the permission-lapse path. */
        fun stopSelfOnly()

        /** Drops any wireless session before a cable session starts. */
        fun closeWireless(disconnect: Boolean)

        /** The service's session factory (keepAndroidAuto=false for cable). */
        fun createUsbSession(
            accessory: UsbAccessory,
            onEnded: (CarSession, String, TransportEnd) -> Unit,
        ): CarSession
    }

    private var pendingAccessory: UsbAccessory? = null
    private var sniffer: UsbSnifferDiagnostic? = null
    private var adbProbe: AdbHandshakeProbe? = null

    private val reconnectScheduler = TransportReconnectScheduler(
        handler,
        isStopping = { host.isStopping },
        onRetry = { accessory ->
            usbMetrics.recordRetryAttempt()
            beginSession(accessory)
        },
        onGiveUp = { host.stopSelfCleanly() },
    )

    private var lastPhase: ConnectionPhase? = ConnectionStateHolder.snapshot.phase

    /**
     * Handles the three cable entry points (sniffer, ADB probe, session) after
     * the common preamble: accessory extraction, wireless teardown, detach
     * timer cancel, backoff reset and foreground start.
     */
    fun handleStart(intent: Intent, recordUsbAttempt: Boolean) {
        val accessory = IntentCompat.getParcelableExtra(
            intent,
            UsbManager.EXTRA_ACCESSORY,
            UsbAccessory::class.java,
        )
        if (accessory == null) {
            Log.w(TAG, "handleStart: ${intent.action} with no EXTRA_ACCESSORY")
            return
        }
        Log.i(TAG, "handleStart: ${intent.action} with accessory=${accessory.manufacturer}/${accessory.model}")
        pendingAccessory = accessory
        // The cable wins: drop any wireless search before the cable session starts.
        host.closeWireless(disconnect = true)
        receivers.cancelDetachStop()
        // A fresh connect request from outside (user action, accessory attach)
        // -- not an internal transport-failure retry -- so the backoff/stop
        // state from any earlier reconnect attempt no longer applies.
        reconnectScheduler.reset()
        host.isStopping = false
        // CRASH SEEN ON REAL HARDWARE (claude/roadmap.md): starting a
        // connectedDevice-typed foreground service throws SecurityException
        // once the accessory's permission grant has lapsed (e.g. it was
        // unplugged between the intent being sent and this running). Don't
        // let that take the whole app down.
        val started = try {
            foregroundPolicy.startSession()
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "startForeground(connectedDevice) refused -- accessory permission likely lapsed", e)
            ConnectionStateHolder.update {
                it.copy(phase = ConnectionPhase.ERROR, lastError = "No USB accessory permission")
            }
            host.stopSelfOnly()
            false
        }
        if (!started) return
        host.acquireWakeLock()
        if (recordUsbAttempt) {
            usbMetrics.beginAttempt(ConnectionStateHolder.snapshot, recordAttempt = true)
        }
        when (intent.action) {
            UsbLinkForegroundService.ACTION_START_SNIFFER -> beginSniffing(accessory)
            UsbLinkForegroundService.ACTION_START_ADB_PROBE -> beginAdbProbe(accessory)
            UsbLinkForegroundService.ACTION_START_SESSION -> beginSession(accessory)
            else -> Log.w(TAG, "handleStart: unexpected action ${intent.action}")
        }
    }

    /**
     * Level 2 full rebuild for cable: start a fresh cable CarSession with the
     * same accessory. beginSession() replaces the service's current session and
     * ignores the old one's end callback, so the replacement does not stop the
     * service under itself.
     */
    fun restartForRecovery(reason: String) {
        val accessory = pendingAccessory ?: return
        if (host.isStopping) return
        Log.i(TAG, "full recovery rebuild ($reason): restarting cable session")
        usbMetrics.recordRetryAttempt()
        host.closeWireless(disconnect = true)
        reconnectScheduler.reset()
        host.isStopping = false
        beginSession(accessory)
    }

    private fun beginSniffing(accessory: UsbAccessory) {
        Log.i(TAG, "beginSniffing: ${accessory.manufacturer}/${accessory.model}")
        stopDiagnostics()
        val s = UsbSnifferDiagnostic(context)
        sniffer = s
        s.start(accessory)
    }

    private fun beginAdbProbe(accessory: UsbAccessory) {
        Log.i(TAG, "beginAdbProbe: ${accessory.manufacturer}/${accessory.model}")
        stopDiagnostics()
        val p = AdbHandshakeProbe(context)
        adbProbe = p
        p.start(accessory)
    }

    private fun stopDiagnostics() {
        sniffer?.stop()
        adbProbe?.stop()
        sniffer = null
        adbProbe = null
    }

    private fun beginSession(accessory: UsbAccessory) {
        // Stop a wireless session while link is still WIRELESS, so its ERROR
        // can't stop the service. It keeps Android Auto running, and the cable
        // session attaches to it (openAndroidAuto).
        if (ConnectionStateHolder.snapshot.link == CarLink.WIRELESS) {
            host.currentSession?.stop()
            host.currentSession = null
        }
        ConnectionStateHolder.update {
            it.copy(link = CarLink.CABLE, wireless = WirelessPhase.IDLE, suggestion = null)
        }
        Log.i(TAG, "beginSession: ${accessory.manufacturer}/${accessory.model}")
        stopDiagnostics()
        host.currentSession?.stop()
        val s = host.createUsbSession(accessory) { endedSession, reason, end ->
            handler.post {
                Log.i(TAG, "session ended: $reason")
                // A replaced session's end must not stop the service under the new one.
                if (host.currentSession !== endedSession) return@post
                host.currentSession = null
                if (!host.isStopping && end.isIoFailure && pendingAccessory != null) {
                    scheduleTransportReconnect()
                } else {
                    host.stopSelfCleanly()
                }
            }
        }
        host.currentSession = s
        if (!s.start()) {
            ConnectionStateHolder.update {
                it.copy(phase = ConnectionPhase.ERROR, lastError = "openAccessory() returned null")
            }
            host.currentSession = null
            // openAccessory() can fail this way for a beat right after a
            // physical USB-C reconnect (uevent port0-partner "add" lands a
            // few hundred ms before the accessory is actually openable) --
            // confirmed live: a reconnect attempt landed here mid-retry
            // sequence and this unconditionally called stopSelfCleanly(),
            // throwing away the remaining retry budget even though the
            // accessory physically came back ~4s later. Route through the
            // same retry path as a transport read/write failure instead of
            // giving up on the first miss.
            if (!host.isStopping && pendingAccessory != null) {
                scheduleTransportReconnect()
            } else {
                host.stopSelfCleanly()
            }
        }
    }

    private fun scheduleTransportReconnect() {
        pendingAccessory?.let { reconnectScheduler.schedule(it) }
    }

    /** Resets the cable backoff when any link reaches STREAMING. */
    fun onLinkStreaming() {
        reconnectScheduler.reset()
    }

    /**
     * Pure terminal rule applied to snapshot transitions: a fresh non-wireless
     * ERROR stops the service only when no live session can reopen it.
     */
    fun maybeScheduleReconnect(snapshot: ConnectionSnapshot) {
        val previous = lastPhase
        lastPhase = snapshot.phase
        // Wireless runs its own reconnect window; a cable session's end callback
        // reopens or stops, so stopping here must not preempt a live reopen.
        if (!shouldStopService(previous, snapshot, host.currentSession != null)) return
        host.stopSelfCleanly()
    }

    /** Stops the cable session, diagnostics and any pending reconnect. */
    fun shutdown() {
        reconnectScheduler.cancel()
        stopDiagnostics()
        host.currentSession?.stop()
        host.currentSession = null
    }

    /** Stops the current cable session (used by ACTION_DISCONNECT). */
    fun stopSession() {
        host.currentSession?.stop()
        host.currentSession = null
    }

    companion object {
        private const val TAG = "UsbAccessoryStarter"

        /** A session that just failed stops the service; a leftover ERROR seen by a later update must not. */
        internal fun shouldStopOnError(previous: ConnectionPhase?, snapshot: ConnectionSnapshot): Boolean =
            snapshot.phase == ConnectionPhase.ERROR &&
                previous != ConnectionPhase.ERROR &&
                snapshot.link != CarLink.WIRELESS

        /**
         * Pure terminal rule: a fresh non-wireless ERROR stops the service only
         * when no live session can reopen it. Split out so the snapshot callback
         * stays a thin state-machine wrapper and the rule is unit-testable.
         */
        internal fun shouldStopService(
            previous: ConnectionPhase?,
            snapshot: ConnectionSnapshot,
            hasSession: Boolean,
        ): Boolean = shouldStopOnError(previous, snapshot) && !hasSession
    }
}
