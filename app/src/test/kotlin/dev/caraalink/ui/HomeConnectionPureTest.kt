package dev.caraalink.ui

import dev.caraalink.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeConnectionPureTest {

    @Test
    fun shouldHonorConnectCommandWithinTtl() {
        assertTrue(shouldHonorConnectCommand(0))
        assertTrue(shouldHonorConnectCommand(120_000))
    }

    @Test
    fun shouldHonorConnectCommandRejectsOutOfRange() {
        assertFalse(shouldHonorConnectCommand(-1))
        assertFalse(shouldHonorConnectCommand(120_001))
    }

    @Test
    fun resolveConnectionModeAutoCableIsUsb() {
        assertEquals(
            AppSettings.ConnectionMode.USB,
            resolveConnectionMode(AppSettings.ConnectionMode.AUTO, dev.caraalink.connection.CarLink.CABLE),
        )
    }

    @Test
    fun resolveConnectionModeAutoWirelessIsWireless() {
        assertEquals(
            AppSettings.ConnectionMode.WIRELESS,
            resolveConnectionMode(AppSettings.ConnectionMode.AUTO, dev.caraalink.connection.CarLink.WIRELESS),
        )
    }

    @Test
    fun resolveConnectionModeOverrideWins() {
        assertEquals(
            AppSettings.ConnectionMode.USB,
            resolveConnectionMode(AppSettings.ConnectionMode.USB, dev.caraalink.connection.CarLink.WIRELESS),
        )
    }
}