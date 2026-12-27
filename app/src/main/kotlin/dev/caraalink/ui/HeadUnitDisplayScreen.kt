package dev.caraalink.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import dev.aditixl7.R
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import android.content.res.Configuration
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import dev.caraalink.connection.ConnectionPhase
import dev.caraalink.connection.WirelessPhase
import dev.caraalink.settings.DebugSettings
import dev.caraalink.ui.theme.Dash
import dev.caraalink.video.HeadUnitDisplayPresentation
import dev.aditixl7.BuildConfig

private const val KEY_WEIGHT_SPACE = 4f
private const val KEYBOARD_MAX_COLUMNS = 10
private const val KEY_WEIGHT_WIDE = 1.6f
private const val PORTRAIT_NAV_FIRST_ROW_COUNT = 4

/** On-screen virtual keyboard that types directly into the car WebView. */
@Composable
@Suppress("CyclomaticComplexMethod")
fun HeadUnitDisplayScreen(
    onSelectPage: (PrimaryPage) -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    qiblaEnabled: Boolean,
    mirrorEnabled: Boolean = false,
) {
    val context = LocalContext.current
    val mockMode = BuildConfig.DEBUG && DebugSettings.mockMode(context)
    val connection = rememberConnection()
    val startConnect = rememberStartConnect(context, mockMode)
    val connectDisconnectOnClick: () -> Unit = {
        val mockActive = mockMode && MockLinkSessionHolder.state != null
        if (mockActive) {
            val s = MockLinkSessionHolder.state
            if (s == HomeState.SEARCHING || s == HomeState.CONNECTING || s == HomeState.CONNECTED) {
                MockLinkSessionHolder.state = null
            } else {
                MockLinkSessionHolder.state = HomeState.SEARCHING
            }
        } else {
            val active = connection.phase.isCarConnected() ||
                connection.wireless in setOf(
                    WirelessPhase.SEARCHING,
                    WirelessPhase.CONNECTING,
                    WirelessPhase.RECONNECTING,
                )
            if (active) {
                stopLink(context, keepAa = connection.phase.isCarConnected())
            } else {
                startConnect()
            }
        }
    }
    val connectDisconnectCd = if (mockMode && MockLinkSessionHolder.state != null) {
        when (MockLinkSessionHolder.state) {
            HomeState.SEARCHING, HomeState.CONNECTING -> R.string.ring_searching
            HomeState.CONNECTED -> R.string.ring_connected
            else -> R.string.ring_ready
        }
    } else if (connection.phase.isCarConnected()) {
        R.string.ring_connected
    } else if (
        connection.wireless in setOf(
            WirelessPhase.SEARCHING,
            WirelessPhase.CONNECTING,
            WirelessPhase.RECONNECTING,
        )
    ) {
        R.string.ring_searching
    } else {
        R.string.ring_ready
    }
    LaunchedEffect(mockMode) {
        if (mockMode && HeadUnitDisplayPresentation.current == null) {
            HeadUnitDisplayPresentation.mock(context)
        } else if (!mockMode) {
            if (HeadUnitDisplayPresentation.current === HeadUnitDisplayPresentation.mockInstance) {
                HeadUnitDisplayPresentation.mockInstance = null
                HeadUnitDisplayPresentation.current = null
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (HeadUnitDisplayPresentation.current === HeadUnitDisplayPresentation.mockInstance) {
                HeadUnitDisplayPresentation.mockInstance = null
                HeadUnitDisplayPresentation.current = null
            }
        }
    }
    val presentation by HeadUnitDisplayPresentation.currentFlow.collectAsState()
    val connected = presentation != null
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    PrimaryPageScaffold(
        topBar = PrimaryPageTopBar(
            activePage = PrimaryPage.MIRROR,
            modes = TopBarModes(qiblaEnabled = qiblaEnabled, mirrorEnabled = mirrorEnabled),
            onOpenSettings = onOpenSettings,
            onSelectPage = { page ->
                when (page) {
                    PrimaryPage.HOME -> onBack()
                    PrimaryPage.DASHBOARD -> onSelectPage(PrimaryPage.DASHBOARD)
                    PrimaryPage.QIBLA -> onSelectPage(PrimaryPage.QIBLA)
                    PrimaryPage.MIRROR -> Unit
                }
            },
            connectDisconnectOnClick = if (isLandscape) connectDisconnectOnClick else null,
            connectDisconnectCd = if (isLandscape) connectDisconnectCd else null,
            connectDisconnectTags = if (isLandscape) listOf(
                UiTags.HEAD_UNIT_DISPLAY_CONNECT,
                UiTags.HEAD_UNIT_DISPLAY_CONNECT_DISCONNECT,
                UiTags.HEAD_UNIT_DISPLAY_DISCONNECT,
                UiTags.HUD_CONNECT_DISCONNECT,
                UiTags.HUD_CONNECT_TOGGLE,
                UiTags.HUD_DISCONNECT,
                UiTags.MIRROR_CONNECT_DISCONNECT,
            ) else emptyList(),
        ),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag(UiTags.HEAD_UNIT_DISPLAY_SCREEN),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            HeadUnitDisplayStatusRow(
                connected = connected,
                showConnect = !isLandscape,
                onConnectDisconnect = connectDisconnectOnClick,
                connectDisconnectCd = connectDisconnectCd,
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                VirtualKeyboard(connected = connected)
            }
        }
    }
}

