package dev.caraalink.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.aditixl7.R

/**
 * Sub-page holding all video-related settings so the main Settings screen
 * stays short. Back returns to Settings.
 */
@Composable
fun SettingsVideoScreen(
    onBack: () -> Unit,
) {
    SubScreen(stringResource(R.string.settings_section_video), onBack) {
        CarOrientationRow()
        VideoAdvancedSection()
    }
}
