package dev.caraalink.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import android.content.SharedPreferences
import dev.aditixl7.R
import dev.caraalink.settings.prefs
import dev.caraalink.settings.TargetDestinationSettings
import dev.caraalink.settings.TargetHistorySettings
import dev.caraalink.ui.theme.Dash
import java.util.Locale

/**
 * Settings sub-page: destinations the user shared before, newest first, capped
 * at [TargetHistorySettings.MAX_ENTRIES]. Unpinned entries drop off
 * automatically past the cap; pinned entries survive. Each row can be re-used
 * as the active destination, pinned/unpinned, or removed; "Clear all" keeps
 * pinned entries.
 */
@Composable
fun SettingsDestinationHistoryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Re-read from storage whenever the history prefs file changes (e.g. a share
    // resolved by MainActivity after this page opened, or another screen wrote
    // it) and whenever this page returns to the foreground.
    val historyPrefs = remember(context) { prefs(context) }
    var entries by remember(historyPrefs) {
        mutableStateOf(TargetHistorySettings.all(context))
    }
    var pendingClearAll by remember { mutableStateOf(false) }
    var pendingRemove by remember { mutableStateOf<TargetHistorySettings.TargetHistoryEntry?>(null) }

    fun refresh() {
        entries = TargetHistorySettings.all(context)
    }

    DisposableEffect(historyPrefs, lifecycle) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refresh() }
        historyPrefs.registerOnSharedPreferenceChangeListener(listener)
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycle.addObserver(lifecycleObserver)
        onDispose {
            historyPrefs.unregisterOnSharedPreferenceChangeListener(listener)
            lifecycle.removeObserver(lifecycleObserver)
        }
    }

    SubScreen(
        title = stringResource(R.string.settings_target_history_title),
        onBack = onBack,
        tag = UiTags.SETTINGS_DESTINATION_HISTORY,
    ) {
        if (entries.isEmpty()) {
            Text(
                text = stringResource(R.string.target_history_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = Dash.muted,
                modifier = Modifier.padding(24.dp),
            )
        } else {
            entries.forEach { entry ->
                HistoryRow(
                    entry = entry,
                    isActive = TargetDestinationSettings.load(context)?.let {
                        it.latitude == entry.latitude && it.longitude == entry.longitude
                    } == true,
                    onUse = {
                        TargetDestinationSettings.save(context, entry.toTargetDestination())
                        refresh()
                    },
                    onTogglePin = {
                        TargetHistorySettings.setPinned(context, entry, !entry.pinned)
                        refresh()
                    },
                    onRemove = { pendingRemove = entry },
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { pendingClearAll = true }
                    .testTag(UiTags.SETTINGS_DESTINATION_HISTORY_CLEAR_ALL)
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.target_history_clear_all),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }

    pendingRemove?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingRemove = null },
            title = { Text(stringResource(R.string.target_history_remove_title)) },
            text = { Text(entry.name) },
            confirmButton = {
                TextButton(onClick = {
                    TargetHistorySettings.remove(context, entry)
                    pendingRemove = null
                    refresh()
                }) { Text(stringResource(R.string.action_remove)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemove = null }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }

    if (pendingClearAll) {
        AlertDialog(
            onDismissRequest = { pendingClearAll = false },
            title = { Text(stringResource(R.string.target_history_clear_all_title)) },
            text = {
                Text(
                    if (entries.any { it.pinned }) {
                        stringResource(R.string.target_history_clear_all_pinned_kept)
                    } else {
                        stringResource(R.string.target_history_clear_all_message)
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    TargetHistorySettings.clear(context)
                    pendingClearAll = false
                    refresh()
                }) { Text(stringResource(R.string.action_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingClearAll = false }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun HistoryRow(
    entry: TargetHistorySettings.TargetHistoryEntry,
    isActive: Boolean,
    onUse: () -> Unit,
    onTogglePin: () -> Unit,
    onRemove: () -> Unit,
) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onUse)
            .testTag(UiTags.SETTINGS_DESTINATION_HISTORY_ROW),
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (entry.pinned) {
                    Icon(
                        painter = painterResource(R.drawable.ic_pin),
                        contentDescription = stringResource(R.string.target_history_pinned),
                        tint = Dash.teal,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(16.dp)
                            .testTag(UiTags.SETTINGS_DESTINATION_HISTORY_PINNED),
                    )
                }
                if (isActive) {
                    Text(
                        text = stringResource(R.string.target_history_active),
                        style = MaterialTheme.typography.labelMedium,
                        color = Dash.muted,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
        },
        supportingContent = {
            Text(
                text = coordinatesLabel(entry.latitude, entry.longitude),
                style = MaterialTheme.typography.bodySmall,
                color = Dash.muted,
            )
        },
        trailingContent = {
            Row {
                TextButton(
                    onClick = onTogglePin,
                    modifier = Modifier.testTag(UiTags.SETTINGS_DESTINATION_HISTORY_PIN),
                ) {
                    Text(
                        text = stringResource(
                            if (entry.pinned) R.string.target_history_unpin else R.string.target_history_pin,
                        ),
                        color = if (entry.pinned) Dash.teal else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.testTag(UiTags.SETTINGS_DESTINATION_HISTORY_REMOVE),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.target_history_remove),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
    )
}

private fun coordinatesLabel(lat: Double, lon: Double): String =
    String.format(Locale.US, "%.4f, %.4f", lat, lon)

