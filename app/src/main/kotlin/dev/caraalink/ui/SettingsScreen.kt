package dev.caraalink.ui

import android.app.Activity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.aditixl7.BuildConfig
import dev.aditixl7.R
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.update.UpdateChecker

/**
 * Main Settings screen.
 *
 * [activity] is passed explicitly so [UiOrientationRow] can lock the app's
 * screen orientation immediately (`activity.requestedOrientation`). It is not
 * obtained via `LocalContext.current as Activity`: there the context may be a
 * wrapped context whose chain does not reach the Activity, so a hard `as`
 * cast can throw `ClassCastException`.
 */
@Composable
fun SettingsScreen(
    activity: Activity,
    onBack: () -> Unit,
    actions: SettingsScreenActions,
) {
    val onNavigateDestination = actions.onNavigateDestination
    val onLanguageChange = actions.onLanguageChange
    val onQiblaEnabledChange = actions.onQiblaEnabledChange
    val onMirrorEnabledChange = actions.onMirrorEnabledChange
    val context = LocalContext.current
    // Bumped after a car profile loads: loading rewrites prefs underneath
    // these rows, so keying the content remounts them with fresh values
    // instead of stale remembered state.
    var prefsEpoch by remember { mutableIntStateOf(0) }
    SubScreen(stringResource(R.string.settings), onBack, tag = UiTags.SETTINGS_SCREEN) {
        key(prefsEpoch) {
            SectionHeader(stringResource(R.string.settings_section_language))
            LanguageRow(onLanguageChange)
            SectionHeader(stringResource(R.string.settings_section_appearance))
            ThemeModeRow()
            UiOrientationRow(activity)
            CarNameRow()
            SectionHeader(stringResource(R.string.settings_section_features))
            QiblaFeatureRows(onEnabledChange = onQiblaEnabledChange)
            MirrorModeRow(onEnabledChange = onMirrorEnabledChange)
            SectionHeader(stringResource(R.string.settings_section_connection))
            DashGroup {
                SettingsRow(
                    painterResource(R.drawable.ic_car),
                    stringResource(R.string.settings_section_connection),
                    tag = UiTags.SETTINGS_CONNECTION,
                    onClick = { onNavigateDestination(SettingsDestination.CONNECTION) },
                )
            }
            SectionHeader(stringResource(R.string.settings_section_destination))
            DashGroup {
                SettingsRow(
                    painterResource(R.drawable.ic_map),
                    stringResource(R.string.settings_target_history_title),
                    supporting = stringResource(R.string.settings_target_history_supporting),
                    tag = UiTags.SETTINGS_DESTINATION,
                    onClick = { onNavigateDestination(SettingsDestination.DESTINATION_HISTORY) },
                )
            }
            SectionHeader(stringResource(R.string.settings_section_video))
            DashGroup {
                SettingsRow(
                    painterResource(R.drawable.ic_video),
                    stringResource(R.string.settings_section_video),
                    tag = UiTags.SETTINGS_VIDEO,
                    onClick = { onNavigateDestination(SettingsDestination.VIDEO) },
                )
            }
            if (BuildConfig.DEBUG) {
                SectionHeader(stringResource(R.string.settings_section_tools))
                MockModeRow()
            }
            SectionHeader(stringResource(R.string.settings_section_about))
            DashGroup {
                SettingsRow(rememberVectorPainter(Icons.Rounded.Refresh), stringResource(R.string.settings_updates)) {
                    DiagnosticLogger(context, "ui").log("check updates (manual)")
                    UpdateChecker.checkNow(context, manual = true)
                }
                SettingsRow(
                    painterResource(R.drawable.ic_help),
                    stringResource(R.string.help),
                    tag = UiTags.SETTINGS_HELP,
                    onClick = { onNavigateDestination(SettingsDestination.HELP) },
                )
                SettingsRow(
                    rememberVectorPainter(Icons.Rounded.Info),
                    stringResource(R.string.settings_about),
                    tag = UiTags.SETTINGS_ABOUT,
                    onClick = { onNavigateDestination(SettingsDestination.ABOUT) },
                )
                if (BuildConfig.DEBUG) {
                    SettingsRow(
                        painterResource(R.drawable.ic_tune),
                        stringResource(R.string.pref_developer_tools_title),
                    ) {
                        onNavigateDestination(SettingsDestination.DEV_TOOLS)
                    }
                }
                CarProfilesRow(onProfileLoaded = { prefsEpoch++ })
            }
            Byline(Modifier.padding(horizontal = 24.dp, vertical = 16.dp))
        }
    }
}
