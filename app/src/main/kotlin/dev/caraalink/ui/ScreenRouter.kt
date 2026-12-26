package dev.caraalink.ui

import android.app.Activity
import androidx.compose.runtime.Composable
import dev.caraalink.connection.ConnectionSnapshot

enum class Screen {
    SETUP, HOME, HOME_CONNECTED, SETTINGS, HELP, ABOUT,
    CHANGELOG, DEV_TOOLS, QIBLA, MIRROR,
    SETTINGS_CONNECTION, SETTINGS_VIDEO
}

private val PRIMARY_SCREENS = setOf(Screen.HOME, Screen.HOME_CONNECTED, Screen.QIBLA, Screen.MIRROR)
private val SETTINGS_BACK_SCREENS = setOf(
    Screen.HELP, Screen.ABOUT, Screen.DEV_TOOLS,
    Screen.SETTINGS_CONNECTION, Screen.SETTINGS_VIDEO,
)

/** Primary screens that behave as root siblings (system Back minimizes instead of navigating). */
internal val PrimaryScreens: Set<Screen> = PRIMARY_SCREENS

/**
 * Where Back from [screen] lands and whether the "came from Settings"
 * flag survives it: the Settings sub-pages return to Settings keeping
 * the flag; Settings itself returns to whichever primary screen opened it
 * ([settingsOrigin]); everything else (Changelog included -- it is reached via
 * About but was never a Settings sub-page in this model) goes Home
 * and clears it. Pure so navigation can be characterized without an
 * Activity.
 */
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
    val connectCommandRequested: Boolean,
    val connectCommandRequestedAtMs: Long,
    val onConnectConsumed: () -> Unit,
    val uiLog: (String) -> Unit,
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
    val uiLog = args.uiLog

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
            ),
        )
        Screen.HOME_CONNECTED -> HomeConnectedPage(
            connection = connection,
            onBack = { onScreenChange(Screen.HOME, false) },
            onOpenSettings = { onScreenChange(Screen.SETTINGS, false) },
            primaryModeActions = primaryActions,
        )
        Screen.SETTINGS -> SettingsScreen(
            onBack = back,
            actions = SettingsScreenActions(
                onNavigateDestination = { onScreenChange(settingsScreen(it), true) },
                onLanguageChange = { lang ->
                    uiLog("language changed to $lang")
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
            activity = args.activity,
            onBack = back,
        )
        Screen.SETTINGS_VIDEO -> SettingsVideoScreen(onBack = back)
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
