package dev.caraalink

import dev.caraalink.ui.Screen
import dev.caraalink.ui.backDestination
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Characterization of back behaviour: Help/About/DeveloperTools
 * reachable from Settings return there (keeping the flag); Settings
 * returns to whichever primary screen opened it (Home, Dashboard or
 * Qibla); everything else -- Changelog included -- goes Home and
 * clears it. Home, Dashboard and Qibla are root siblings handled by
 * the activity's BackHandler (system Back minimizes).
 */
class BackDestinationTest {

    @Test
    fun settingsSubPagesReturnToSettingsWhenFromSettings() {
        for (screen in listOf(Screen.HELP, Screen.ABOUT, Screen.DEV_TOOLS)) {
            assertEquals(
                "fromSettings=true, screen=$screen",
                Screen.SETTINGS to true,
                backDestination(fromSettings = true, screen = screen),
            )
        }
    }

    @Test
    fun settingsSubPagesGoHomeWhenNotFromSettings() {
        for (screen in listOf(Screen.HELP, Screen.ABOUT, Screen.DEV_TOOLS)) {
            assertEquals(
                "fromSettings=false, screen=$screen",
                Screen.HOME to false,
                backDestination(fromSettings = false, screen = screen),
            )
        }
    }

    @Test
    fun settingsReturnsToItsOriginPrimaryScreen() {
        for (origin in listOf(Screen.HOME, Screen.HOME_CONNECTED, Screen.QIBLA)) {
            assertEquals(
                "settingsOrigin=$origin",
                origin to false,
                backDestination(fromSettings = false, screen = Screen.SETTINGS, settingsOrigin = origin),
            )
        }
        assertEquals(
            Screen.HOME to false,
            backDestination(fromSettings = false, screen = Screen.SETTINGS),
        )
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
    }

    @Test
    fun primarySiblingsGoHomeAndClearFlag() {
        for (screen in listOf(Screen.HOME_CONNECTED, Screen.QIBLA, Screen.MIRROR)) {
            assertEquals(Screen.HOME to false, backDestination(fromSettings = true, screen = screen))
            assertEquals(Screen.HOME to false, backDestination(fromSettings = false, screen = screen))
        }
    }
}
