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
