package dev.caraalink.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class TransportEndTest {

    @Test
    fun fromReasonMapsUserStop() {
        assertEquals(TransportEnd.USER_STOP, TransportEnd.fromReason("stopped by user"))
    }

    @Test
    fun fromReasonMapsWatchdog() {
        assertEquals(TransportEnd.WATCHDOG, TransportEnd.fromReason("watchdog timed out"))
    }

    @Test
    fun fromReasonMapsIoFailure() {
        assertEquals(TransportEnd.IO_FAILURE, TransportEnd.fromReason("Broken pipe"))
        assertEquals(TransportEnd.IO_FAILURE, TransportEnd.fromReason("connection reset by peer"))
        assertEquals(TransportEnd.IO_FAILURE, TransportEnd.fromReason("read failed: eof"))
    }

    @Test
    fun fromReasonMapsCarClosed() {
        assertEquals(TransportEnd.CAR_CLOSED, TransportEnd.fromReason("car closed"))
    }

    @Test
    fun fromReasonMapsWriteFailure() {
        assertEquals(TransportEnd.WRITE_FAILURE, TransportEnd.fromReason("write failed: timeout"))
    }

    @Test
    fun fromReasonDefaultsToOther() {
        assertEquals(TransportEnd.OTHER, TransportEnd.fromReason("something else"))
    }

    @Test
    fun fromReasonMapsNetworkUnreachable() {
        assertEquals(TransportEnd.NETWORK_UNREACHABLE, TransportEnd.fromReason("No route to host"))
        assertEquals(TransportEnd.NETWORK_UNREACHABLE, TransportEnd.fromReason("ENETUNREACH (Network is unreachable)"))
        assertEquals(TransportEnd.NETWORK_UNREACHABLE, TransportEnd.fromReason("EHOSTUNREACH"))
        assertEquals(TransportEnd.NETWORK_UNREACHABLE, TransportEnd.fromReason("Network is unreachable"))
        assertEquals(TransportEnd.NETWORK_UNREACHABLE, TransportEnd.fromReason("read failed on tcp:10931: No route to host"))
    }

    @Test
    fun networkUnreachableIsIoFailureAndNetworkDrop() {
        assertTrue(TransportEnd.NETWORK_UNREACHABLE.isIoFailure)
        assertTrue(TransportEnd.NETWORK_UNREACHABLE.isNetworkUnreachable)
        assertFalse(TransportEnd.IO_FAILURE.isNetworkUnreachable)
    }

    @Test
    fun ioFailureTypesAreRetryable() {
        assertTrue(TransportEnd.IO_FAILURE.isIoFailure)
        assertTrue(TransportEnd.WRITE_FAILURE.isIoFailure)
        assertTrue(TransportEnd.WATCHDOG.isIoFailure)
    }

    @Test
    fun nonIoFailureTypesAreNotRetryable() {
        assertFalse(TransportEnd.USER_STOP.isIoFailure)
        assertFalse(TransportEnd.CAR_CLOSED.isIoFailure)
        assertFalse(TransportEnd.OTHER.isIoFailure)
    }
}