package dev.caraalink.ui

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource

import dev.aditixl7.R
import dev.caraalink.settings.AppearanceSettings
import dev.caraalink.settings.activityInfoOrientation

/** Row to change the app's screen orientation (auto, landscape, or portrait). */
@Composable
internal fun UiOrientationRow(activity: Activity) {
    val context = LocalContext.current
    var value by rememberPrefState { AppearanceSettings.uiOrientation(context) }
    // Applied on select -- which also closes the dropdown, the moment the
    // old dialog-close effect applied it. The Activity is passed directly:
    // LocalContext here is a wrapped context whose chain may not reach it.
    EnumSettingRow(
        titleRes = R.string.settings_ui_orientation,
        value = value,
        options = listOf(
            EnumOption(AppearanceSettings.UiOrientation.AUTO, R.string.settings_ui_orientation_auto),
            EnumOption(AppearanceSettings.UiOrientation.LANDSCAPE, R.string.settings_ui_orientation_landscape),
            EnumOption(AppearanceSettings.UiOrientation.PORTRAIT, R.string.settings_ui_orientation_portrait),
        ),
        summary = { v ->
            stringResource(
                when (v) {
                    AppearanceSettings.UiOrientation.AUTO -> R.string.settings_ui_orientation_auto
                    AppearanceSettings.UiOrientation.LANDSCAPE -> R.string.settings_ui_orientation_landscape
                    AppearanceSettings.UiOrientation.PORTRAIT -> R.string.settings_ui_orientation_portrait
                },
            )
        },
        onSelect = { v ->
            value = v
            AppearanceSettings.setUiOrientation(context, v)
            applyUiOrientation(activity, v)
        },
    )
}

/** Apply the chosen app orientation immediately (global, no restart). */
private fun applyUiOrientation(activity: Activity, value: AppearanceSettings.UiOrientation) {
    activity.requestedOrientation = value.activityInfoOrientation()
}
