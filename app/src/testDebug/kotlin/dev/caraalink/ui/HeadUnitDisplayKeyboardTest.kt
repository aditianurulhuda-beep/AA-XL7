package dev.caraalink.ui

import android.hardware.display.DisplayManager
import dev.caraalink.video.HeadUnitDisplayPresentation
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.caraalink.ui.theme.AaBridgeTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HeadUnitDisplayKeyboardTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun enablePresentation() {
        val app = RuntimeEnvironment.getApplication()
        val dm = app.getSystemService(DisplayManager::class.java)
        val display = dm.displays.firstOrNull()
        check(display != null) { "no display available in Robolectric" }
        HeadUnitDisplayPresentation.current = HeadUnitDisplayPresentation(app, display, "https://m.youtube.com")
    }

    @After
    fun clearPresentation() {
        HeadUnitDisplayPresentation.current?.dismiss()
        HeadUnitDisplayPresentation.current = null
    }

    private fun setContent() {
        composeRule.setContent {
            AaBridgeTheme {
                HeadUnitDisplayScreen(
                    onSelectPage = {},
                    onOpenSettings = {},
                    onBack = {},
                    qiblaEnabled = false,
                    mirrorEnabled = true,
                )
            }
        }
    }

    @Test
    fun `letters are uppercase while shift is active`() {
        setContent()
        composeRule.onNodeWithText("q").assertExists()
        composeRule.onNodeWithText("⇧").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Q").assertExists()
    }

    @Test
    fun `numbers toggle switches to number rows`() {
        setContent()
        composeRule.onNodeWithText("123").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1").assertExists()
    }

    @Test
    fun `punctuation is available in number mode`() {
        setContent()
        composeRule.onNodeWithText("123").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(".").assertExists()
        composeRule.onNodeWithText("%").assertExists()
    }

    @Test
    fun `shift clears after typing a letter`() {
        setContent()
        composeRule.onNodeWithText("⇧").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Q").assertExists()
        composeRule.onNodeWithText("Q").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("q").assertExists()
    }
}
