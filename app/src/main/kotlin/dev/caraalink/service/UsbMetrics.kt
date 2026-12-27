package dev.caraalink.service

import android.content.Context
import dev.caraalink.connection.ConnectionPhase
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.connection.WirelessPhase
import dev.caraalink.diagnostics.ConnectionMetrics
import dev.caraalink.diagnostics.TransportKind

/**
 * USB attempt metrics plus the "armed" gate that decides whether a cable
 * STREAMING snapshot belongs to the current USB attempt.
 *
 * The gate must not be credited by a cable session replacing a streaming
 * wireless one that briefly retains STREAMING (~0 ms), so it is armed only
 * when the attempt starts from a non-STREAMING snapshot -- and only for real
 * USB attempts (recordAttempt = true), not diagnostics-only starts
 * (sniffer / ADB probe). It is written from snapshot listeners on arbitrary
 * caller threads.
 *
 * The pure transition decision lives in [ConnectionSnapshotProcessor]; this
 * class only owns the flag and the [ConnectionMetrics] writes. The metric
 * calls are injected as lambdas so the class is JVM-testable without
 * Robolectric.
 */
internal class UsbMetrics(
    private val context: Context,
    private val processor: ConnectionSnapshotProcessor = ConnectionSnapshotProcessor(),
    private val onAttemptStarted: () -> Unit = {
        ConnectionMetrics.recordAttemptStarted(context, TransportKind.USB, viaStandby = false)
    },
    private val onStreaming: () -> Unit = { ConnectionMetrics.recordStreaming(context) },
    private val onRetryAttempt: () -> Unit = { ConnectionMetrics.recordRetryAttempt(context) },
    private val onAttemptEnded: () -> Unit = { ConnectionMetrics.recordAttemptEnded(context) },
) {
    @Volatile
    private var armed = false

    /** Starts a USB attempt; [recordAttempt] is false for diagnostics-only starts. */
    fun beginAttempt(snapshot: ConnectionSnapshot, recordAttempt: Boolean) {
        if (recordAttempt) {
            armed = snapshot.phase != ConnectionPhase.STREAMING
            onAttemptStarted()
        }
    }

    /** Applies one snapshot to the pure processor and keeps the armed flag in sync. */
    fun process(
        snapshot: ConnectionSnapshot,
        previousPhase: ConnectionPhase?,
        previousWireless: WirelessPhase?,
    ): ConnectionSnapshotEffects {
        val (effects, newArmed) = processor.process(snapshot, previousPhase, previousWireless, armed)
        armed = newArmed
        return effects
    }

    fun recordStreaming() {
        onStreaming()
    }

    fun recordRetryAttempt() {
        onRetryAttempt()
    }

    fun recordAttemptEnded() {
        onAttemptEnded()
    }
}
