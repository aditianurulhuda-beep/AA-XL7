package dev.caraalink

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Characterization of back behaviour: Help/About/DeveloperTools
 * reachable from Settings return there (keeping the flag); Settings
 * opened from the connected dashboard returns there; everything else
 * -- Changelog included -- goes Home and clears it.
 */
class BackDestinationTest {

    @Test
    fun settingsSubPagesReturnToSettingsWhenFromSettings() {
        for (screen in listOf(Screen.HELP, Screen.ABOUT, Screen.DEV_TOOLS, Screen.QIBLA)) {
            assertEquals(
                "fromSettings=true, screen=$screen",
                Screen.SETTINGS to true,
                backDestination(fromSettings = true, screen = screen),
            )
        }
    }

    @Test
    fun settingsSubPagesGoHomeWhenNotFromSettings() {
        for (screen in listOf(Screen.HELP, Screen.ABOUT, Screen.DEV_TOOLS, Screen.QIBLA)) {
            assertEquals(
                "fromSettings=false, screen=$screen",
                Screen.HOME to false,
                backDestination(fromSettings = false, screen = screen),
            )
        }
    }

    @Test
    fun changelogAlwaysGoesHomeAndClearsTheFlag() {
        // Reached from About (which sets fromSettings), but was never a
        // Settings sub-page in the old when: Back lands on Home.
        assertEquals(Screen.HOME to false, backDestination(fromSettings = true, screen = Screen.CHANGELOG))
        assertEquals(Screen.HOME to false, backDestination(fromSettings = false, screen = Screen.CHANGELOG))
    }

    @Test
    fun topLevelScreensGoHome() {
        for (screen in listOf(Screen.SETUP, Screen.HOME)) {
            assertEquals(
                "fromSettings=true, screen=$screen",
                Screen.HOME to false,
                backDestination(fromSettings = true, screen = screen),
            )
            assertEquals(
                "fromSettings=false, screen=$screen",
                Screen.HOME to false,
                backDestination(fromSettings = false, screen = screen),
            )
        }
        // Settings opened from Home still goes Home.
        assertEquals(Screen.HOME to false, backDestination(fromSettings = false, screen = Screen.SETTINGS))
        // Settings opened from the connected dashboard returns there.
        assertEquals(
            Screen.HOME_CONNECTED to false,
            backDestination(fromSettings = false, screen = Screen.SETTINGS, fromDashboard = true),
        )
    }

    @Test
    fun connectedDashboardBackGoesHomeAndClearsFlag() {
        assertEquals(Screen.HOME to false, backDestination(fromSettings = true, screen = Screen.HOME_CONNECTED))
        assertEquals(Screen.HOME to false, backDestination(fromSettings = false, screen = Screen.HOME_CONNECTED))
    }
}
