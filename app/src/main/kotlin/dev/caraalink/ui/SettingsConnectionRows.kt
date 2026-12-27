package dev.caraalink.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

import dev.aditixl7.R
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.settings.AppearanceSettings
import dev.caraalink.settings.NetworkSettings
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
