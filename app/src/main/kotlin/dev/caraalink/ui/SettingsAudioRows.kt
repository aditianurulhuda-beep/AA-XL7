package dev.caraalink.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

import dev.aditixl7.R
import dev.caraalink.settings.AudioSettings
import dev.caraalink.ui.theme.Dash

private const val MIC_GAIN_STEP = 0.1f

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
