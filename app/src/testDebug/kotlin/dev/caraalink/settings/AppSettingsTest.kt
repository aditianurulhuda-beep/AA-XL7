package dev.caraalink.settings

import dev.caraalink.settings.VideoSettings
import dev.caraalink.settings.StandbySettings
import dev.caraalink.settings.SetupSettings
import dev.caraalink.settings.NetworkSettings
import dev.caraalink.settings.AudioSettings
import dev.caraalink.settings.AppearanceSettings

import android.provider.Settings
import dev.caraalink.wireless.RememberedCar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppSettingsTest {

    private val app = RuntimeEnvironment.getApplication()

    @Before
    fun resetPrefs() {
        prefs(app).edit().clear().apply()
    }

    @Test
    fun standbyDefaultsOffAndRoundTrips() {
        assertFalse(StandbySettings.standbyEnabled(app))
        StandbySettings.setStandbyEnabled(app, true)
        assertTrue(StandbySettings.standbyEnabled(app))
        StandbySettings.setStandbyEnabled(app, false)
        assertFalse(StandbySettings.standbyEnabled(app))
    }

    @Test
    fun standbyCooldownAndSignaturePersist() {
        assertEquals(0L, StandbySettings.standbyLastAttemptMs(app))
        assertEquals(0L, StandbySettings.standbyLastServerDeadNotifMs(app))
        assertEquals("", NetworkSettings.lastSuccessNetworkSignature(app))
        StandbySettings.setStandbyLastAttemptMs(app, 123_456L)
        StandbySettings.setStandbyLastServerDeadNotifMs(app, 789L)
        NetworkSettings.setLastSuccessNetworkSignature(app, "HOTSPOT|192.168.43.1")
        assertEquals(123_456L, StandbySettings.standbyLastAttemptMs(app))
        assertEquals(789L, StandbySettings.standbyLastServerDeadNotifMs(app))
        assertEquals("HOTSPOT|192.168.43.1", NetworkSettings.lastSuccessNetworkSignature(app))
        assertEquals(0, StandbySettings.standbyFailures(app))
        assertEquals("", StandbySettings.standbyFailureSignature(app))
        StandbySettings.setStandbyFailures(app, 2)
        StandbySettings.setStandbyFailureSignature(app, "WIFI|192.168.1.1")
        assertEquals(2, StandbySettings.standbyFailures(app))
        assertEquals("WIFI|192.168.1.1", StandbySettings.standbyFailureSignature(app))
    }

    @Test
    fun setupFlagsRoundTrip() {
        assertFalse(SetupSettings.setupComplete(app))
        assertFalse(SetupSettings.devModeConfirmed(app))
        assertFalse(SetupSettings.carConnectedOnce(app))
        SetupSettings.setSetupComplete(app, true)
        SetupSettings.setDevModeConfirmed(app, true)
        SetupSettings.setCarConnectedOnce(app)
        assertTrue(SetupSettings.setupComplete(app))
        assertTrue(SetupSettings.devModeConfirmed(app))
        assertTrue(SetupSettings.carConnectedOnce(app))
    }

    @Test
    fun carDisplayNameDefaultsToXl7AndRoundTrips() {
        assertEquals("Suzuki XL7", AppearanceSettings.carDisplayName(app))
        AppearanceSettings.setCarDisplayName(app, "My Car")
        assertEquals("My Car", AppearanceSettings.carDisplayName(app))
    }

    @Test
    fun wirelessCarRoundTripsAndClears() {
        assertNull(NetworkSettings.wirelessCar(app))
        NetworkSettings.setWirelessCar(app, RememberedCar("Suzuki XL7", "02:00:00:00:00:01"))
        val car = NetworkSettings.wirelessCar(app)
        assertEquals("Suzuki XL7", car?.name)
        assertEquals("02:00:00:00:00:01", car?.address)
        NetworkSettings.setWirelessCar(app, null)
        assertNull(NetworkSettings.wirelessCar(app))
    }

    @Test
    fun connectionModeOverrideRoundTrips() {
        assertEquals(NetworkSettings.ConnectionMode.AUTO, NetworkSettings.connectionModeOverride(app))
        NetworkSettings.setConnectionModeOverride(app, NetworkSettings.ConnectionMode.WIRELESS)
        assertEquals(NetworkSettings.ConnectionMode.WIRELESS, NetworkSettings.connectionModeOverride(app))
        // Stored string stays byte-identical for installed users.
        assertEquals("wireless", prefs(app).getString(PreferenceKeys.CONNECTION_MODE_OVERRIDE, null))
        NetworkSettings.setConnectionModeOverride(app, NetworkSettings.ConnectionMode.USB)
        assertEquals("usb", prefs(app).getString(PreferenceKeys.CONNECTION_MODE_OVERRIDE, null))
    }

    @Test
    fun typedEnumSettingsKeepStoredStringsByteIdentical() {
        VideoSettings.setCarOrientation(app, VideoSettings.CarOrientation.LANDSCAPE)
        assertEquals("landscape", prefs(app).getString(PreferenceKeys.CAR_ORIENTATION, null))
        VideoSettings.setAaFillMode(app, VideoSettings.AaFillMode.FILL)
        assertEquals("fill", prefs(app).getString(PreferenceKeys.AA_FILL_MODE, null))
        AppearanceSettings.setUiOrientation(app, AppearanceSettings.UiOrientation.PORTRAIT)
        assertEquals("portrait", prefs(app).getString(PreferenceKeys.UI_ORIENTATION, null))
        assertEquals(AppearanceSettings.UiOrientation.PORTRAIT, AppearanceSettings.uiOrientation(app))
        assertEquals(
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            AppearanceSettings.UiOrientation.PORTRAIT.activityInfoOrientation(),
        )
        assertEquals(
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            AppearanceSettings.UiOrientation.AUTO.activityInfoOrientation(),
        )
        VideoSettings.setResolutionMode(app, VideoSettings.ResolutionMode.CUSTOM)
        assertEquals("custom", prefs(app).getString(PreferenceKeys.VIDEO_RESOLUTION_MODE, null))
    }

    @Test
    fun migratedVideoSettingsPersist() {
        VideoSettings.setFrameRate(app, 30)
        VideoSettings.setVideoBitrateKbps(app, 4_000_000)
        VideoSettings.setManualVideoDpi(app, 213)
        VideoSettings.setVideoDpiAuto(app, false)
        assertEquals(30, VideoSettings.frameRate(app))
        assertEquals(4_000_000, VideoSettings.videoBitrateKbps(app))
        assertEquals(213, VideoSettings.manualVideoDpi(app))
        assertFalse(VideoSettings.videoDpiAuto(app))
        assertEquals(213, VideoSettings.videoDpi(app, 1280, 720))

        VideoSettings.setResolutionMode(app, VideoSettings.ResolutionMode.CUSTOM)
        VideoSettings.setCustomResolution(app, 1920, 1080)
        assertEquals("CUSTOM", VideoSettings.resolutionMode(app).name)
        assertEquals(1920 to 1080, VideoSettings.customResolution(app))
    }

    @Test
    fun micGainDefaultsToOneAndRoundTrips() {
        assertEquals(1.0f, AudioSettings.aaMicGain(app), 0.0f)
        AudioSettings.setAaMicGain(app, 2.5f)
        assertEquals(2.5f, AudioSettings.aaMicGain(app), 0.0f)
    }

    @Test
    fun micGainClampsToRange() {
        AudioSettings.setAaMicGain(app, 0.05f)
        assertEquals(0.1f, AudioSettings.aaMicGain(app), 0.0f)
        AudioSettings.setAaMicGain(app, 0.0f)
        assertEquals(0.1f, AudioSettings.aaMicGain(app), 0.0f)
        AudioSettings.setAaMicGain(app, -3.0f)
        assertEquals(0.1f, AudioSettings.aaMicGain(app), 0.0f)
        AudioSettings.setAaMicGain(app, 10.0f)
        assertEquals(5.0f, AudioSettings.aaMicGain(app), 0.0f)
        AudioSettings.setAaMicGain(app, 5.1f)
        assertEquals(5.0f, AudioSettings.aaMicGain(app), 0.0f)
        AudioSettings.setAaMicGain(app, 0.1f)
        assertEquals(0.1f, AudioSettings.aaMicGain(app), 0.0f)
        AudioSettings.setAaMicGain(app, 5.0f)
        assertEquals(5.0f, AudioSettings.aaMicGain(app), 0.0f)
    }

    @Test
    fun wifiSettingsFallBackToFullScreenWhenPanelIsMissing() {
        NetworkSettings.openWifiSettings(app)
        val started = Shadows.shadowOf(app).nextStartedActivity
        assertEquals(Settings.ACTION_WIFI_SETTINGS, started.action)
    }

    @Test
    fun hotspotSettingsFallBackToInternetPanelWhenTetherScreenIsMissing() {
        NetworkSettings.openHotspotSettings(app)
        val started = Shadows.shadowOf(app).nextStartedActivity
        assertEquals(Settings.Panel.ACTION_INTERNET_CONNECTIVITY, started.action)
    }
}
