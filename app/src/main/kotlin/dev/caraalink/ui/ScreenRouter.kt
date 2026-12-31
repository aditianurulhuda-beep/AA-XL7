package dev.caraalink.ui

import android.app.Activity
import androidx.compose.runtime.Composable
import dev.caraalink.connection.ConnectionSnapshot

enum class Screen {
    SETUP, HOME, HOME_CONNECTED, SETTINGS, HELP, ABOUT,
    CHANGELOG, DEV_TOOLS, QIBLA, MIRROR,
    SETTINGS_CONNECTION, SETTINGS_VIDEO, SETTINGS_DESTINATION_HISTORY
}

internal val PRIMARY_SCREENS = setOf(Screen.HOME, Screen.HOME_CONNECTED, Screen.QIBLA, Screen.MIRROR)
private val SETTINGS_BACK_SCREENS = setOf(
    Screen.HELP, Screen.ABOUT, Screen.DEV_TOOLS,
    Screen.SETTINGS_CONNECTION, Screen.SETTINGS_VIDEO,
    Screen.SETTINGS_DESTINATION_HISTORY,
)

/** Navigation context carried into the screen router: whether the current screen
 * was reached from Settings and which primary screen Settings was opened from. */
internal data class BackContext(
    val fromSettings: Boolean,
    val settingsOrigin: Screen,
)

/**
 * Where Back from [screen] lands. [fromSettings] is true while inside a
 * Settings sub-page (Help/About/DeveloperTools/Connection/Video) so Back
 * returns to Settings. [settingsOrigin] is the primary screen Settings was
 * opened from, so Back from Settings returns to Home, Dashboard or Qibla.
 */
internal fun backDestination(
    fromSettings: Boolean,
    screen: Screen,
    settingsOrigin: Screen = Screen.HOME,
): Pair<Screen, Boolean> =
    if (fromSettings && screen in SETTINGS_BACK_SCREENS) {
        Screen.SETTINGS to true
    } else if (screen == Screen.SETTINGS && settingsOrigin in PRIMARY_SCREENS) {
        settingsOrigin to false
    } else {
        Screen.HOME to false
    }

/** Dependencies passed from [MainActivity.MainContent] to the screen router. */
internal data class MainNavigationArgs(
    val activity: Activity,
    val screen: Screen,
    val backContext: BackContext,
    val connection: ConnectionSnapshot,
    val qiblaEnabled: Boolean,
    val onQiblaEnabledChange: (Boolean) -> Unit,
    val mirrorEnabled: Boolean,
    val onMirrorEnabledChange: (Boolean) -> Unit,
    val onScreenChange: (Screen, Boolean) -> Unit,
    val onLanguageChanged: (String) -> Unit,
    val connectCommandRequested: Boolean,
    val connectCommandRequestedAtMs: Long,
    val onConnectConsumed: () -> Unit,
    val serverRunningState: Boolean? = null,
)

private fun primaryScreen(page: PrimaryPage): Screen = when (page) {
    PrimaryPage.HOME -> Screen.HOME
    PrimaryPage.DASHBOARD -> Screen.HOME_CONNECTED
    PrimaryPage.QIBLA -> Screen.QIBLA
    PrimaryPage.MIRROR -> Screen.MIRROR
}

private fun settingsScreen(destination: SettingsDestination): Screen = when (destination) {
    SettingsDestination.HELP -> Screen.HELP
    SettingsDestination.ABOUT -> Screen.ABOUT
    SettingsDestination.DEV_TOOLS -> Screen.DEV_TOOLS
    SettingsDestination.CONNECTION -> Screen.SETTINGS_CONNECTION
    SettingsDestination.VIDEO -> Screen.SETTINGS_VIDEO
    SettingsDestination.DESTINATION_HISTORY -> Screen.SETTINGS_DESTINATION_HISTORY
}

