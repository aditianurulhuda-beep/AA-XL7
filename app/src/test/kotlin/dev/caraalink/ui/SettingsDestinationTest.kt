package dev.caraalink.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsDestinationTest {

    @Test
    fun hasExpectedEntries() {
        assertEquals(6, SettingsDestination.values().size)
    }

    @Test
    fun entriesMatchNames() {
        assertEquals(SettingsDestination.HELP, SettingsDestination.valueOf("HELP"))
        assertEquals(SettingsDestination.ABOUT, SettingsDestination.valueOf("ABOUT"))
        assertEquals(SettingsDestination.DEV_TOOLS, SettingsDestination.valueOf("DEV_TOOLS"))
        assertEquals(SettingsDestination.CONNECTION, SettingsDestination.valueOf("CONNECTION"))
        assertEquals(SettingsDestination.VIDEO, SettingsDestination.valueOf("VIDEO"))
        assertEquals(SettingsDestination.DESTINATION_HISTORY, SettingsDestination.valueOf("DESTINATION_HISTORY"))
    }
}
