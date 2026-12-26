package dev.caraalink.ui

import dev.caraalink.settings.NetworkSettings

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
            NetworkSettings.ConnectionMode.USB,
            resolveConnectionMode(NetworkSettings.ConnectionMode.AUTO, dev.caraalink.connection.CarLink.CABLE),
        )
    }

    @Test
    fun resolveConnectionModeAutoWirelessIsWireless() {
        assertEquals(
            NetworkSettings.ConnectionMode.WIRELESS,
            resolveConnectionMode(NetworkSettings.ConnectionMode.AUTO, dev.caraalink.connection.CarLink.WIRELESS),
        )
    }

    @Test
    fun resolveConnectionModeOverrideWins() {
        assertEquals(
            NetworkSettings.ConnectionMode.USB,
            resolveConnectionMode(NetworkSettings.ConnectionMode.USB, dev.caraalink.connection.CarLink.WIRELESS),
        )
    }
}