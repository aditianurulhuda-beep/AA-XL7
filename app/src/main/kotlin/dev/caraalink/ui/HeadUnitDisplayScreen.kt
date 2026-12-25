package dev.caraalink.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import dev.aditixl7.R
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.caraalink.ui.theme.Dash
import dev.caraalink.video.HeadUnitDisplayPresentation

@Composable
fun HeadUnitDisplayScreen(
    onSelectPage: (PrimaryPage) -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    qiblaEnabled: Boolean,
    mirrorEnabled: Boolean = false,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    androidx.compose.runtime.DisposableEffect(activity) {
        val previous =
            activity?.requestedOrientation
                ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation =
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        onDispose { activity?.requestedOrientation = previous }
    }

    var text by rememberSaveable { mutableStateOf("") }
    val presentation by HeadUnitDisplayPresentation.currentFlow.collectAsState()
    val connected = presentation != null

    PrimaryPageScaffold(
        activePage = PrimaryPage.MIRROR,
        qiblaEnabled = qiblaEnabled,
        mirrorEnabled = mirrorEnabled,
        onOpenSettings = onOpenSettings,
        onSelectPage = { page ->
            when (page) {
                PrimaryPage.HOME -> onBack()
                PrimaryPage.DASHBOARD -> onSelectPage(PrimaryPage.DASHBOARD)
                PrimaryPage.QIBLA -> onSelectPage(PrimaryPage.QIBLA)
                PrimaryPage.MIRROR -> Unit
            }
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag(UiTags.HEAD_UNIT_DISPLAY_SCREEN),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HeadUnitDisplayStatusRow(connected = connected)
            HeadUnitDisplayTextBlock(
                text = text,
                onTextChange = { text = it },
                connected = connected,
            )
            HeadUnitDisplayNavigation(connected = connected)
        }
    }
}

@Composable
private fun HeadUnitDisplayStatusRow(connected: Boolean) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (connected) {
                stringResource(R.string.hud_connected)
            } else {
                stringResource(R.string.hud_not_running)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (connected) Dash.teal else Dash.muted,
        )
        OutlinedIconButton(
            onClick = { HeadUnitDisplayPresentation.current?.reload() },
            enabled = connected,
        ) {
            Icon(
                Icons.Rounded.Refresh,
                contentDescription = stringResource(R.string.hud_reload),
            )
        }
    }
}

@Composable
private fun HeadUnitDisplayTextBlock(
    text: String,
    onTextChange: (String) -> Unit,
    connected: Boolean,
) {
    DashGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(
                    stringResource(R.string.hud_send_text),
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextField(
                        value = text,
                        onValueChange = onTextChange,
                        placeholder = { Text(stringResource(R.string.hud_type_here)) },
                        singleLine = true,
                        enabled = connected,
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (text.isNotBlank()) {
                                    HeadUnitDisplayPresentation.current?.typeText(text)
                                    onTextChange("")
                                }
                            },
                        ),
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Send,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                HeadUnitDisplayPresentation.current?.typeText(text)
                                onTextChange("")
                            },
                            enabled = connected && text.isNotBlank(),
                        ) { Text(stringResource(R.string.hud_send)) }
                        OutlinedButton(
                            onClick = { HeadUnitDisplayPresentation.current?.sendEnter() },
                            enabled = connected,
                        ) { Text(stringResource(R.string.hud_enter)) }
                        OutlinedButton(
                            onClick = { onTextChange("") },
                            enabled = text.isNotBlank(),
                        ) { Text(stringResource(R.string.hud_clear_local)) }
                        OutlinedButton(
                            onClick = { HeadUnitDisplayPresentation.current?.clearFocused() },
                            enabled = connected,
                        ) { Text(stringResource(R.string.hud_clear_car)) }
                    }
                }
            },
        )
    }
}

@Composable
private fun HeadUnitDisplayNavigation(connected: Boolean) {
    DashGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(
                    stringResource(R.string.hud_navigation),
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            supportingContent = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NavButton(
                            onClick = { HeadUnitDisplayPresentation.current?.goBack() },
                            enabled = connected,
                            icon = {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.hud_back),
                                )
                            },
                        )
                        NavButton(
                            onClick = { HeadUnitDisplayPresentation.current?.goForward() },
                            enabled = connected,
                            icon = {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = stringResource(R.string.hud_forward),
                                )
                            },
                        )
                        NavButton(
                            onClick = { HeadUnitDisplayPresentation.current?.tab() },
                            enabled = connected,
                            icon = {
                                Icon(
                                    painterResource(R.drawable.ic_tab),
                                    contentDescription = stringResource(R.string.hud_tab),
                                )
                            },
                        )
                        NavButton(
                            onClick = { HeadUnitDisplayPresentation.current?.reload() },
                            enabled = connected,
                            icon = {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.hud_reload),
                                )
                            },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Spacer(Modifier.size(48.dp))
                        NavButton(
                            onClick = { HeadUnitDisplayPresentation.current?.arrowUp() },
                            enabled = connected,
                            modifier = Modifier.size(48.dp),
                            icon = {
                                Icon(
                                    Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = stringResource(R.string.hud_up),
                                )
                            },
                        )
                        Spacer(Modifier.size(48.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NavButton(
                            onClick = { HeadUnitDisplayPresentation.current?.arrowLeft() },
                            enabled = connected,
                            modifier = Modifier.size(48.dp),
                            icon = {
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.hud_left),
                                )
                            },
                        )
                        NavButton(
                            onClick = { HeadUnitDisplayPresentation.current?.arrowDown() },
                            enabled = connected,
                            modifier = Modifier.size(48.dp),
                            icon = {
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.hud_down),
                                )
                            },
                        )
                        NavButton(
                            onClick = { HeadUnitDisplayPresentation.current?.arrowRight() },
                            enabled = connected,
                            modifier = Modifier.size(48.dp),
                            icon = {
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.hud_right),
                                )
                            },
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun NavButton(
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    OutlinedIconButton(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        modifier = modifier,
    ) { icon() }
}
