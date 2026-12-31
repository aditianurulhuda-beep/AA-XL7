package dev.caraalink.ui

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Dashboard target compass: marker, hidden degree text, and top-bar summary. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TargetCompassTest : ComposeFlowTest() {

    @Test
    fun targetModeShowsHeadingMarkerAndHidesDegreeText() {
        setThemedContent {
            CompassIndicator(
                headingDegrees = 0f,
                options = CompassIndicatorOptions(size = 200.dp, targetBearingDegrees = 90f),
            )
        }

        composeRule.onNodeWithTag(UiTags.HOME_TARGET_HEADING_MARKER).assertExists()
        composeRule.onNodeWithText("0°").assertDoesNotExist()
    }

    @Test
    fun existingModeKeepsDegreeTextAndHasNoHeadingMarker() {
        setThemedContent {
            CompassIndicator(
                headingDegrees = 45f,
                options = CompassIndicatorOptions(size = 200.dp),
            )
        }

        composeRule.onNodeWithTag(UiTags.HOME_TARGET_HEADING_MARKER).assertDoesNotExist()
        composeRule.onNodeWithText("45°").assertExists()
    }

    @Test
    fun topBarShowsTargetInfoAndClearAction() {
        var cleared = false
        setThemedContent {
            DashTopBar(
                activePage = PrimaryPage.DASHBOARD,
                modes = TopBarModes(
                    targetInfo = TopBarTargetInfo(
                        name = "Monas",
                        distance = "1.2 km",
                        deviation = "35° right",
                        onClear = { cleared = true },
                    ),
                ),
                onOpenSettings = {},
                onSelectPage = {},
            )
        }

        composeRule.onNodeWithTag(UiTags.HOME_TARGET_INFO)
            .assertExists()
            .assertTextContains("Monas", substring = true)
        composeRule.onNodeWithTag(UiTags.HOME_TARGET_CLEAR).performClick()
        assertTrue(cleared)
    }
}
