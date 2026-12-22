package dev.caraalink.ui

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import android.Manifest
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QiblaScreenTest : ComposeFlowTest() {

    @Test
    fun settingsToggleOptInGatesQiblaPageEntry() {
        val app = RuntimeEnvironment.getApplication()
        QiblaSettings.setEnabled(app, false)
        var destination: SettingsDestination? = null
        setThemedContent {
            SettingsScreen(
                activity = fakeActivity(),
                onBack = {},
                onNavigateDestination = { destination = it },
                onLanguageChange = {},
            )
        }

        composeRule.onNodeWithTag(UiTags.SETTINGS_QIBLA_TOGGLE).performScrollTo().assertIsOff()
        composeRule.onNodeWithTag(UiTags.SETTINGS_QIBLA_OPEN).assertDoesNotExist()

        composeRule.onNodeWithTag(UiTags.SETTINGS_QIBLA_TOGGLE).performClick()
        composeRule.onNodeWithTag(UiTags.SETTINGS_QIBLA_TOGGLE).assertIsOn()
        assertTrue(QiblaSettings.enabled(app))
        composeRule.onNodeWithTag(UiTags.SETTINGS_QIBLA_OPEN).performScrollTo().performClick()
        assertEquals(SettingsDestination.QIBLA, destination)

        composeRule.onNodeWithTag(UiTags.SETTINGS_QIBLA_TOGGLE).performClick()
        composeRule.onNodeWithTag(UiTags.SETTINGS_QIBLA_TOGGLE).assertIsOff()
        assertFalse(QiblaSettings.enabled(app))
        composeRule.onNodeWithTag(UiTags.SETTINGS_QIBLA_OPEN).assertDoesNotExist()
    }

    @Test
    fun qiblaScreenRendersCompassMarkerAndPrayerTimesPlaceholder() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        QiblaSettings.setLastKnownLocation(app, GeoPoint(-6.2088, 106.8456))

        setThemedContent { QiblaScreen(onBack = {}) }

        composeRule.onNodeWithTag(UiTags.QIBLA_SCREEN).assertExists()
        composeRule.onNodeWithTag(UiTags.QIBLA_COMPASS).assertExists()
        composeRule.onNodeWithTag(UiTags.QIBLA_MARKER).assertExists()
        composeRule.onNodeWithTag(UiTags.QIBLA_PRAYER_TIMES_WIP).assertExists()
    }
}
