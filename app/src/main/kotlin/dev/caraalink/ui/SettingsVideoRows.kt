package dev.caraalink.ui

import dev.caraalink.settings.VideoSettings
import dev.caraalink.settings.DebugSettings

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.aditixl7.BuildConfig
import dev.aditixl7.R
import dev.caraalink.aa.AaReconnectBus

@Composable
internal fun CarOrientationRow() {
    val context = LocalContext.current
    var mode by rememberPrefState { VideoSettings.carOrientation(context) }
    EnumSettingRow(
        titleRes = R.string.settings_car_screen_shape,
        value = mode,
        options = listOf(
            EnumOption(VideoSettings.CarOrientation.AUTO, R.string.settings_car_screen_shape_auto),
            EnumOption(VideoSettings.CarOrientation.LANDSCAPE, R.string.settings_car_screen_shape_landscape),
            EnumOption(VideoSettings.CarOrientation.PORTRAIT, R.string.settings_car_screen_shape_portrait),
        ),
        summary = { v ->
            stringResource(
                when (v) {
                    VideoSettings.CarOrientation.AUTO -> R.string.settings_car_screen_shape_auto_desc
                    VideoSettings.CarOrientation.LANDSCAPE -> R.string.settings_car_screen_shape_landscape_desc
                    VideoSettings.CarOrientation.PORTRAIT -> R.string.settings_car_screen_shape_portrait_desc
                },
            )
        },
        onSelect = { v ->
            mode = v
            VideoSettings.setCarOrientation(context, v)
            notifyVideoChanged(context)
        },
    )
}

/** Reconnects a running AA session after a video change, like the legacy screen did. */
private fun notifyVideoChanged(context: Context) {
    val reconnect = AaReconnectBus.onVideoSettingsChanged
    if (reconnect != null) {
        Toast.makeText(context, context.getString(R.string.reconnecting_aa), Toast.LENGTH_SHORT).show()
        reconnect()
    }
}

/** Video/advanced settings migrated from the legacy preference screen. */
@Composable
internal fun VideoAdvancedSection() {
    ResolutionSection()
    DpiSection()
    AdvancedTogglesSection()
}

/** Resolution mode plus the custom inputs it gates; owns their pref state. */
@Composable
private fun ResolutionSection() {
    val context = LocalContext.current
    var resolutionMode by rememberPrefState { VideoSettings.resolutionMode(context) }
    var customWidth by rememberPrefState { VideoSettings.customResolution(context)?.first ?: 0 }
    var customHeight by rememberPrefState { VideoSettings.customResolution(context)?.second ?: 0 }
    var frameRate by rememberPrefState { VideoSettings.frameRate(context) }
    var bitrate by rememberPrefState { VideoSettings.videoBitrateKbps(context) }

    EnumSettingRow(
        titleRes = R.string.pref_video_resolution_title,
        value = resolutionMode,
        options = listOf(
            EnumOption(VideoSettings.ResolutionMode.AUTO, R.string.pref_resolution_auto),
            EnumOption(VideoSettings.ResolutionMode.CUSTOM, R.string.pref_resolution_custom),
        ),
        summary = { v -> stringResource(R.string.pref_summary_mode, v.name.lowercase()) },
        onSelect = { v ->
            if (v != resolutionMode) {
                resolutionMode = v
                VideoSettings.setResolutionMode(context, v)
                notifyVideoChanged(context)
            }
        },
    )
    // In Auto mode the custom inputs are hidden instead of showing controls
    // that don't belong to the selected mode. Every value stays stored in
    // prefs and reappears unchanged when Custom is selected again. Frame
    // rate and bitrate are read regardless of mode (see AaServiceDiscovery
    // and CarSession's fallback) -- grouped here per product request.
    if (resolutionMode == VideoSettings.ResolutionMode.CUSTOM) {
        AdvancedNumberRow(R.string.pref_custom_width_title, customWidth) { w ->
            customWidth = w
            VideoSettings.setCustomResolution(context, w, customHeight)
            notifyVideoChanged(context)
        }
        AdvancedNumberRow(R.string.pref_custom_height_title, customHeight) { h ->
            customHeight = h
            VideoSettings.setCustomResolution(context, customWidth, h)
            notifyVideoChanged(context)
        }
        AdvancedNumberRow(R.string.pref_frame_rate_title, frameRate) { v ->
            frameRate = v
            VideoSettings.setFrameRate(context, v)
            notifyVideoChanged(context)
        }
        AdvancedNumberRow(R.string.pref_bitrate_title, bitrate) { v ->
            bitrate = v
            VideoSettings.setVideoBitrateKbps(context, v)
            notifyVideoChanged(context)
        }
    }
}

