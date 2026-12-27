package dev.caraalink.aa

import dev.caraalink.settings.VideoSettings

/**
 * Resolution + orientation picking helpers extracted from [AaServiceDiscovery].
 */
object AaResolutionPicker {

    fun resolvePortrait(
        snapshot: AaServiceDiscovery.SettingsSnapshot,
        customWh: Pair<Int, Int>?,
        carSize: AaServiceDiscovery.CarSize,
        phoneMetrics: AaServiceDiscovery.PhoneMetrics,
        preview: Boolean,
    ): Boolean {
        // Car orientation/resolution settings (and CarScreenInfo, which only
        // ever reflects the last REAL car connected) describe the car's own
        // panel, not whatever phone happens to be running the preview --
        // using them here produced a landscape 1920x1080 feed on a portrait
        // phone screen, confirmed from a real log. Preview always matches
        // the phone's own current screen shape and size instead.
        // A Custom resolution is still the owner's explicit choice -- preview
        // should honour it like the real car does, not silently override it
        // with phone-matched auto-sizing. Preview only takes over orientation
        // and sizing when the owner hasn't set a specific custom target.
        return if (preview && customWh == null) {
            phoneMetrics.heightPixels >= phoneMetrics.widthPixels
        } else if (customWh != null) {
            customWh.second > customWh.first
        } else {
            when (snapshot.carOrientation) {
                VideoSettings.CarOrientation.PORTRAIT -> true
                VideoSettings.CarOrientation.LANDSCAPE -> false
                VideoSettings.CarOrientation.AUTO -> carSize.isPortrait ?: false
            }
        }
    }

    fun resolveResolution(
        snapshot: AaServiceDiscovery.SettingsSnapshot,
        customWh: Pair<Int, Int>?,
        portrait: Boolean,
        phoneMetrics: AaServiceDiscovery.PhoneMetrics,
        preview: Boolean,
    ): AaServiceDiscovery.AaResolution {
        // "Downscale resolution" (Settings > Video), separate from Custom
        // resolution -- Custom is an exact owner-typed WxH; this is a
        // simpler one-tap "send AA 720p instead of 1080p" for when AA's own
        // adaptive bitrate is making 1080p blocky. Only changes what the
        // *default* (non-custom) path resolves to -- Custom resolution
        // still wins outright below when it's set.
        val candidates = AaServiceDiscovery.AaResolution.values().filter { (it.height > it.width) == portrait }
        val defaultRes = if (snapshot.downscale720p) {
            if (portrait) AaServiceDiscovery.AaResolution.R720X1280 else AaServiceDiscovery.AaResolution.R1280X720
        } else if (portrait) {
            AaServiceDiscovery.AaResolution.R720X1280
        } else {
            AaServiceDiscovery.AaResolution.R800X480
        }
        return if (customWh != null) {
            val (w, h) = customWh
            candidates.minByOrNull { kotlin.math.abs(it.width * it.height - w * h) } ?: defaultRes
        } else if (preview) {
            candidates.minByOrNull {
                kotlin.math.abs(it.width * it.height - phoneMetrics.widthPixels * phoneMetrics.heightPixels)
            } ?: defaultRes
        } else {
            defaultRes
        }
    }
}
