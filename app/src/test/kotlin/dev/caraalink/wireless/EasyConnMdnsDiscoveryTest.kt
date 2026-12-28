package dev.caraalink.wireless

import org.junit.Assert.assertEquals
import org.junit.Test

class EasyConnMdnsDiscoveryTest {
    @Test
    fun serviceTypeIsEasyConnTcp() {
        assertEquals("_EasyConn._tcp.", EasyConnMdnsDiscovery.SERVICE_TYPE)
    }
}
