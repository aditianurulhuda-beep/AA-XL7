package dev.caraalink.settings

import android.content.Context
import android.content.SharedPreferences

/**
 * Backward-compatible facade over the domain settings objects
 * ([SetupSettings], [AppearanceSettings], [VideoSettings], [AudioSettings],
 * [NetworkSettings], [StandbySettings], [DebugSettings], [UpdateSettings],
 * [LanguageSettings]). New code should prefer the domain objects directly.
 *
 * Enums are re-exposed here as typealiases so existing callers and tests keep
 * compiling unchanged.
 */
object AppSettings {

    // Enums (single source of truth; domain objects reference these).
    enum class ResolutionMode { AUTO, CUSTOM }
    enum class AaAudioRoute { BT_PREFERRED, DEVICE_ONLY, PHONE_DIRECT }
    enum class CarOrientation { AUTO, LANDSCAPE, PORTRAIT }
    enum class AaFillMode { FIT, FILL }
    enum class ConnectionMode { AUTO, USB, WIRELESS }
    enum class UiOrientation { AUTO, LANDSCAPE, PORTRAIT }
    enum class ThemeMode { SYSTEM, LIGHT, DARK }

    // ---- Setup ----
    fun setupComplete(context: Context): Boolean = SetupSettings.setupComplete(context)
    fun setSetupComplete(context: Context, value: Boolean) = SetupSettings.setSetupComplete(context, value)
    fun devModeConfirmed(context: Context): Boolean = SetupSettings.devModeConfirmed(context)
    fun setDevModeConfirmed(context: Context, value: Boolean) = SetupSettings.setDevModeConfirmed(context, value)
    fun carConnectedOnce(context: Context): Boolean = SetupSettings.carConnectedOnce(context)
    fun setCarConnectedOnce(context: Context) = SetupSettings.setCarConnectedOnce(context)

    // ---- Appearance ----
    fun carDisplayName(context: Context): String = AppearanceSettings.carDisplayName(context)
    fun setCarDisplayName(context: Context, name: String) = AppearanceSettings.setCarDisplayName(context, name)
    fun themeMode(context: Context): ThemeMode = AppearanceSettings.themeMode(context)
    fun themeMode(preferences: SharedPreferences): ThemeMode = AppearanceSettings.themeMode(preferences)
    fun setThemeMode(context: Context, value: ThemeMode) = AppearanceSettings.setThemeMode(context, value)
    fun uiOrientation(context: Context): UiOrientation = AppearanceSettings.uiOrientation(context)
    fun setUiOrientation(context: Context, value: UiOrientation) = AppearanceSettings.setUiOrientation(context, value)

    // ---- Video ----
    fun resolutionMode(context: Context): ResolutionMode = VideoSettings.resolutionMode(context)
    fun setResolutionMode(context: Context, value: ResolutionMode) = VideoSettings.setResolutionMode(context, value)
    fun customResolution(context: Context): Pair<Int, Int>? = VideoSettings.customResolution(context)
    fun setCustomResolution(context: Context, width: Int, height: Int) =
        VideoSettings.setCustomResolution(context, width, height)
    fun carOrientation(context: Context): CarOrientation = VideoSettings.carOrientation(context)
    fun setCarOrientation(context: Context, value: CarOrientation) = VideoSettings.setCarOrientation(context, value)
    fun frameRate(context: Context): Int = VideoSettings.frameRate(context)
    fun setFrameRate(context: Context, value: Int) = VideoSettings.setFrameRate(context, value)
    fun videoBitrateKbps(context: Context): Int = VideoSettings.videoBitrateKbps(context)
    fun setVideoBitrateKbps(context: Context, value: Int) = VideoSettings.setVideoBitrateKbps(context, value)
    fun videoDpi(context: Context, width: Int, height: Int): Int = VideoSettings.videoDpi(context, width, height)
    fun autoDpi(width: Int, height: Int): Int = VideoSettings.autoDpi(width, height)
    fun videoDpiAuto(context: Context): Boolean = VideoSettings.videoDpiAuto(context)
    fun setVideoDpiAuto(context: Context, value: Boolean) = VideoSettings.setVideoDpiAuto(context, value)
    fun manualVideoDpi(context: Context): Int = VideoSettings.manualVideoDpi(context)
    fun setManualVideoDpi(context: Context, value: Int) = VideoSettings.setManualVideoDpi(context, value)
    fun aaAutoCrop(context: Context): Boolean = VideoSettings.aaAutoCrop(context)
    fun setAaAutoCrop(context: Context, value: Boolean) = VideoSettings.setAaAutoCrop(context, value)
    fun videoDownscale720p(context: Context): Boolean = VideoSettings.videoDownscale720p(context)
    fun setVideoDownscale720p(context: Context, value: Boolean) = VideoSettings.setVideoDownscale720p(context, value)
    fun applyFastVideoDefaults(context: Context) = VideoSettings.applyFastVideoDefaults(context)
    fun applyXl7VideoDefaults(context: Context) = VideoSettings.applyXl7VideoDefaults(context)
    fun aaFillMode(context: Context): AaFillMode = VideoSettings.aaFillMode(context)
    fun setAaFillMode(context: Context, value: AaFillMode) = VideoSettings.setAaFillMode(context, value)

