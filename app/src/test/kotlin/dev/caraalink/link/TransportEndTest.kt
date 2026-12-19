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