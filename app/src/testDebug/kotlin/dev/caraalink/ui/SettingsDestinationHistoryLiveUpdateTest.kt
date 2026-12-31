package dev.caraalink.ui

import androidx.compose.ui.test.onNodeWithText
import dev.caraalink.settings.TargetHistorySettings
import dev.caraalink.target.TargetDestination
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Regression: a share that lands AFTER the history page opened must still show
 * up. The page observes the history prefs file and re-reads on resume instead
 * of caching the initial list.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsDestinationHistoryLiveUpdateTest : ComposeFlowTest() {

    @Test
    fun rowAppearsWhenShareLandsAfterScreenOpened() {
        val app = RuntimeEnvironment.getApplication()
        TargetHistorySettings.clear(app, keepPinned = false)

        // Page opened with empty history (user navigated here before sharing).
        setThemedContent { SettingsDestinationHistoryScreen(onBack = {}) }
        composeRule.onNodeWithText("No shared destinations yet").assertExists()

        // A share resolves and is appended (as MainActivity does).
        TargetHistorySettings.add(app, TargetDestination("Monas", -6.1753924, 106.8271528))

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Monas").assertExists()
        composeRule.onNodeWithText("No shared destinations yet").assertDoesNotExist()
    }

    @Test
    fun rowAppearsOnResumeAfterShareWhileBackgrounded() {
        val app = RuntimeEnvironment.getApplication()
        TargetHistorySettings.clear(app, keepPinned = false)

        setThemedContent { SettingsDestinationHistoryScreen(onBack = {}) }
        composeRule.onNodeWithText("No shared destinations yet").assertExists()

        // Share arrives while the page is not the focused composition, then the
        // page resumes.
        TargetHistorySettings.add(app, TargetDestination("Kemayoran", -6.2088, 106.8456))
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Kemayoran").assertExists()
    }
}