    // ---- Audio ----
    fun aaAudioRoute(context: Context): AaAudioRoute = AudioSettings.aaAudioRoute(context)
    fun setAaAudioRoute(context: Context, value: AaAudioRoute) = AudioSettings.setAaAudioRoute(context, value)
    fun aaMicGain(context: Context): Float = AudioSettings.aaMicGain(context)
    fun setAaMicGain(context: Context, value: Float) = AudioSettings.setAaMicGain(context, value)

    // ---- Network ----
    fun wirelessCar(context: Context) = NetworkSettings.wirelessCar(context)
    fun setWirelessCar(context: Context, car: dev.caraalink.wireless.RememberedCar?) =
        NetworkSettings.setWirelessCar(context, car)
    fun connectionModeOverride(context: Context): ConnectionMode = NetworkSettings.connectionModeOverride(context)
    fun setConnectionModeOverride(context: Context, mode: ConnectionMode) =
        NetworkSettings.setConnectionModeOverride(context, mode)
    fun isWifiEnabled(context: Context): Boolean = NetworkSettings.isWifiEnabled(context)
    fun isLanReady(context: Context): Boolean = NetworkSettings.isLanReady(context)
    fun isBluetoothEnabled(context: Context): Boolean = NetworkSettings.isBluetoothEnabled(context)
    fun openBluetoothSettings(context: Context) = NetworkSettings.openBluetoothSettings(context)
    fun openWifiSettings(context: Context) = NetworkSettings.openWifiSettings(context)
    fun openHotspotSettings(context: Context) = NetworkSettings.openHotspotSettings(context)
    fun lastConnectedGateway(context: Context): String = NetworkSettings.lastConnectedGateway(context)
    fun setLastConnectedGateway(context: Context, gw: String) = NetworkSettings.setLastConnectedGateway(context, gw)
    fun lastSuccessNetworkSignature(context: Context): String = NetworkSettings.lastSuccessNetworkSignature(context)
    fun setLastSuccessNetworkSignature(context: Context, value: String) =
        NetworkSettings.setLastSuccessNetworkSignature(context, value)

    // ---- Standby ----
    fun standbyEnabled(context: Context): Boolean = StandbySettings.standbyEnabled(context)
    fun setStandbyEnabled(context: Context, value: Boolean) = StandbySettings.setStandbyEnabled(context, value)
    fun setStandbyEnabledCommitted(context: Context, value: Boolean) =
        StandbySettings.setStandbyEnabledCommitted(context, value)
    fun standbyLastAttemptMs(context: Context): Long = StandbySettings.standbyLastAttemptMs(context)
    fun setStandbyLastAttemptMs(context: Context, value: Long) = StandbySettings.setStandbyLastAttemptMs(context, value)
    fun standbyLastServerDeadNotifMs(context: Context): Long = StandbySettings.standbyLastServerDeadNotifMs(context)
    fun setStandbyLastServerDeadNotifMs(context: Context, value: Long) =
        StandbySettings.setStandbyLastServerDeadNotifMs(context, value)
    fun standbyFailures(context: Context): Int = StandbySettings.standbyFailures(context)
    fun setStandbyFailures(context: Context, value: Int) = StandbySettings.setStandbyFailures(context, value)
    fun standbyFailureSignature(context: Context): String = StandbySettings.standbyFailureSignature(context)
    fun setStandbyFailureSignature(context: Context, value: String) =
        StandbySettings.setStandbyFailureSignature(context, value)

    // ---- Debug ----
    fun verboseLogging(context: Context): Boolean = DebugSettings.verboseLogging(context)
    fun setVerboseLogging(context: Context, value: Boolean) = DebugSettings.setVerboseLogging(context, value)
    fun debugOverlay(context: Context): Boolean = DebugSettings.debugOverlay(context)
    fun setDebugOverlay(context: Context, value: Boolean) = DebugSettings.setDebugOverlay(context, value)
    fun autoSaveCrashLog(context: Context): Boolean = DebugSettings.autoSaveCrashLog(context)
    fun setAutoSaveCrashLog(context: Context, value: Boolean) = DebugSettings.setAutoSaveCrashLog(context, value)
    fun mockMode(context: Context): Boolean = DebugSettings.mockMode(context)
    fun setMockMode(context: Context, on: Boolean) = DebugSettings.setMockMode(context, on)
    fun isLowEndDevice(context: Context): Boolean = DebugSettings.isLowEndDevice(context)

    // ---- Update ----
    fun lastUpdateCheckMs(context: Context): Long = UpdateSettings.lastUpdateCheckMs(context)
    fun setLastUpdateCheckMs(context: Context, value: Long) = UpdateSettings.setLastUpdateCheckMs(context, value)
    fun changelogLastSeenVersion(context: Context): String = UpdateSettings.changelogLastSeenVersion(context)
    fun setChangelogLastSeenVersion(context: Context, value: String) =
        UpdateSettings.setChangelogLastSeenVersion(context, value)
    fun migrateLegacyUpdateOptOut(context: Context) = UpdateSettings.migrateLegacyUpdateOptOut(context)

    // ---- Language ----
    fun appLanguage(context: Context): String = LanguageSettings.appLanguage(context)
    fun setAppLanguage(context: Context, lang: String) = LanguageSettings.setAppLanguage(context, lang)
    internal fun normalizeLanguage(raw: String?): String = LanguageSettings.normalizeLanguage(raw)
    fun effectiveLanguage(context: Context): String = LanguageSettings.effectiveLanguage(context)
    fun contextWithLanguage(context: Context, lang: String): Context =
        LanguageSettings.contextWithLanguage(context, lang)

}

