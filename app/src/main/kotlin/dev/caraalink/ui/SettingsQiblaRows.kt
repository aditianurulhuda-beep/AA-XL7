package dev.caraalink.ui

import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import dev.aditixl7.R
import dev.caraalink.settings.QiblaSettings
import dev.caraalink.ui.theme.Dash

/** Opt-in toggle for the Qibla page; the page entry appears once enabled. */
@Composable
internal fun QiblaFeatureRows(onOpenQibla: () -> Unit) {
    val context = LocalContext.current
    var enabled by rememberPrefState { QiblaSettings.enabled(context) }
    DashGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(stringResource(R.string.settings_qibla_title), style = MaterialTheme.typography.bodyLarge)
            },
            supportingContent = {
                Text(stringResource(R.string.settings_qibla_supporting), color = Dash.muted)
            },
            trailingContent = {
                Switch(
                    checked = enabled,
                    onCheckedChange = { on ->
                        enabled = on
                        QiblaSettings.setEnabled(context, on)
                    },
                    modifier = Modifier.testTag(UiTags.SETTINGS_QIBLA_TOGGLE),
                )
            },
        )
        if (enabled) {
            SettingsRow(
                icon = painterResource(R.drawable.ic_qibla),
                label = stringResource(R.string.settings_qibla_open),
                tag = UiTags.SETTINGS_QIBLA_OPEN,
                onClick = onOpenQibla,
            )
        }
    }
}
