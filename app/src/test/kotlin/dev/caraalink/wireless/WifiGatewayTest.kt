package dev.caraalink.wireless

import org.junit.Assert.assertEquals
import org.junit.Test

class WifiGatewayTest {

    @Test
    fun formatsLittleEndianGateway() {
        // 192.168.1.1 as little-endian int: 0x0101A8C0
        assertEquals("192.168.1.1", WifiGateway.format(0x0101A8C0.toInt()))
    }

    @Test
    fun formatsZero() {
        assertEquals("0.0.0.0", WifiGateway.format(0))
    }

    @Test
    fun formatsBroadcast() {
        assertEquals("255.255.255.255", WifiGateway.format(-1))
    }
}