/** Routes the active [Screen] to its corresponding composable. */
@Composable
internal fun MainNavigation(args: MainNavigationArgs) {
    val screen = args.screen
    val backContext = args.backContext
    val connection = args.connection
    val qiblaEnabled = args.qiblaEnabled
    val onQiblaEnabledChange = args.onQiblaEnabledChange
    val mirrorEnabled = args.mirrorEnabled
    val onMirrorEnabledChange = args.onMirrorEnabledChange
    val onScreenChange = args.onScreenChange
    val onLanguageChanged = args.onLanguageChanged

    val back = {
        val (destination, staysFromSettings) = backDestination(
            backContext.fromSettings,
            screen,
            backContext.settingsOrigin,
        )
        onScreenChange(destination, staysFromSettings)
    }
    val primaryActions = PrimaryModeActions(
        onOpenDashboard = { onScreenChange(Screen.HOME_CONNECTED, false) },
        qiblaEnabled = qiblaEnabled,
        onOpenQibla = { onScreenChange(Screen.QIBLA, false) },
        mirrorEnabled = mirrorEnabled,
        onOpenMirror = { onScreenChange(Screen.MIRROR, false) },
    )
    when (screen) {
        Screen.SETUP -> SetupScreen(onDone = { onScreenChange(Screen.HOME, false) }, activity = args.activity)
        Screen.HOME -> HomeScreen(
            args = HomeScreenArgs(
                onOpenSettings = { onScreenChange(Screen.SETTINGS, false) },
                onPermissionsRevoked = { onScreenChange(Screen.SETUP, false) },
                primaryModeActions = primaryActions,
                onMirrorEnabledChange = onMirrorEnabledChange,
                connectCommand = ConnectCommand(
                    requested = args.connectCommandRequested,
                    atMs = args.connectCommandRequestedAtMs,
                ),
                onConnectConsumed = args.onConnectConsumed,
                serverRunningState = args.serverRunningState,
            ),
        )
        Screen.HOME_CONNECTED -> HomeConnectedPage(
            connection = connection,
            onBack = { onScreenChange(Screen.HOME, false) },
            onOpenSettings = { onScreenChange(Screen.SETTINGS, false) },
            primaryModeActions = primaryActions,
        )
        Screen.SETTINGS -> SettingsScreen(
            activity = args.activity,
            onBack = back,
            actions = SettingsScreenActions(
                onNavigateDestination = { onScreenChange(settingsScreen(it), true) },
                onLanguageChange = { lang ->
                    onLanguageChanged(lang)
                },
                onQiblaEnabledChange = onQiblaEnabledChange,
                onMirrorEnabledChange = onMirrorEnabledChange,
            ),
        )
        Screen.HELP -> HelpScreen(
            onBack = back,
            onRunSetup = { onScreenChange(Screen.SETUP, false) },
        )
        Screen.ABOUT -> AboutScreen(
            onBack = back,
            onChangelog = { onScreenChange(Screen.CHANGELOG, true) },
        )
        Screen.CHANGELOG -> ChangelogScreen(onBack = back)
        Screen.DEV_TOOLS -> DeveloperToolsScreen(onBack = back)
        Screen.SETTINGS_CONNECTION -> SettingsConnectionScreen(
            onBack = back,
        )
        Screen.SETTINGS_VIDEO -> SettingsVideoScreen(onBack = back)
        Screen.SETTINGS_DESTINATION_HISTORY -> SettingsDestinationHistoryScreen(onBack = back)
        Screen.QIBLA -> QiblaScreen(
            onSelectPage = { onScreenChange(primaryScreen(it), false) },
            onOpenSettings = { onScreenChange(Screen.SETTINGS, false) },
            qiblaEnabled = qiblaEnabled,
            mirrorEnabled = mirrorEnabled,
        )
        Screen.MIRROR -> HeadUnitDisplayScreen(
            onSelectPage = { onScreenChange(primaryScreen(it), false) },
            onOpenSettings = { onScreenChange(Screen.SETTINGS, false) },
            onBack = { onScreenChange(Screen.HOME, false) },
            qiblaEnabled = qiblaEnabled,
            mirrorEnabled = mirrorEnabled,
        )
    }
}
