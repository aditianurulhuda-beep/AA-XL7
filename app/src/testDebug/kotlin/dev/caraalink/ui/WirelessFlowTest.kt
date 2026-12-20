package dev.caraalink.ui

import android.os.Looper
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.aditixl7.R
import dev.caraalink.MainActivity
import dev.caraalink.connection.CarLink
import dev.caraalink.connection.ConnectionPhase
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.connection.WirelessPhase
import dev.caraalink.settings.AppSettings
import dev.caraalink.wireless.RememberedCar
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Home reacts to the link state it is handed, not only to the initial snapshot:
 * searching -> connecting -> connected -> dropped. The trips through
 * [FakeLinkEnvironment] and a real `MainActivity`, so the polling, listener
 * wiring and ring/title rendering are all exercised without a head unit.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WirelessFlowTest {

    private val app = RuntimeEnvironment.getApplication()
    private val env = FakeLinkEnvironment(running = true)
    private val car = RememberedCar("Suzuki XL7", "02:00:00:00:00:01")

    init {
        FlowTestSeed.apply(app, env, setupComplete = true, carConnectedOnce = true)
    }

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @After
    fun clearOverride() {
        LinkEnvironmentTestOverride.current = null
    }

    @Test
    fun `wireless states drive the ring and the title`() {
        rule.onNodeWithTag(UiTags.HOME_SCREEN).assertExists()
        rule.onNodeWithTag(UiTags.HOME_RING).assertExists()
        rule.onNodeWithTag(UiTags.HOME_OPEN_CONNECTED).assertDoesNotExist()

        // Both searching and connecting label the ring "STOP", so assert the
        // state-specific body text instead of the ring label.
        emit(ConnectionSnapshot(wireless = WirelessPhase.SEARCHING, target = car))
        rule.onNodeWithText(rule.activity.getString(R.string.home_searching_body)).assertExists()

        emit(ConnectionSnapshot(wireless = WirelessPhase.CONNECTING, target = car))
        rule.onNodeWithText(rule.activity.getString(R.string.home_connecting_body)).assertExists()

        // The car connected and Android Auto is streaming.
        emit(
            ConnectionSnapshot(
                phase = ConnectionPhase.STREAMING,
                link = CarLink.WIRELESS,
                wireless = WirelessPhase.IDLE,
                target = car,
            ),
        )
        // Connected now switches to the dedicated homeConnected screen (four gauges).
        rule.onNodeWithTag(UiTags.HOME_CONNECTED_SCREEN).assertExists()
        rule.onNodeWithTag(UiTags.HOME_CONNECTED_CAR_NAME).assertTextEquals(AppSettings.carDisplayName(app))
        rule.onNodeWithTag(UiTags.HOME_SCREEN).assertDoesNotExist()

        // The link dropped: show the retry state instead of silently going back to READY.
        emit(ConnectionSnapshot(wireless = WirelessPhase.NOT_FOUND, target = car))
        rule.onNodeWithTag(UiTags.HOME_CONNECTED_SCREEN).assertDoesNotExist()
        rule.onNodeWithText(rule.activity.getString(R.string.home_not_found_body)).assertExists()
        rule.onNodeWithTag(UiTags.HOME_TITLE)
            .assertTextEquals(rule.activity.getString(R.string.home_not_found_title))
    }

    @Test
    fun `connected dashboard is reachable again from home while connected`() {
        emit(
            ConnectionSnapshot(
                phase = ConnectionPhase.STREAMING,
                link = CarLink.WIRELESS,
                wireless = WirelessPhase.IDLE,
                target = car,
            ),
        )
        rule.onNodeWithTag(UiTags.HOME_CONNECTED_SCREEN).assertExists()

        // Back returns to the main Home page without being forced back into the dashboard.
        rule.onNodeWithTag(UiTags.BACK).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(UiTags.HOME_SCREEN).assertExists()
        rule.onNodeWithTag(UiTags.HOME_OPEN_CONNECTED).assertExists()

        // The button opens the connected dashboard again while connected.
        rule.onNodeWithTag(UiTags.HOME_OPEN_CONNECTED).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(UiTags.HOME_CONNECTED_SCREEN).assertExists()

        // Disconnecting clears the dashboard and the home button disappears.
        emit(ConnectionSnapshot(wireless = WirelessPhase.IDLE, target = car))
        rule.onNodeWithTag(UiTags.HOME_CONNECTED_SCREEN).assertDoesNotExist()
        rule.onNodeWithTag(UiTags.HOME_SCREEN).assertExists()
        rule.onNodeWithTag(UiTags.HOME_OPEN_CONNECTED).assertDoesNotExist()
    }

    /** Pushes a snapshot through the seam and lets the UI thread pick it up. */
    private fun emit(snapshot: ConnectionSnapshot) {
        env.emit(snapshot)
        shadowOf(Looper.getMainLooper()).idle()
        rule.waitForIdle()
    }
}
