package dev.caraalink.ui

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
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
import androidx.compose.ui.unit.sp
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

private const val MIC_GAIN_STEP = 0.1f

/** The remembered car, with Forget; hidden when there is none. */
@Composable
internal fun WirelessCarRow() {
    val context = LocalContext.current
    var car by rememberPrefState { NetworkSettings.wirelessCar(context) }
    val name = car?.name ?: return
    DashGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(stringResource(R.string.settings_wireless_car), style = MaterialTheme.typography.bodyLarge)
            },
            supportingContent = { Text(name) },
            leadingContent = {
                Icon(
                    painterResource(R.drawable.ic_car),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            trailingContent = {
                TextButton(onClick = {
                    DiagnosticLogger(context, "ui").log("forget wireless car")
                    NetworkSettings.setWirelessCar(context, null)
                    car = null
                }) { Text(stringResource(R.string.settings_forget), fontWeight = FontWeight.Bold) }
            },
        )
    }
}

/** Override connection mode: Auto (default), USB, or Wireless. */
@Composable
internal fun ConnectionModeRow() {
    val context = LocalContext.current
    var mode by rememberPrefState { NetworkSettings.connectionModeOverride(context) }
    EnumSettingRow(
        titleRes = R.string.settings_connection_mode,
        value = mode,
        options = listOf(
            EnumOption(NetworkSettings.ConnectionMode.AUTO, R.string.settings_connection_mode_auto),
            EnumOption(NetworkSettings.ConnectionMode.USB, R.string.settings_connection_mode_usb),
            EnumOption(NetworkSettings.ConnectionMode.WIRELESS, R.string.settings_connection_mode_wireless),
        ),
        summary = { v ->
            stringResource(
                when (v) {
                    NetworkSettings.ConnectionMode.AUTO -> R.string.settings_connection_mode_auto_desc
                    NetworkSettings.ConnectionMode.USB -> R.string.settings_connection_mode_usb_desc
                    NetworkSettings.ConnectionMode.WIRELESS -> R.string.settings_connection_mode_wireless_desc
                },
            )
        },
        onSelect = { v ->
            mode = v
            NetworkSettings.setConnectionModeOverride(context, v)
        },
    )
}

@Composable
internal fun CarNameRow() {
    val context = LocalContext.current
    var name by rememberPrefState { AppearanceSettings.carDisplayName(context) }
    DashGroup {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.settings_car_name),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
            )
            val focusManager = LocalFocusManager.current
            OutlinedTextField(
                value = name,
                onValueChange = { v ->
                    if (v.length <= 10) {
                        name = v
                        AppearanceSettings.setCarDisplayName(context, v)
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(R.string.settings_car_name_hint),
                style = MaterialTheme.typography.bodySmall,
                color = Dash.muted,
            )
        }
    }
}

@Composable
internal fun CarBluetoothAutoStartRow() {
    val context = LocalContext.current
    var on by rememberPrefState { CarBluetoothSettings.autoStartOnCarBluetooth(context) }
    DashGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(
                    stringResource(R.string.settings_auto_start_car_bluetooth),
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            supportingContent = { Text(stringResource(R.string.settings_auto_start_car_bluetooth_desc)) },
            trailingContent = {
                ThemedSwitch(checked = on, onCheckedChange = { v ->
                    on = v
                    CarBluetoothSettings.setAutoStartOnCarBluetooth(context, v)
                })
            },
        )
    }
}

/**
 * Row to select the remembered car's Bluetooth head unit.
 * Shows the currently remembered device (or "Not set") and opens a picker
 * dialog with paired Bluetooth devices when tapped.
 *
 * If [BLUETOOTH_CONNECT] is not granted, shows a permission warning with an
 * "Open app settings" fallback so the user can grant it manually (some OEMs,
 * e.g. MIUI/Xiaomi, do not always surface the runtime dialog).
 */
