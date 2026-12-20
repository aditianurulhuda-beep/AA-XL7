package dev.caraalink.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceStartApiTest {

    @Test
    fun stopUsesPlainStart() {
        assertFalse(ServiceStartApi.requiresForeground(UsbLinkForegroundService.ACTION_STOP))
    }

    @Test
    fun standbyOffUsesPlainStart() {
        assertFalse(ServiceStartApi.requiresForeground(UsbLinkForegroundService.ACTION_STANDBY_OFF))
    }

    @Test
    fun lanStartNeedsForeground() {
        assertTrue(ServiceStartApi.requiresForeground(UsbLinkForegroundService.ACTION_START_LAN))
    }

    @Test
    fun wirelessStartNeedsForeground() {
        assertTrue(ServiceStartApi.requiresForeground(UsbLinkForegroundService.ACTION_START_WIRELESS))
    }

    @Test
    fun sessionStartNeedsForeground() {
        assertTrue(ServiceStartApi.requiresForeground(UsbLinkForegroundService.ACTION_START_SESSION))
    }

    @Test
    fun standbyOnNeedsForeground() {
        assertTrue(ServiceStartApi.requiresForeground(UsbLinkForegroundService.ACTION_STANDBY_ON))
    }

    @Test
    fun diagnosticsStartsNeedForeground() {
        assertTrue(ServiceStartApi.requiresForeground(UsbLinkForegroundService.ACTION_START_SNIFFER))
        assertTrue(ServiceStartApi.requiresForeground(UsbLinkForegroundService.ACTION_START_ADB_PROBE))
    }
}
