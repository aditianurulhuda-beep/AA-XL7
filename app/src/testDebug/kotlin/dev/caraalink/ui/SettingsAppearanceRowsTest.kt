package dev.caraalink.ui

import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression test for the settings section placement: the app orientation and
 * car display name rows were moved off the Connection sub-page into the main
 * Settings > Appearance section (both owned by AppearanceSettings). Finding
 * both here on the main screen locks that layout in place so they cannot
 * silently drift back into a wrong section.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsAppearanceRowsTest : ComposeFlowTest() {

    @Test
    fun settingsScreenExposesAppOrientationAndCarNameUnderAppearance() {
        setThemedContent {
            SettingsScreen(
                activity = fakeActivity(),
                onBack = {},
                actions = SettingsScreenActions(onNavigateDestination = {}, onLanguageChange = {}),
            )
        }

        composeRule.onNodeWithText("App orientation").assertExists()
        composeRule.onNodeWithText("Car name").assertExists()
    }
}
