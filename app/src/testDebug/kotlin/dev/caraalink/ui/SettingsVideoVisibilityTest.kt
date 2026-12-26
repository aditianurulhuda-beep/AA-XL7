package dev.caraalink.ui

import dev.caraalink.settings.VideoSettings

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Settings > Video: Auto resolution hides the custom inputs (width, height,
 * frame rate, bitrate), and auto-detect DPI hides the manual DPI input.
 * Switching back to Custom / turning auto-detect off shows them again with
 * their stored values intact, and the mode/toggle changes are persisted.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsVideoVisibilityTest : ComposeFlowTest() {

    private fun setContent() {
        setThemedContent {
            SettingsVideoScreen(
                onBack = {},
            )
        }
    }

    /** Seeds the mode/toggle plus non-default values that must survive hiding. */
    private fun seed(resolutionMode: VideoSettings.ResolutionMode, dpiAuto: Boolean) {
        val appContext = RuntimeEnvironment.getApplication()
        VideoSettings.setResolutionMode(appContext, resolutionMode)
        VideoSettings.setVideoDpiAuto(appContext, dpiAuto)
        VideoSettings.setCustomResolution(appContext, 1920, 720)
        VideoSettings.setFrameRate(appContext, 60)
        VideoSettings.setVideoBitrateKbps(appContext, 8000)
        VideoSettings.setManualVideoDpi(appContext, 213)
    }

    private fun assertCustomInputsShown() {
        composeRule.onNodeWithText("Custom width (px)").assertExists()
        composeRule.onNodeWithText("1920").assertExists()
        composeRule.onNodeWithText("Custom height (px)").assertExists()
        composeRule.onNodeWithText("720").assertExists()
        composeRule.onNodeWithText("Target frame rate").assertExists()
        composeRule.onNodeWithText("60").assertExists()
        composeRule.onNodeWithText("Video bitrate (kbps)").assertExists()
        composeRule.onNodeWithText("8000").assertExists()
    }

    private fun assertCustomInputsHidden() {
        composeRule.onNodeWithText("Custom width (px)").assertDoesNotExist()
        composeRule.onNodeWithText("Custom height (px)").assertDoesNotExist()
        composeRule.onNodeWithText("Target frame rate").assertDoesNotExist()
        composeRule.onNodeWithText("Video bitrate (kbps)").assertDoesNotExist()
    }

    @Test
    fun `auto resolution and auto dpi hide the manual inputs`() {
        seed(resolutionMode = VideoSettings.ResolutionMode.AUTO, dpiAuto = true)
        setContent()

        composeRule.onNodeWithText("Resolution").assertExists()
        composeRule.onNodeWithText("Auto-detect DPI").assertExists()
        assertCustomInputsHidden()
        composeRule.onNodeWithText("Manual DPI").assertDoesNotExist()
    }

    @Test
    fun `custom resolution and manual dpi show the manual inputs with stored values`() {
        seed(resolutionMode = VideoSettings.ResolutionMode.CUSTOM, dpiAuto = false)
        setContent()

        assertCustomInputsShown()
        composeRule.onNodeWithText("Manual DPI").assertExists()
        composeRule.onNodeWithText("213").assertExists()
    }

    @Test
    fun `switching mode and dpi toggle persist, preserve values, and work both ways`() {
        val appContext = RuntimeEnvironment.getApplication()
        seed(resolutionMode = VideoSettings.ResolutionMode.AUTO, dpiAuto = true)
        setContent()
        assertCustomInputsHidden()

        // Auto -> Custom: inputs reappear with the values seeded above, and
        // the new mode is persisted (not just mirrored in UI state).
        composeRule.onNodeWithText("Resolution").performScrollTo()
        composeRule.onNodeWithText("Resolution").performClick()
        composeRule.onNodeWithText("Custom").performScrollTo()
        composeRule.onNodeWithText("Custom").performClick()
        assertCustomInputsShown()
        assertEquals(VideoSettings.ResolutionMode.CUSTOM, VideoSettings.resolutionMode(appContext))
        composeRule.onNodeWithText("Manual DPI").assertDoesNotExist()

        // Auto-detect DPI off -> Manual DPI appears (stored value), persisted.
        composeRule.onNodeWithText("Auto-detect DPI").performScrollTo()
        composeRule.onNode(hasAnyAncestor(hasText("Auto-detect DPI")) and isToggleable())
            .performClick()
        composeRule.onNodeWithText("Manual DPI").assertExists()
        composeRule.onNodeWithText("213").assertExists()
        assertFalse(VideoSettings.videoDpiAuto(appContext))

        // Auto-detect DPI back on -> Manual DPI hidden again, persisted.
        composeRule.onNode(hasAnyAncestor(hasText("Auto-detect DPI")) and isToggleable())
            .performClick()
        composeRule.onNodeWithText("Manual DPI").assertDoesNotExist()
        assertTrue(VideoSettings.videoDpiAuto(appContext))

        // Custom -> Auto: inputs hidden again, persisted, values untouched.
        composeRule.onNodeWithText("Resolution").performScrollTo()
        composeRule.onNodeWithText("Resolution").performClick()
        composeRule.onNodeWithText("Auto").performScrollTo()
        composeRule.onNodeWithText("Auto").performClick()
        assertCustomInputsHidden()
        assertEquals(VideoSettings.ResolutionMode.AUTO, VideoSettings.resolutionMode(appContext))
        assertEquals(1920 to 720, VideoSettings.customResolution(appContext))
        assertEquals(60, VideoSettings.frameRate(appContext))
        assertEquals(8000, VideoSettings.videoBitrateKbps(appContext))
        assertEquals(213, VideoSettings.manualVideoDpi(appContext))
    }
}
