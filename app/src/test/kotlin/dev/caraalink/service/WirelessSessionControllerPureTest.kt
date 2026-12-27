package dev.caraalink.service

import dev.caraalink.link.TransportEnd
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WirelessSessionControllerPureTest {
    @Test
    fun rescanOnDropOnlyWhenNeverStreamed() {
        assertTrue(shouldRescanOnDrop(streamed = false))
        assertFalse(shouldRescanOnDrop(streamed = true))
    }

    @Test
    fun autoReconnectRequiresStreamedIoFailureAndLanReady() {
        assertTrue(canAutoReconnect(TransportEnd.IO_FAILURE, streamed = true, lanReady = true))
        assertTrue(canAutoReconnect(TransportEnd.WATCHDOG, streamed = true, lanReady = true))
        assertFalse(canAutoReconnect(TransportEnd.IO_FAILURE, streamed = false, lanReady = true))
        assertFalse(canAutoReconnect(TransportEnd.IO_FAILURE, streamed = true, lanReady = false))
        assertFalse(canAutoReconnect(TransportEnd.USER_STOP, streamed = true, lanReady = true))
        assertFalse(canAutoReconnect(TransportEnd.CAR_CLOSED, streamed = true, lanReady = true))
    }
}
