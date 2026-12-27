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


