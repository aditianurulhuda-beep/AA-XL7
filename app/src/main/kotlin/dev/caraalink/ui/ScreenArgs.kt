package dev.caraalink.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Grouped flags for the top bar's mode switcher. */
data class TopBarModes(
    val qiblaEnabled: Boolean = false,
    val mirrorEnabled: Boolean = false,
    val targetInfo: TopBarTargetInfo? = null,
)

/** Grouped top-bar configuration for [PrimaryPageScaffold]. */
data class PrimaryPageTopBar(
    val activePage: PrimaryPage,
    val modes: TopBarModes = TopBarModes(),
    val onOpenSettings: () -> Unit = {},
    val onSelectPage: (PrimaryPage) -> Unit = {},
    val connectDisconnectOnClick: (() -> Unit)? = null,
    val connectDisconnectContentDescription: Int? = null,
    val connectDisconnectTag: String? = null,
)

/** Grouped callbacks for [SettingsScreen]. */
data class SettingsScreenActions(
    val onNavigateDestination: (SettingsDestination) -> Unit = {},
    val onLanguageChange: (String) -> Unit = {},
    val onQiblaEnabledChange: (Boolean) -> Unit = {},
    val onMirrorEnabledChange: (Boolean) -> Unit = {},
)

/** Grouped arguments for [HomeScreen]. */
data class HomeScreenArgs(
    val onOpenSettings: () -> Unit = {},
    val onPermissionsRevoked: () -> Unit = {},
    val primaryModeActions: PrimaryModeActions = PrimaryModeActions(),
    val onMirrorEnabledChange: (Boolean) -> Unit = {},
    val connectCommand: ConnectCommand = ConnectCommand(),
    val onConnectConsumed: () -> Unit = {},
    val serverRunningState: Boolean? = null,
)

/** Grouped options for [CompassIndicator]. */
data class CompassIndicatorOptions(
    val size: Dp = 200.dp,
    val qiblaBearingDegrees: Float? = null,
    val tag: String = UiTags.HOME_COMPASS,
    val simpleCompass: Boolean = false,
    val qiblaAligned: Boolean = false,
    val targetBearingDegrees: Float? = null,
    val onTargetLongPress: (() -> Unit)? = null,
)

/** Destination readout shown in the dashboard top bar while a target is active. */
data class TopBarTargetInfo(
    val name: String,
    val distance: String,
    val deviation: String,
)
