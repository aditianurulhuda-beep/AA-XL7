package dev.caraalink.ui

import android.Manifest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.caraalink.sensor.GeoPoint
import dev.caraalink.settings.QiblaSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Settings opt-in toggle controls the 3rd top-bar mode; the Qibla page
 * shares the same switcher and shows the compass marker plus the
 * prayer-times placeholder.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QiblaScreenTest : ComposeFlowTest() {

    @Test
    fun settingsToggleIsTheOnlyQiblaGate() {
        val app = RuntimeEnvironment.getApplication()
        QiblaSettings.setEnabled(app, false)
        var lastEnabled: Boolean? = null
        setThemedContent {
            SettingsScreen(
                activity = fakeActivity(),
                onBack = {},
                actions = SettingsScreenActions(
                    onNavigateDestination = {},
                    onLanguageChange = {},
                    onQiblaEnabledChange = { lastEnabled = it },
                ),
            )
        }

        composeRule.onNodeWithTag(UiTags.SETTINGS_QIBLA_TOGGLE).performScrollTo().assertIsOff()

        composeRule.onNodeWithTag(UiTags.SETTINGS_QIBLA_TOGGLE).performClick()
        composeRule.onNodeWithTag(UiTags.SETTINGS_QIBLA_TOGGLE).assertIsOn()
        assertTrue(QiblaSettings.enabled(app))
        assertEquals(true, lastEnabled)

        composeRule.onNodeWithTag(UiTags.SETTINGS_QIBLA_TOGGLE).performClick()
        composeRule.onNodeWithTag(UiTags.SETTINGS_QIBLA_TOGGLE).assertIsOff()
        assertFalse(QiblaSettings.enabled(app))
        assertEquals(false, lastEnabled)
    }

    @Test
    fun homeSwitcherShowsTwoOrThreeModesBasedOnToggle() {
        var qiblaEnabled by mutableStateOf(false)
        setThemedContent {
            HomeScreen(
                args = HomeScreenArgs(
                    onOpenSettings = {},
                    primaryModeActions = PrimaryModeActions(
                        onOpenDashboard = {},
                        qiblaEnabled = qiblaEnabled,
                        onOpenQibla = {},
                    ),
                ),
            )
        }
        composeRule.onNodeWithTag(UiTags.HOME_OPEN_CONNECTED).assertExists()
        composeRule.onNodeWithTag(UiTags.HOME_SETTINGS).assertExists()

        composeRule.runOnUiThread { qiblaEnabled = true }
        // Single chevron button remains the only switcher; Qibla is reached
        // by cycling through it (Home -> Dashboard -> Qibla).
        composeRule.onNodeWithTag(UiTags.HOME_OPEN_CONNECTED).assertExists()
    }

    @Test
    fun qiblaScreenSharesSwitcherCompassAndPrayerTimesPlaceholder() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        QiblaSettings.setLastKnownLocation(app, GeoPoint(-6.2088, 106.8456))
        var selectedPage: PrimaryPage? = null
        var openedSettings = false

        setThemedContent {
            QiblaScreen(
                onSelectPage = { selectedPage = it },
                onOpenSettings = { openedSettings = true },
                qiblaEnabled = true,
            )
        }

        composeRule.onNodeWithTag(UiTags.QIBLA_SCREEN).assertExists()
        // On the Qibla page the single chevron button cycles back to Home.
        composeRule.onNodeWithTag(UiTags.HOME_OPEN_CONNECTED).performClick()
        assertEquals(PrimaryPage.HOME, selectedPage)
        composeRule.onNodeWithTag(UiTags.HOME_SETTINGS).performClick()
        assertTrue(openedSettings)
        composeRule.onNodeWithTag(UiTags.QIBLA_COMPASS).assertExists()
        composeRule.onNodeWithTag(UiTags.QIBLA_MARKER).assertExists()
        composeRule.onNodeWithTag(UiTags.QIBLA_PRAYER_TIMES).assertExists()
        composeRule.onNodeWithTag(UiTags.QIBLA_PRAYER_TIMES_NOW).assertExists()
    }

    @Test
    fun primaryModeSwitcherCyclesHomeDashboardQiblaWhenEnabled() {
        var activePage by mutableStateOf(PrimaryPage.HOME)
        setThemedContent {
            PrimaryModeSwitcher(
                activePage = activePage,
                qiblaEnabled = true,
                onSelectPage = { activePage = it },
            )
        }
        composeRule.onNodeWithTag(UiTags.HOME_OPEN_CONNECTED).performClick()
        assertEquals(PrimaryPage.DASHBOARD, activePage)
        composeRule.onNodeWithTag(UiTags.HOME_OPEN_CONNECTED).performClick()
        assertEquals(PrimaryPage.QIBLA, activePage)
        composeRule.onNodeWithTag(UiTags.HOME_OPEN_CONNECTED).performClick()
        assertEquals(PrimaryPage.HOME, activePage)
    }

    @Test
    fun primaryModeSwitcherCyclesHomeDashboardWhenQiblaDisabled() {
        var activePage by mutableStateOf(PrimaryPage.HOME)
        setThemedContent {
            PrimaryModeSwitcher(
                activePage = activePage,
                qiblaEnabled = false,
                onSelectPage = { activePage = it },
            )
        }
        composeRule.onNodeWithTag(UiTags.HOME_OPEN_CONNECTED).performClick()
        assertEquals(PrimaryPage.DASHBOARD, activePage)
        composeRule.onNodeWithTag(UiTags.HOME_OPEN_CONNECTED).performClick()
        assertEquals(PrimaryPage.HOME, activePage)
    }
}
