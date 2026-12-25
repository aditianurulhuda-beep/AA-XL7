package dev.caraalink.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.ui.theme.Dash
import dev.caraalink.video.HeadUnitDisplayPresentation

private const val KEY_WEIGHT_NORMAL = 1f
private const val KEY_WEIGHT_BACKSPACE = 1.3f
private const val KEY_WEIGHT_WIDE = 1.6f
private const val KEY_WEIGHT_SPACE = 4f

@Composable
fun HeadUnitDisplayScreen(
    onSelectPage: (PrimaryPage) -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    qiblaEnabled: Boolean,
    mirrorEnabled: Boolean = false,
) {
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
            VirtualKeyboard(connected = connected)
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
private fun VirtualKeyboard(connected: Boolean) {
    var numbersMode by rememberSaveable { mutableStateOf(false) }
    var shift by rememberSaveable { mutableStateOf(false) }

    DashGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(
                    stringResource(R.string.hud_keyboard),
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val rows: List<List<String>> = if (numbersMode) {
                        listOf(
                            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                            listOf("-", "/", ":", ";", "(", ")", "$", "&", "@", "\""),
                            listOf("#", "+", "=", ".", ",", "?", "!", "'", "⌫"),
                        )
                    } else {
                        listOf(
                            listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
                            listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
                            listOf("⇧", "z", "x", "c", "v", "b", "n", "m", "⌫"),
                        )
                    }
                    rows.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            row.forEach { key ->
                                val weight = if (key == "⌫") KEY_WEIGHT_BACKSPACE else KEY_WEIGHT_NORMAL
                                KeyButton(
                                    label = key,
                                    enabled = connected,
                                    modifier = Modifier.weight(weight),
                                    onClick = {
                                        handleGridKey(key, connected, shift) { shift = it }
                                    },
                                )
                            }
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        KeyButton(
                            label = if (numbersMode) {
                                stringResource(R.string.hud_letters)
                            } else {
                                stringResource(R.string.hud_numbers)
                            },
                            enabled = connected,
                            modifier = Modifier.weight(KEY_WEIGHT_WIDE),
                            onClick = { numbersMode = !numbersMode },
                        )
                        KeyButton(
                            label = stringResource(R.string.hud_space),
                            enabled = connected,
                            modifier = Modifier.weight(KEY_WEIGHT_SPACE),
                            onClick = { HeadUnitDisplayPresentation.current?.typeText(" ") },
                        )
                        KeyButton(
                            label = "↵",
                            enabled = connected,
                            modifier = Modifier.weight(KEY_WEIGHT_WIDE),
                            onClick = { HeadUnitDisplayPresentation.current?.sendEnter() },
                        )
                    }
                }
            },
        )
    }
}

private fun handleGridKey(
    key: String,
    connected: Boolean,
    shift: Boolean,
    setShift: (Boolean) -> Unit,
) {
    if (!connected) return
    when (key) {
        "⇧" -> setShift(!shift)
        "⌫" -> HeadUnitDisplayPresentation.current?.backspace()
        else -> {
            if (key.length == 1) {
                val c = key[0]
                val ch = if (shift && c.isLetter()) c.uppercaseChar() else c
                HeadUnitDisplayPresentation.current?.typeText(ch.toString())
                if (shift && c.isLetter()) setShift(false)
            }
        }
    }
}

@Composable
private fun KeyButton(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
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
                        NavButton(
                            onClick = { HeadUnitDisplayPresentation.current?.clearFocused() },
                            enabled = connected,
                            icon = {
                                Text(
                                    stringResource(R.string.hud_clear_car),
                                    fontSize = 10.sp,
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
