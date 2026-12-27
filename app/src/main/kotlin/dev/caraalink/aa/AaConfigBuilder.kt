package dev.caraalink.aa

import android.content.Context

import dev.caraalink.link.CarScreenInfo
import dev.caraalink.settings.AudioSettings
import dev.caraalink.settings.VideoSettings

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
        // Auto-crop margin and FILL mode both solve the same 16:9-vs-car-panel
        // aspect mismatch, in conflicting ways: the margin asks AA to
        // pre-crop its own video, while FILL then crops our already-cropped
        // render to fill the screen on top of that -- confirmed live, this
        // combination double-crops ("fill made it worse"). They're mutually
        // exclusive: FIT relies on the margin for a clean no-letterbox fit;
        // FILL needs the full uncropped frame to crop from itself.
        val autoCropFit = snapshot.autoCrop && snapshot.fillMode == VideoSettings.AaFillMode.FIT
        val (widthMargin, heightMargin) = if (autoCropFit) {
            AaMarginCalculator.autoMargin(resolution, carSize.width, carSize.height)
        } else 0 to 0
        return AaServiceDiscovery.Config(
            resolution = resolution,
            frameRate = if (snapshot.frameRateSetting >= 60) AaServiceDiscovery.FPS_60 else AaServiceDiscovery.FPS_30,
            density = density,
            // Advertise the touchscreen at the CONTENT size, not the full video
            // frame -- confirmed from mrmees/open-android-auto's own docs
            // (docs/video-resolution.md, GPL-3.0, facts only): "Touches in the
            // content region map to full AA coordinate space (0-remoteWidth x
            // 0-remoteHeight)", where remoteWidth/Height are the content
            // dimensions, not the margin-padded frame. AaCarPresentation/
            // AaPreviewActivity now map touch events into that same content
            // space (see their own comment), so this has to match or AA
            // misinterprets the range -- this was advertising the full frame
            // size while touch was sent in full-frame coords too, which is
            // internally consistent but wrong per the protocol: AA was always
            // expecting content-space coordinates on the wire.
            touchWidth = (resolution.width - widthMargin).coerceAtLeast(1),
            touchHeight = (resolution.height - heightMargin).coerceAtLeast(1),
            widthMargin = widthMargin, heightMargin = heightMargin,
            phoneMediaAudio = snapshot.phoneMediaAudio,
        )
    }

    // Same principle as Custom resolution above: a manually-set DPI is
    // still the owner's explicit choice, honoured in preview too --
    // only the *auto* case gets overridden with the phone's own density.
    private fun resolveDensity(
        snapshot: AaServiceDiscovery.SettingsSnapshot,
        resolution: AaServiceDiscovery.AaResolution,
        phoneMetrics: AaServiceDiscovery.PhoneMetrics,
        preview: Boolean,
    ): Int =
        if (preview && snapshot.dpiAuto) {
            phoneMetrics.densityDpi
        } else if (snapshot.dpiAuto) {
            VideoSettings.autoDpi(resolution.width, resolution.height)
        } else {
            snapshot.manualDpi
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
            CarScreenInfo.width,
            CarScreenInfo.height,
            CarScreenInfo.isPortrait,
        )
        val phoneMetrics = AaServiceDiscovery.PhoneMetrics(
            metrics.widthPixels, metrics.heightPixels, metrics.densityDpi,
        )
        return resolveConfig(snapshot, carSize, phoneMetrics, preview)
    }
}
