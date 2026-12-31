package dev.caraalink.ui

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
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
    fun topBarShowsTargetInfoInsteadOfByline() {
        setThemedContent {
            DashTopBar(
                activePage = PrimaryPage.DASHBOARD,
                modes = TopBarModes(
                    targetInfo = TopBarTargetInfo(
                        name = "Monas",
                        distance = "1.2 km",
                        deviation = "35° right",
                    ),
                ),
                onOpenSettings = {},
                onSelectPage = {},
            )
        }

        composeRule.onNodeWithTag(UiTags.HOME_TARGET_INFO)
            .assertExists()
            .assertTextContains("Monas", substring = true)
    }

    @Test
    fun longPressCompassClearsTargetOnlyInTargetMode() {
        var cleared = false
        setThemedContent {
            CompassIndicator(
                headingDegrees = 0f,
                options = CompassIndicatorOptions(
                    size = 200.dp,
                    targetBearingDegrees = 90f,
                    onTargetLongPress = { cleared = true },
                ),
            )
        }

        composeRule.onNodeWithTag(UiTags.HOME_COMPASS).performTouchInput { longClick() }
        assertTrue(cleared)
    }

    @Test
    fun qiblaMarkerAbsentWhenNoQiblaBearing() {
        setThemedContent {
            CompassIndicator(
                headingDegrees = 0f,
                options = CompassIndicatorOptions(size = 200.dp, qiblaBearingDegrees = null),
            )
        }

        composeRule.onNodeWithTag(UiTags.QIBLA_MARKER).assertDoesNotExist()
    }

    @Test
    fun qiblaMarkerPresentWhenQiblaBearingProvided() {
        setThemedContent {
            CompassIndicator(
                headingDegrees = 0f,
                options = CompassIndicatorOptions(
                    size = 200.dp,
                    qiblaBearingDegrees = 90f,
                    qiblaAligned = false,
                ),
            )
        }

        composeRule.onNodeWithTag(UiTags.QIBLA_MARKER).assertExists()
    }

    @Test
    fun qiblaMarkerPresentWhenAligned() {
        setThemedContent {
            CompassIndicator(
                headingDegrees = 0f,
                options = CompassIndicatorOptions(
                    size = 200.dp,
                    qiblaBearingDegrees = 90f,
                    qiblaAligned = true,
                ),
            )
        }

        composeRule.onNodeWithTag(UiTags.QIBLA_MARKER).assertExists()
    }
}