@Composable
private fun HeadUnitDisplayStatusRow(
    connected: Boolean,
    showConnect: Boolean,
    onConnectDisconnect: () -> Unit,
    connectDisconnectCd: Int,
) {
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
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = if (connected) Dash.teal else Dash.muted,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showConnect) {
                OutlinedIconButtonWithTags(
                tags = listOf(
                    UiTags.HEAD_UNIT_DISPLAY_CONNECT,
                    UiTags.HEAD_UNIT_DISPLAY_CONNECT_DISCONNECT,
                    UiTags.HEAD_UNIT_DISPLAY_DISCONNECT,
                    UiTags.HUD_CONNECT_DISCONNECT,
                    UiTags.HUD_CONNECT_TOGGLE,
                    UiTags.HUD_DISCONNECT,
                    UiTags.MIRROR_CONNECT_DISCONNECT,
                ),
                onClick = onConnectDisconnect,
                border = BorderStroke(1.dp, Dash.teal),
                shape = CircleShape,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_start_stop),
                    contentDescription = stringResource(connectDisconnectCd),
                    tint = Dash.teal,
                )
            }
            }
            OutlinedIconButton(
                onClick = { HeadUnitDisplayPresentation.current?.reload() },
                enabled = connected,
                border = if (connected) BorderStroke(1.dp, Dash.teal) else null,
                shape = CircleShape,
            ) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.hud_reload),
                    tint = if (connected) Dash.teal else LocalContentColor.current,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VirtualKeyboard(connected: Boolean) {
    var numbersMode by rememberSaveable { mutableStateOf(false) }
    var shift by rememberSaveable { mutableStateOf(false) }
    val isLandscape =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val keyMinHeight = if (isLandscape) 36.dp else 44.dp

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
                // Deliberately disable the 48dp minimum touch target so 10 keys fit per row on a phone.
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (isLandscape) 1.dp else 2.dp)) {
                    val rows: List<List<String>> = if (numbersMode) {
                        listOf(
                            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                            listOf("-", "/", ":", ";", "(", ")", "$", "&", "@", "\""),
                            listOf("#", "+", "=", ".", ",", "?", "!", "'", "⌫"),
                            listOf("%", "^", "*", "[", "]", "{", "}", "\\", "|", "~"),
                        )
                    } else {
                        listOf(
                            listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
                            listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
                            listOf("⇧", "z", "x", "c", "v", "b", "n", "m", "⌫"),
                        )
                    }
                    val maxColumns = KEYBOARD_MAX_COLUMNS
                    rows.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            val missing = maxColumns - row.size
                            val sideWeight = (missing / 2f) / maxColumns
                            if (sideWeight > 0f) {
                                Spacer(Modifier.weight(sideWeight))
                            }
                            row.forEach { key ->
                                KeyButton(
                                    visual = KeyButtonVisual(
                                        label = displayKeyLabel(key, shift, numbersMode),
                                        highlighted = key == "⇧" && shift,
                                        minHeight = keyMinHeight,
                                    ),
                                    enabled = connected,
                                    modifier = Modifier.weight(1f / maxColumns),
                                    onClick = {
                                        handleGridKey(key, shift) { shift = it }
                                    },
                                )
                            }
                            if (sideWeight > 0f) {
                                Spacer(Modifier.weight(sideWeight))
                            }
                        }
                    }
                    if (isLandscape) {
                        LandscapeBottomRow(connected, numbersMode, keyMinHeight) { numbersMode = !numbersMode }
                    } else {
                        PortraitSpaceRow(connected, numbersMode, keyMinHeight) { numbersMode = !numbersMode }
                        PortraitNavRows(connected)
                    }

                }
                }
            },
        )
    }
}



private data class NavSpec(
    val onClick: () -> Unit,
    val icon: @Composable () -> Unit,
)

@Composable
private fun navSpecs(): List<NavSpec> = listOf(
    NavSpec({ HeadUnitDisplayPresentation.current?.arrowUp() }) {
        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = stringResource(R.string.hud_up))
    },
    NavSpec({ HeadUnitDisplayPresentation.current?.arrowLeft() }) {
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = stringResource(R.string.hud_left))
    },
    NavSpec({ HeadUnitDisplayPresentation.current?.arrowDown() }) {
        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = stringResource(R.string.hud_down))
    },
    NavSpec({ HeadUnitDisplayPresentation.current?.arrowRight() }) {
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = stringResource(R.string.hud_right))
    },
    NavSpec({ HeadUnitDisplayPresentation.current?.tab() }) {
        Icon(painterResource(R.drawable.ic_tab), contentDescription = stringResource(R.string.hud_tab))
    },
    NavSpec({ HeadUnitDisplayPresentation.current?.goBack() }) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.hud_back))
    },
    NavSpec({ HeadUnitDisplayPresentation.current?.goForward() }) {
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = stringResource(R.string.hud_forward))
    },
    NavSpec({ HeadUnitDisplayPresentation.current?.reload() }) {
        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.hud_reload))
    },
    NavSpec({ HeadUnitDisplayPresentation.current?.clearFocused() }) {
        Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.hud_clear_car))
    },
)

