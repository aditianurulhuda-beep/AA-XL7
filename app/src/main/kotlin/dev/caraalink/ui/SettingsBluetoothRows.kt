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

/** Loads paired Bluetooth devices and whether Bluetooth is enabled. Shared by the picker refresh paths. */
private fun loadPairedBluetoothDevices(context: Context): Pair<Boolean, List<CarBluetoothSettings.PairedDevice>> {
    val manager = context.getSystemService(BluetoothManager::class.java)
    val adapter = manager?.adapter
    val enabled = adapter?.isEnabled == true
    val devices = if (!enabled) emptyList() else CarBluetoothSettings.pairedDevices(context)
    return enabled to devices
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
        fun refresh() {
            val (enabled, devices) = loadPairedBluetoothDevices(context)
            btEnabled = enabled
            pairedDevices = devices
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
                        val (enabled, devices) = loadPairedBluetoothDevices(context)
                        btEnabled = enabled
                        pairedDevices = devices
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


