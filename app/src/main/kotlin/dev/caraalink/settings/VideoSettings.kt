package dev.caraalink.settings

import android.content.Context

typealias ResolutionMode = AppSettings.ResolutionMode
typealias CarOrientation = AppSettings.CarOrientation
typealias AaFillMode = AppSettings.AaFillMode

/** Video / Android Auto resolution settings. */
object VideoSettings {

    fun resolutionMode(context: Context): ResolutionMode =
        enumPref(context, PreferenceKeys.VIDEO_RESOLUTION_MODE, ResolutionMode.AUTO)
    fun setResolutionMode(context: Context, value: ResolutionMode) =
        setEnum(context, PreferenceKeys.VIDEO_RESOLUTION_MODE, value)

    /** Only meaningful when [resolutionMode] is CUSTOM; null falls back to AUTO behavior. */
    fun customResolution(context: Context): Pair<Int, Int>? {
        val w = prefs(context).getString(PreferenceKeys.VIDEO_RESOLUTION_CUSTOM_WIDTH, null)?.toIntOrNull()
        val h = prefs(context).getString(PreferenceKeys.VIDEO_RESOLUTION_CUSTOM_HEIGHT, null)?.toIntOrNull()
        return if (w != null && h != null) w to h else null
    }
    fun setCustomResolution(context: Context, width: Int, height: Int) =
        prefs(context).edit {
            putString(PreferenceKeys.VIDEO_RESOLUTION_CUSTOM_WIDTH, width.toString())
            putString(PreferenceKeys.VIDEO_RESOLUTION_CUSTOM_HEIGHT, height.toString())
        }

    /**
     * Shape of the actual head unit panel -- picks which AA resolution set
     * is valid. Defaults to AUTO, which goes by what the car itself reported
     * in its `CONFIG_CAPTURE` ([dev.caraalink.link.CarScreenInfo]); the
     * manual landscape/portrait options stay for when that hasn't happened
     * yet (e.g. the on-phone preview before ever connecting to a car) or the
     * car is wrong/unavailable.
     */
    fun carOrientation(context: Context): CarOrientation =
        enumPref(context, PreferenceKeys.CAR_ORIENTATION, CarOrientation.AUTO)
    fun setCarOrientation(context: Context, value: CarOrientation) =
        setEnum(context, PreferenceKeys.CAR_ORIENTATION, value)

    fun frameRate(context: Context): Int =
        prefs(context).getString(PreferenceKeys.VIDEO_FRAME_RATE, VideoConstants.DEFAULT_FRAME_RATE.toString())
            ?.toIntOrNull() ?: VideoConstants.DEFAULT_FRAME_RATE
    fun setFrameRate(context: Context, value: Int) =
        prefs(context).edit { putString(PreferenceKeys.VIDEO_FRAME_RATE, value.toString()) }

    fun videoBitrateKbps(context: Context): Int =
        prefs(context).getString(PreferenceKeys.VIDEO_BITRATE_KBPS, VideoConstants.DEFAULT_BITRATE_KBPS.toString())
            ?.toIntOrNull() ?: VideoConstants.DEFAULT_BITRATE_KBPS
    fun setVideoBitrateKbps(context: Context, value: Int) =
        prefs(context).edit { putString(PreferenceKeys.VIDEO_BITRATE_KBPS, value.toString()) }

    /**
     * Auto-detect replicates the exact formula CarDisplay.attach() already
     * uses for the car's own virtual display -- scaled off the video's own
     * [width]x[height], not the phone's screen density (that sized the car
     * home screen correctly; the phone's own density has nothing to do with
     * how big things render on the car's panel). Manual is a straight AA
     * `density` value.
     */
    fun videoDpi(context: Context, width: Int, height: Int): Int {
        if (videoDpiAuto(context)) {
            return autoDpi(width, height)
        }
        return manualVideoDpi(context)
    }

    /** Pure auto-DPI formula; see [videoDpi]. Kept Android-free so config resolution can be unit tested. */
    fun autoDpi(width: Int, height: Int): Int =
        (minOf(width, height) / VideoConstants.BASE_WIDTH * VideoConstants.REFERENCE_DPI)
            .toInt().coerceIn(VideoConstants.DPI_MIN, VideoConstants.DPI_MAX)

