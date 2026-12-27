package dev.caraalink.service

import android.content.Context
import dev.caraalink.connection.CarLink
import dev.caraalink.connection.ConnectionPhase
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.connection.WirelessPhase
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock

/**
 * Covers the [UsbMetrics] armed gate that [UsbAccessoryStarter] owns: a real
 * USB attempt (recordAttempt = true) arms the gate from a non-STREAMING
 * snapshot, while a diagnostics-only start (recordAttempt = false) must leave
 * the flag untouched. The regression the reviewer flagged is exactly what
 * these two cases catch.
 */
class UsbMetricsTest {
    private val context: Context = mock(Context::class.java)

    private fun snapshot(
        phase: ConnectionPhase = ConnectionPhase.DISCONNECTED,
        link: CarLink = CarLink.NONE,
    ) = ConnectionSnapshot(phase = phase, link = link)

    private var attemptStarted = false

    private fun metrics() = UsbMetrics(
        context,
        onAttemptStarted = { attemptStarted = true },
        onStreaming = { },
        onRetryAttempt = { },
        onAttemptEnded = { },
    )

    @Test
    fun realUsbAttemptArmsThenStreamingRecords() {
        val m = metrics()
        attemptStarted = false
        m.beginAttempt(snapshot(ConnectionPhase.ATTACHED, CarLink.CABLE), recordAttempt = true)
        assertTrue(attemptStarted)
        // Armed: a following STREAMING snapshot records USB streaming.
        val effects = m.process(
            snapshot(ConnectionPhase.STREAMING, CarLink.CABLE),
            previousPhase = ConnectionPhase.ATTACHED,
            previousWireless = WirelessPhase.IDLE,
        )
        assertTrue(effects.recordUsbStreaming)
    }

    @Test
    fun diagnosticStartDoesNotDisarmAnArmedGate() {
        val m = metrics()
        attemptStarted = false
        // Arm the gate with a real USB attempt from a non-streaming snapshot.
        m.beginAttempt(snapshot(ConnectionPhase.ATTACHED, CarLink.CABLE), recordAttempt = true)
        assertTrue(attemptStarted)
        // Diagnostics-only start must not touch the armed flag (nor record).
        attemptStarted = false
        m.beginAttempt(snapshot(ConnectionPhase.STREAMING, CarLink.CABLE), recordAttempt = false)
        assertFalse(attemptStarted)
        // Gate still armed: STREAMING still records USB streaming.
        val effects = m.process(
            snapshot(ConnectionPhase.STREAMING, CarLink.CABLE),
            previousPhase = ConnectionPhase.ATTACHED,
            previousWireless = WirelessPhase.IDLE,
        )
        assertTrue(effects.recordUsbStreaming)
    }

    @Test
    fun notArmedStreamingDoesNotRecord() {
        val m = metrics()
        attemptStarted = false
        m.beginAttempt(snapshot(ConnectionPhase.STREAMING, CarLink.CABLE), recordAttempt = false)
        assertFalse(attemptStarted)
        val effects = m.process(
            snapshot(ConnectionPhase.STREAMING, CarLink.CABLE),
            previousPhase = ConnectionPhase.STREAMING,
            previousWireless = WirelessPhase.IDLE,
        )
        assertFalse(effects.recordUsbStreaming)
    }
}
