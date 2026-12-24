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
import androidx.compose.ui.res.stringResource
import dev.aditixl7.R
import dev.caraalink.settings.QiblaSettings
import dev.caraalink.ui.theme.Dash

/** Opt-in toggle that adds the Qibla mode to the top-bar switcher. */
@Composable
internal fun QiblaFeatureRows(onEnabledChange: (Boolean) -> Unit = {}) {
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
                ThemedSwitch(
                    checked = enabled,
                    onCheckedChange = { on ->
                        enabled = on
                        QiblaSettings.setEnabled(context, on)
                        onEnabledChange(on)
                    },
                    modifier = Modifier.testTag(UiTags.SETTINGS_QIBLA_TOGGLE),
                )
            },
        )
    }
}
