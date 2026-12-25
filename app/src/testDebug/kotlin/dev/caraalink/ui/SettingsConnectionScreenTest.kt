package dev.caraalink.ui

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
            SettingsConnectionScreen(activity = fakeActivity(), onBack = {})
        }

        // SubScreen uppercases its title ("CONNECTION"); the orientation row
        // label is rendered as-is ("App orientation"), so assert on that to
        // confirm the page mounted and composed without crashing.
        composeRule.onNodeWithText("App orientation").assertExists()
    }

    @Test
    fun settingsConnectionRowNavigatesToConnection() {
        val destinations = mutableListOf<SettingsDestination>()
        setThemedContent {
            SettingsScreen(
                onBack = {},
                actions = SettingsScreenActions(
                    onNavigateDestination = { destinations += it },
                    onLanguageChange = {},
                    onQiblaEnabledChange = { },
                    onMirrorEnabledChange = { },
                ),
            )
        }

        composeRule.onNodeWithText("Connection").performScrollTo().performClick()

        assertEquals(listOf(SettingsDestination.CONNECTION), destinations)
    }

    @Test
    fun settingsVideoRowNavigatesToVideo() {
        val destinations = mutableListOf<SettingsDestination>()
        setThemedContent {
            SettingsScreen(
                onBack = {},
                actions = SettingsScreenActions(
                    onNavigateDestination = { destinations += it },
                    onLanguageChange = {},
                    onQiblaEnabledChange = { },
                    onMirrorEnabledChange = { },
                ),
            )
        }

        composeRule.onNodeWithText("Video").performScrollTo().performClick()

        assertEquals(listOf(SettingsDestination.VIDEO), destinations)
    }
}
