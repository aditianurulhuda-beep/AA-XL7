package dev.caraalink.ui

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

import dev.aditixl7.R
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.settings.NetworkSettings
import dev.caraalink.settings.AppearanceSettings
import dev.caraalink.settings.AudioSettings
import dev.caraalink.settings.CarBluetoothSettings
import dev.caraalink.settings.activityInfoOrientation
import dev.caraalink.ui.theme.Dash


/** The remembered car, with Forget; hidden when there is none. */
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

