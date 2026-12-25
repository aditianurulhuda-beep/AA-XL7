package dev.caraalink.ui

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.aditixl7.R

/**
 * Sub-page holding all connection-related settings so the main Settings screen
 * stays short. Back returns to Settings.
 *
 * [activity] is passed explicitly because [UiOrientationRow] needs the real
 * Activity: `LocalContext.current` here may be a wrapped context whose chain
 * does not reach the Activity, so a hard `as Activity` cast can throw
 * `ClassCastException`.
 */
@Composable
fun SettingsConnectionScreen(
    activity: Activity,
    onBack: () -> Unit,
) {
    SubScreen(stringResource(R.string.settings_section_connection), onBack) {
        WirelessCarRow()
        ConnectionModeRow()
        CarBluetoothAutoStartRow()
        CarBluetoothDeviceRow()
        AudioRouteRow()
        MicGainRow()
        UiOrientationRow(activity)
        CarNameRow()
    }
}