/** Auto-detect DPI toggle; fully controlled so the parent can hide Manual DPI. */
@Composable
private fun DpiAutoRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    AdvancedSwitchRow(R.string.pref_dpi_auto_title, checked, onCheckedChange)
}

/** Auto/manual DPI; owns their pref state so Manual DPI can hide while auto is on. */
@Composable
private fun DpiSection() {
    val context = LocalContext.current
    var dpiAuto by rememberPrefState { VideoSettings.videoDpiAuto(context) }
    var manualDpi by rememberPrefState { VideoSettings.manualVideoDpi(context) }

    DpiAutoRow(checked = dpiAuto, onCheckedChange = { v ->
        dpiAuto = v
        VideoSettings.setVideoDpiAuto(context, v)
        notifyVideoChanged(context)
    })
    // Manual DPI is only used when auto-detect is off; hide it while auto is on.
    if (!dpiAuto) {
        AdvancedNumberRow(R.string.pref_dpi_manual_title, manualDpi) { v ->
            manualDpi = v
            VideoSettings.setManualVideoDpi(context, v)
            notifyVideoChanged(context)
        }
    }
}

/** Fill mode plus the advanced on/off toggles; owns their pref state. */
@Composable
private fun AdvancedTogglesSection() {
    val context = LocalContext.current
    var autoCrop by rememberPrefState { VideoSettings.aaAutoCrop(context) }
    var downscale by rememberPrefState { VideoSettings.videoDownscale720p(context) }
    var fillMode by rememberPrefState { VideoSettings.aaFillMode(context) }
    var debugOverlay by rememberPrefState { DebugSettings.debugOverlay(context) }
    var autoSaveCrashLog by rememberPrefState { DebugSettings.autoSaveCrashLog(context) }

    AdvancedSwitchRow(R.string.pref_auto_crop_title, autoCrop) { v ->
        autoCrop = v
        VideoSettings.setAaAutoCrop(context, v)
        notifyVideoChanged(context)
    }
    AdvancedSwitchRow(R.string.pref_downscale_title, downscale) { v ->
        downscale = v
        VideoSettings.setVideoDownscale720p(context, v)
        notifyVideoChanged(context)
    }
    EnumSettingRow(
        titleRes = R.string.pref_fill_mode_title,
        value = fillMode,
        options = listOf(
            EnumOption(VideoSettings.AaFillMode.FIT, R.string.pref_fill_fit),
            EnumOption(VideoSettings.AaFillMode.FILL, R.string.pref_fill_fill),
        ),
        summary = { v -> v.name.lowercase() },
        onSelect = { v ->
            if (v != fillMode) {
                fillMode = v
                VideoSettings.setAaFillMode(context, v)
                notifyVideoChanged(context)
            }
        },
    )
    if (BuildConfig.DEBUG) {
        AdvancedSwitchRow(R.string.pref_debug_overlay_title, debugOverlay) { v ->
            debugOverlay = v
            DebugSettings.setDebugOverlay(context, v)
        }
    }
    AdvancedSwitchRow(R.string.pref_crash_log_title, autoSaveCrashLog) { v ->
        autoSaveCrashLog = v
        DebugSettings.setAutoSaveCrashLog(context, v)
    }
}