    /** True if the auto-DPI formula is in use; false means a manual value was set. */
    fun videoDpiAuto(context: Context): Boolean =
        prefs(context).getBoolean(PreferenceKeys.VIDEO_DPI_AUTO, true)
    fun setVideoDpiAuto(context: Context, value: Boolean) =
        prefs(context).edit { putBoolean(PreferenceKeys.VIDEO_DPI_AUTO, value) }

    fun manualVideoDpi(context: Context): Int =
        prefs(context).getString(PreferenceKeys.VIDEO_DPI_MANUAL, VideoConstants.DEFAULT_MANUAL_DPI.toString())
            ?.toIntOrNull() ?: VideoConstants.DEFAULT_MANUAL_DPI
    fun setManualVideoDpi(context: Context, value: Int) =
        prefs(context).edit { putString(PreferenceKeys.VIDEO_DPI_MANUAL, value.toString()) }

    fun aaAutoCrop(context: Context): Boolean =
        prefs(context).getBoolean(PreferenceKeys.AA_AUTO_CROP, true)
    fun setAaAutoCrop(context: Context, value: Boolean) =
        prefs(context).edit { putBoolean(PreferenceKeys.AA_AUTO_CROP, value) }

    /**
     * Separate from Custom resolution (which is an exact owner-typed WxH):
     * a one-tap "send AA a smaller frame" toggle. AA's own adaptive bitrate
     * is out of our control (confirmed: no bitrate field in its
     * VideoConfiguration proto at all -- see AaServiceDiscovery docs), so the
     * one lever left for blockiness is fewer pixels per frame at the same
     * bitrate. Only applies to the plain auto-resolution path -- Custom
     * resolution still wins outright when it's set.
     */
    fun videoDownscale720p(context: Context): Boolean =
        prefs(context).getBoolean(PreferenceKeys.VIDEO_DOWNSCALE_720P, true)
    fun setVideoDownscale720p(context: Context, value: Boolean) =
        prefs(context).edit { putBoolean(PreferenceKeys.VIDEO_DOWNSCALE_720P, value) }

    /** Moves every install once onto 720p at 30 fps, which tested much faster than 1080p at 60. */
    fun applyFastVideoDefaults(context: Context) {
        val p = prefs(context)
        if (p.getBoolean(PreferenceKeys.FAST_VIDEO_DEFAULTS, false)) return
        p.edit {
            putBoolean(PreferenceKeys.VIDEO_DOWNSCALE_720P, true)
            putString(PreferenceKeys.VIDEO_FRAME_RATE, VideoConstants.DEFAULT_FRAME_RATE.toString())
            putBoolean(PreferenceKeys.FAST_VIDEO_DEFAULTS, true)
        }
    }

    /** XL7 head unit is 800x480 (WVGA); prefer native 800x480 at 30 fps over 720p. */
    fun applyXl7VideoDefaults(context: Context) {
        val p = prefs(context)
        if (p.getBoolean(PreferenceKeys.XL7_VIDEO_DEFAULTS, false)) return
        p.edit {
            putBoolean(PreferenceKeys.VIDEO_DOWNSCALE_720P, false)
            putString(PreferenceKeys.VIDEO_FRAME_RATE, VideoConstants.DEFAULT_FRAME_RATE.toString())
            putBoolean(PreferenceKeys.XL7_VIDEO_DEFAULTS, true)
        }
    }

    /**
     * AA only offers 9 fixed resolutions (see AaServiceDiscovery), none of
     * which matches CarbitLink's own 2.67:1 panel (confirmed: 1920x720) -- so
     * AA's video can never exactly fill that screen no matter which of the 9
     * is picked. FIT (default) letterboxes/pillarboxes so nothing is ever
     * cropped; FILL scales up to cover the whole panel at the cost of
     * clipping some of AA's UI off the top/bottom or sides.
     */
    fun aaFillMode(context: Context): AaFillMode =
        enumPref(context, PreferenceKeys.AA_FILL_MODE, AaFillMode.FIT)
    fun setAaFillMode(context: Context, value: AaFillMode) =
        setEnum(context, PreferenceKeys.AA_FILL_MODE, value)
}
