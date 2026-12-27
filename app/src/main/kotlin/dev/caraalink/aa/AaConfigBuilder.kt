package dev.caraalink.aa

import dev.caraalink.settings.VideoSettings
import dev.caraalink.settings.AudioSettings

import android.content.Context

/**
 * Config building helpers extracted from [AaServiceDiscovery].
 */
object AaConfigBuilder {

    fun resolveConfig(
        snapshot: AaServiceDiscovery.SettingsSnapshot,
        carSize: AaServiceDiscovery.CarSize,
        phoneMetrics: AaServiceDiscovery.PhoneMetrics,
        preview: Boolean = false,
    ): AaServiceDiscovery.Config {
        val customWh = if (snapshot.resolutionMode == VideoSettings.ResolutionMode.CUSTOM) {
            snapshot.customResolution
        } else {
            null
        }
        val portrait = AaResolutionPicker.resolvePortrait(snapshot, customWh, carSize, phoneMetrics, preview)
        val resolution = AaResolutionPicker.resolveResolution(snapshot, customWh, portrait, phoneMetrics, preview)
        val density = resolveDensity(snapshot, resolution, phoneMetrics, preview)
        val autoCropFit = snapshot.autoCrop && snapshot.fillMode == VideoSettings.AaFillMode.FIT
        val (widthMargin, heightMargin) = if (autoCropFit) {
            AaMarginCalculator.autoMargin(resolution, carSize.width, carSize.height)
        } else 0 to 0
        return AaServiceDiscovery.Config(
            resolution = resolution,
            frameRate = if (snapshot.frameRateSetting >= 60) AaServiceDiscovery.FPS_60 else AaServiceDiscovery.FPS_30,
            density = density,
            touchWidth = (resolution.width - widthMargin).coerceAtLeast(1),
            touchHeight = (resolution.height - heightMargin).coerceAtLeast(1),
            widthMargin = widthMargin, heightMargin = heightMargin,
            phoneMediaAudio = snapshot.phoneMediaAudio,
        )
    }

    private fun resolveDensity(
        snapshot: AaServiceDiscovery.SettingsSnapshot,
        resolution: AaServiceDiscovery.AaResolution,
        phoneMetrics: AaServiceDiscovery.PhoneMetrics,
        preview: Boolean,
    ): Int {
        return if (preview && snapshot.dpiAuto) {
            phoneMetrics.densityDpi
        } else if (snapshot.dpiAuto) {
            VideoSettings.autoDpi(resolution.width, resolution.height)
        } else {
            snapshot.manualDpi
        }
    }

    /** Thin settings-reading wrapper over [resolveConfig]. */
    fun configFromSettings(context: Context, preview: Boolean = false): AaServiceDiscovery.Config {
        val metrics = context.resources.displayMetrics
        val snapshot = AaServiceDiscovery.SettingsSnapshot(
            resolutionMode = VideoSettings.resolutionMode(context),
            customResolution = VideoSettings.customResolution(context),
            carOrientation = VideoSettings.carOrientation(context),
            downscale720p = VideoSettings.videoDownscale720p(context),
            frameRateSetting = VideoSettings.frameRate(context),
            dpiAuto = VideoSettings.videoDpiAuto(context),
            manualDpi = VideoSettings.manualVideoDpi(context),
            autoCrop = VideoSettings.aaAutoCrop(context),
            fillMode = VideoSettings.aaFillMode(context),
            phoneMediaAudio = AudioSettings.aaAudioRoute(context) == AudioSettings.AaAudioRoute.PHONE_DIRECT,
        )
        val carSize = AaServiceDiscovery.CarSize(
            dev.caraalink.link.CarScreenInfo.width,
            dev.caraalink.link.CarScreenInfo.height,
            dev.caraalink.link.CarScreenInfo.isPortrait,
        )
        val phoneMetrics = AaServiceDiscovery.PhoneMetrics(
            metrics.widthPixels, metrics.heightPixels, metrics.densityDpi,
        )
        return resolveConfig(snapshot, carSize, phoneMetrics, preview)
    }
}