@Composable
internal fun CarBluetoothDeviceRow() {
    val context = LocalContext.current
    var savedAddress by rememberPrefState { CarBluetoothSettings.carBluetoothAddress(context) }
    val savedName = CarBluetoothSettings.carBluetoothName(context)
    val displayName = if (!savedName.isNullOrBlank()) savedName else savedAddress.orEmpty()
    val showText = if (displayName.isNotBlank()) {
        displayName
    } else {
        stringResource(R.string.settings_car_bluetooth_not_set)
    }
    val hasBtConnect = hasBluetoothConnect(context)
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    var showPicker by remember { mutableStateOf(false) }
    var pairedDevices by remember { mutableStateOf<List<CarBluetoothSettings.PairedDevice>>(emptyList()) }
    var btEnabled by remember { mutableStateOf(false) }

    // Keep the picker's device list in sync with the system Bluetooth state:
    // when the user turns Bluetooth on in system settings and comes back,
    // the paired devices are loaded without needing to reopen the picker.
    DisposableEffect(showPicker) {
        if (!showPicker) return@DisposableEffect onDispose { }
        val manager = context.getSystemService(BluetoothManager::class.java)
        fun refresh() {
            val adapter = manager?.adapter
            val enabled = adapter?.isEnabled == true
            btEnabled = enabled
            pairedDevices = if (!enabled) {
                emptyList()
            } else {
                CarBluetoothSettings.pairedDevices(context)
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        refresh()
        lifecycle.addObserver(observer)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: Intent?) = refresh()
        }
        val registered = runCatching {
            context.registerReceiver(receiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        }.isSuccess
        onDispose {
            lifecycle.removeObserver(observer)
            if (registered) runCatching { context.unregisterReceiver(receiver) }
        }
    }

    DashGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(
                    stringResource(R.string.settings_car_bluetooth_head_unit),
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            supportingContent = {
                Column(Modifier.fillMaxWidth()) {
                    if (!hasBtConnect) {
                        Text(
                            stringResource(R.string.settings_car_bluetooth_permission_needed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else {
                        Text(
                            showText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            trailingContent = {
                if (!hasBtConnect) {
                    TextButton(onClick = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${context.packageName}"),
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }) { Text(stringResource(R.string.settings_open_app_settings)) }
                } else {
                    OutlinedButton(onClick = {
                        val manager = context.getSystemService(BluetoothManager::class.java)
                        val adapter = manager?.adapter
                        val enabled = adapter?.isEnabled == true
                        btEnabled = enabled
                        pairedDevices = if (!enabled) {
                            emptyList()
                        } else {
                            CarBluetoothSettings.pairedDevices(context)
                        }
                        showPicker = true
                    }) { Text(stringResource(R.string.settings_choose)) }
                }
            },
        )

        if (showPicker) {
            BluetoothPickerDialog(
                context = context,
                onDismissRequest = { showPicker = false },
                devices = pairedDevices,
                btEnabled = btEnabled,
                onDeviceSelected = { device ->
                    CarBluetoothSettings.rememberCarBluetoothDevice(context, device)
                    savedAddress = device.address
                    showPicker = false
                },
            )
        }
    }
}

/** Simple dialog listing paired Bluetooth devices to pick the car head unit. */
@Composable
private fun BluetoothPickerDialog(
    context: Context,
    onDismissRequest: () -> Unit,
    devices: List<CarBluetoothSettings.PairedDevice>,
    btEnabled: Boolean,
    onDeviceSelected: (CarBluetoothSettings.PairedDevice) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(R.string.settings_car_bluetooth_choose_device)) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                if (!btEnabled) {
                    Text(
                        text = stringResource(R.string.settings_car_bluetooth_bt_off),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { NetworkSettings.openBluetoothSettings(context) },
                    ) {
                        Text(stringResource(R.string.settings_turn_on_bluetooth))
                    }
                } else if (devices.isEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_car_bluetooth_no_paired),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    devices.forEach { device ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { onDeviceSelected(device) },
                            headlineContent = { Text(device.name, style = MaterialTheme.typography.bodyLarge) },
                            supportingContent = {
                                Text(
                                    device.address,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            OutlinedButton(onClick = onDismissRequest) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
internal fun AudioRouteRow() {
    val context = LocalContext.current
    var route by rememberPrefState { AudioSettings.aaAudioRoute(context) }
    EnumSettingRow(
        titleRes = R.string.settings_audio_route,
        value = route,
        options = listOf(
            EnumOption(AudioSettings.AaAudioRoute.BT_PREFERRED, R.string.settings_audio_route_bt_preferred),
            EnumOption(AudioSettings.AaAudioRoute.DEVICE_ONLY, R.string.settings_audio_route_device_only),
            EnumOption(AudioSettings.AaAudioRoute.PHONE_DIRECT, R.string.settings_audio_route_phone_direct),
        ),
        summary = { v ->
            stringResource(
                when (v) {
                    AudioSettings.AaAudioRoute.BT_PREFERRED -> R.string.settings_audio_route_bt_preferred
                    AudioSettings.AaAudioRoute.DEVICE_ONLY -> R.string.settings_audio_route_device_only
                    AudioSettings.AaAudioRoute.PHONE_DIRECT -> R.string.settings_audio_route_phone_direct
                },
            )
        },
        onSelect = { v ->
            route = v
            AudioSettings.setAaAudioRoute(context, v)
        },
    )
}

/** Microphone gain slider: 0.1x – 5.0x (default 1.0x). */
@Composable
internal fun MicGainRow() {
    val context = LocalContext.current
    var gain by rememberPrefState { AudioSettings.aaMicGain(context) }
    DashGroup {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.settings_mic_gain),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "%.1fx".format(gain),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                modifier = Modifier.fillMaxWidth(),
                value = gain,
                onValueChange = { v ->
                    gain = v
                    AudioSettings.setAaMicGain(context, v)
                },
                valueRange = AudioSettings.AA_MIC_GAIN_MIN..AudioSettings.AA_MIC_GAIN_MAX,
                steps = ((AudioSettings.AA_MIC_GAIN_MAX - AudioSettings.AA_MIC_GAIN_MIN) / MIC_GAIN_STEP).toInt(),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                ),
            )
            Text(
                stringResource(R.string.settings_mic_gain_summary),
                style = MaterialTheme.typography.bodySmall,
                color = Dash.muted,
            )
        }
    }
}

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
