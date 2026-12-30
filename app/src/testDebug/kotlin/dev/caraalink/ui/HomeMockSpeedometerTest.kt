package dev.caraalink.ui

import androidx.compose.ui.test.onNodeWithTag
import dev.caraalink.settings.DebugSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Mock mode should render the same connected home speedometer as the dashboard:
 * the mock session drives the speed flow (SpeedProvider's simulated loop), so
 * the ring is the dots speedometer at the dashboard diameter instead of the
 * 216dp status ring.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeMockSpeedometerTest : ComposeFlowTest() {

    private val app = RuntimeEnvironment.getApplication()

    @Before
    fun seedMockConnected() {
        FlowTestSeed.apply(app, fakeEnv, setupComplete = true, carConnectedOnce = true)
        DebugSettings.setMockMode(app, true)
        MockLinkSessionHolder.state = HomeState.CONNECTED
    }

    @After
    fun clearMock() {
        DebugSettings.setMockMode(app, false)
        MockLinkSessionHolder.state = null
        LinkEnvironmentTestOverride.current = null
    }

    @Test
    fun mockConnectedUsesDotsSpeedometerSizePortrait() {
        setThemedContent {
            HomeScreen(
                HomeScreenArgs(
                    onOpenSettings = {},
                    onPermissionsRevoked = {},
                    serverRunningState = true,
                ),
            )
        }

        val node = composeRule.onNodeWithTag(UiTags.HOME_RING).fetchSemanticsNode()
        val density = composeRule.density.density
        val widthDp = node.size.width / density
        val heightDp = node.size.height / density
        // 200dp = dashboard speedometer in portrait; the old status ring was 216dp.
        assertEquals("ring width, got $widthDp dp", 200f, widthDp, 0.1f)
        assertEquals("ring height, got $heightDp dp", 200f, heightDp, 0.1f)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w840dp-h360dp-land")
    fun mockConnectedUsesDotsSpeedometerSizeLandscape() {
        setThemedContent {
            HomeScreen(
                HomeScreenArgs(
                    onOpenSettings = {},
                    onPermissionsRevoked = {},
                    serverRunningState = true,
                ),
            )
        }

        val node = composeRule.onNodeWithTag(UiTags.HOME_RING).fetchSemanticsNode()
        val density = composeRule.density.density
        val widthDp = node.size.width / density
        val heightDp = node.size.height / density
        // 260dp = dashboard speedometer in landscape on a screen with room.
        assertEquals("ring width, got $widthDp dp", 260f, widthDp, 0.1f)
        assertEquals("ring height, got $heightDp dp", 260f, heightDp, 0.1f)
    }

    @Test
    @Config(sdk = [34], qualifiers = "land")
    fun mockConnectedKeepsLandscapeRingCircularWhenConstrained() {
        setThemedContent {
            HomeScreen(
                HomeScreenArgs(
                    onOpenSettings = {},
                    onPermissionsRevoked = {},
                    serverRunningState = true,
                ),
            )
        }

        val node = composeRule.onNodeWithTag(UiTags.HOME_RING).fetchSemanticsNode()
        val density = composeRule.density.density
        val widthDp = node.size.width / density
        val heightDp = node.size.height / density
        // A narrow side column must clamp the ring to a square, not let the
        // 260dp dashboard size collapse into an ellipse.
        assertEquals("ring width, got $widthDp dp", heightDp, widthDp, 0.1f)
        assertTrue("ring should be capped below 260dp, got $widthDp dp", widthDp < 260f)
    }
}
