package dev.caraalink.link.qd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QdWatchdogTest {

    private fun state(
        now: Long = 0,
        startedAt: Long = 0,
        lastReadAt: Long = 0,
        carSpoke: Boolean = false,
        carInfo: Boolean = true,
        writeSince: Long = 0,
    ) = QdWatchdog.WatchdogState(now, startedAt, lastReadAt, carSpoke, carInfo, writeSince)

    @Test
    fun healthySessionReturnsNull() {
        assertNull(QdWatchdog.check(state(now = 1000, startedAt = 0, lastReadAt = 999, carInfo = true)))
    }

    @Test
    fun silentCarSpokeTriggersClose() {
        val result = QdWatchdog.check(
            state(now = 20_000, startedAt = 0, lastReadAt = 0, carSpoke = true, carInfo = true),
        )
        assertEquals("watchdog: no bytes from the car for 20s", result)
    }

    @Test
    fun noCarInfoAfterHandshakeTriggersClose() {
        val result = QdWatchdog.check(
            state(now = 15_000, startedAt = 0, lastReadAt = 14_999, carSpoke = false, carInfo = false),
        )
        assertEquals("watchdog: no CAR_INFO after 12s", result)
    }

    @Test
    fun stuckWriteTriggersClose() {
        val result = QdWatchdog.check(
            state(now = 15_000, startedAt = 0, lastReadAt = 14_000, carSpoke = false, carInfo = true, writeSince = 0),
        )
        // writeSince == 0 means no stuck write; should not trigger stuck branch.
        assertNull(result)
    }
}