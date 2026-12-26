package dev.caraalink.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.aditixl7.R

private val WhatsNewMaxHeight = 400.dp

/**
 * The once-per-version What's New popup. Non-dismissible by design: the
 * driver must pick OK (mark seen) or View all (mark seen + open the full
 * changelog), so [onSeen]/[onViewAll] are the only exits and the caller
 * marks the version seen on both paths.
 */
@Composable
fun WhatsNewDialog(notes: String, onSeen: () -> Unit, onViewAll: () -> Unit) {
    AlertDialog(
        onDismissRequest = { },
        title = { Text(stringResource(R.string.changelog_whats_new_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = WhatsNewMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(notes)
            }
        },
        confirmButton = {
            TextButton(onClick = onSeen) {
                Text(stringResource(R.string.changelog_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onViewAll) {
                Text(stringResource(R.string.changelog_view_all))
            }
        },
    )
}
