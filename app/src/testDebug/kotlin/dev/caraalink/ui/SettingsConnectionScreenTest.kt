package dev.caraalink.ui

import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Settings > Connection: the sub-page mounts (no ClassCastException from a
 * wrapped LocalContext) and tapping the Connection / Video rows routes to the
 * matching destination.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsConnectionScreenTest : ComposeFlowTest() {

    @Test
    fun settingsConnectionScreenMountsWithoutCrash() {
        setThemedContent {
            SettingsConnectionScreen(onBack = {})
        }

        // SubScreen uppercases its title; assert on the stable tag instead of
        // the uppercased locale string so the ID build stays testable.
        composeRule.onNodeWithTag(UiTags.SETTINGS_CONNECTION_SUB_SCREEN).assertExists()
    }

    @Test
    fun settingsConnectionRowNavigatesToConnection() {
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

        composeRule.onNodeWithTag(UiTags.SETTINGS_CONNECTION).performScrollTo().performClick()

        assertEquals(listOf(SettingsDestination.CONNECTION), destinations)
    }

    @Test
    fun settingsVideoRowNavigatesToVideo() {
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

        composeRule.onNodeWithTag(UiTags.SETTINGS_VIDEO).performScrollTo().performClick()

        assertEquals(listOf(SettingsDestination.VIDEO), destinations)
    }
}
