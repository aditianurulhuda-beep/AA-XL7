package dev.caraalink.ui

import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.res.stringResource
import dev.aditixl7.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Settings > Destination history: the row is listed under the main Settings
 * screen and tapping it routes to the new sub-page, which mounts cleanly and
 * shows its (empty) state.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsDestinationHistoryScreenTest : ComposeFlowTest() {

    @Test
    fun settingsHistoryRowNavigatesToHistoryScreen() {
        val destinations = mutableListOf<SettingsDestination>()
        setThemedContent {
            SettingsScreen(
                activity = fakeActivity(),
                onBack = {},
                actions = SettingsScreenActions(
                    onNavigateDestination = { destinations += it },
                    onLanguageChange = {},
                    onQiblaEnabledChange = { },
                    onMirrorEnabledChange = { },
                ),
            )
        }

        composeRule.onNodeWithTag(UiTags.SETTINGS_DESTINATION).performScrollTo().performClick()

        assertEquals(listOf(SettingsDestination.DESTINATION_HISTORY), destinations)
    }

    @Test
    fun destinationHistoryScreenMountsAndShowsEmptyState() {
        setThemedContent {
            SettingsDestinationHistoryScreen(onBack = {})
        }

        composeRule.onNodeWithTag(UiTags.SETTINGS_DESTINATION_HISTORY).assertExists()
        composeRule.onNodeWithText("No shared destinations yet").assertExists()
    }
}