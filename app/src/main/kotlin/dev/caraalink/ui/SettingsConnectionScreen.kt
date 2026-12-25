package dev.caraalink.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.aditixl7.R

/**
 * Sub-page holding all connection-related settings so the main Settings screen
 * stays short. Back returns to Settings.
 */
@Composable
fun SettingsConnectionScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    SubScreen(stringResource(R.string.settings_section_connection), onBack) {
        WirelessCarRow()
        ConnectionModeRow()
        CarBluetoothAutoStartRow()
        CarBluetoothDeviceRow()
        AudioRouteRow()
        MicGainRow()
        UiOrientationRow(context as android.app.Activity)
        CarNameRow()
    }
}
