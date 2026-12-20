package dev.caraalink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Auto-navigation into/out of the connected dashboard, once per connection edge. */
class AutoConnectedDestinationTest {

    @Test
    fun homeEntersConnectedDashboardWhenConnected() {
        assertEquals(Screen.HOME_CONNECTED, autoConnectedDestination(Screen.HOME, connected = true))
    }

    @Test
    fun connectedDashboardReturnsHomeWhenDisconnected() {
        assertEquals(Screen.HOME, autoConnectedDestination(Screen.HOME_CONNECTED, connected = false))
    }

    @Test
    fun noMoveWhileStateMatchesOrOnOtherScreens() {
        assertNull(autoConnectedDestination(Screen.HOME, connected = false))
        assertNull(autoConnectedDestination(Screen.HOME_CONNECTED, connected = true))
        assertNull(autoConnectedDestination(Screen.SETTINGS, connected = true))
        assertNull(autoConnectedDestination(Screen.SETTINGS, connected = false))
        assertNull(autoConnectedDestination(Screen.SETUP, connected = true))
    }
}