@Composable
private fun LandscapeBottomRow(
    connected: Boolean,
    numbersMode: Boolean,
    minKeyHeight: Dp = 44.dp,
    onToggleNumbers: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        KeyButton(
            visual = KeyButtonVisual(
                label = if (numbersMode) {
                    stringResource(R.string.hud_letters)
                } else {
                    stringResource(R.string.hud_numbers)
                },
                minHeight = minKeyHeight,
            ),
            enabled = connected,
            modifier = Modifier.weight(1f),
            onClick = onToggleNumbers,
        )
        KeyButton(
            visual = KeyButtonVisual(
                label = stringResource(R.string.hud_space),
                minHeight = minKeyHeight,
            ),
            enabled = connected,
            modifier = Modifier.weight(1f),
            onClick = { HeadUnitDisplayPresentation.current?.typeText(" ") },
        )
        navSpecs().forEach { spec ->
            NavButton(
                onClick = spec.onClick,
                enabled = connected,
                modifier = Modifier.size(40.dp),
                icon = spec.icon,
            )
        }
        KeyButton(
            visual = KeyButtonVisual(
                label = "↵",
                minHeight = minKeyHeight,
            ),
            enabled = connected,
            modifier = Modifier.weight(1f),
            onClick = { HeadUnitDisplayPresentation.current?.sendEnter() },
        )
    }
}


@Composable
private fun PortraitSpaceRow(
    connected: Boolean,
    numbersMode: Boolean,
    minKeyHeight: Dp = 44.dp,
    onToggleNumbers: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        KeyButton(
            visual = KeyButtonVisual(
                label = if (numbersMode) {
                    stringResource(R.string.hud_letters)
                } else {
                    stringResource(R.string.hud_numbers)
                },
                minHeight = minKeyHeight,
            ),
            enabled = connected,
            modifier = Modifier.weight(KEY_WEIGHT_WIDE),
            onClick = onToggleNumbers,
        )
        KeyButton(
            visual = KeyButtonVisual(
                label = stringResource(R.string.hud_space),
                minHeight = minKeyHeight,
            ),
            enabled = connected,
            modifier = Modifier.weight(KEY_WEIGHT_SPACE),
            onClick = { HeadUnitDisplayPresentation.current?.typeText(" ") },
        )
        KeyButton(
            visual = KeyButtonVisual(
                label = "↵",
                minHeight = minKeyHeight,
            ),
            enabled = connected,
            modifier = Modifier.weight(KEY_WEIGHT_WIDE),
            onClick = { HeadUnitDisplayPresentation.current?.sendEnter() },
        )
    }
}

@Composable
private fun PortraitNavRows(connected: Boolean) {
    val specs = navSpecs()
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        specs.take(PORTRAIT_NAV_FIRST_ROW_COUNT).forEach { spec ->
            NavButton(
                onClick = spec.onClick,
                enabled = connected,
                modifier = Modifier.size(44.dp),
                icon = spec.icon,
            )
        }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        specs.drop(PORTRAIT_NAV_FIRST_ROW_COUNT).forEach { spec ->
            NavButton(
                onClick = spec.onClick,
                enabled = connected,
                modifier = Modifier.size(44.dp),
                icon = spec.icon,
            )
        }
    }
}


private fun displayKeyLabel(key: String, shift: Boolean, numbersMode: Boolean): String =
    if (numbersMode || !shift || key.length != 1) key
    else {
        val c = key[0]
        if (c.isLowerCase()) c.uppercaseChar().toString() else key
    }

private fun handleGridKey(
    key: String,
    shift: Boolean,
    setShift: (Boolean) -> Unit,
) {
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

private data class KeyButtonVisual(
    val label: String,
    val highlighted: Boolean = false,
    val minHeight: Dp = 44.dp,
)

@Composable
private fun KeyButton(
    visual: KeyButtonVisual,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.defaultMinSize(
            minWidth = 0.dp,
            minHeight = visual.minHeight,
        ),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
        colors = if (visual.highlighted) {
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            ButtonDefaults.buttonColors()
        },
    ) {
        Text(
            text = visual.label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Outlined icon button for the HUD nav pad. Intentionally keeps the default
 * Material border and tint so the pad stays quieter than the top-bar icon
 * buttons; only the circular shape is enforced.
 */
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
