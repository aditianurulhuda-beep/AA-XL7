package dev.caraalink.wireless

import org.junit.Assert.assertEquals
import org.junit.Test

class WirelessLinkRescanTest {

    @Test
    fun doublesRescanDelayUntilMax() {
        assertEquals(16_000L, WirelessLink.nextRescanMs(8_000L))
        assertEquals(32_000L, WirelessLink.nextRescanMs(16_000L))
        assertEquals(32_000L, WirelessLink.nextRescanMs(32_000L))
    }
}
