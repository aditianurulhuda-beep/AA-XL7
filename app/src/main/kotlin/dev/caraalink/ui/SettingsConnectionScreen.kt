package dev.caraalink.ui

import androidx.compose.runtime.Composable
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
    SubScreen(
        title = stringResource(R.string.settings_section_connection),
        onBack = onBack,
        tag = UiTags.SETTINGS_CONNECTION_SUB_SCREEN,
    ) {
        WirelessCarRow()
        ConnectionModeRow()
        CarBluetoothAutoStartRow()
        CarBluetoothDeviceRow()
        AudioRouteRow()
        MicGainRow()
    }
}
