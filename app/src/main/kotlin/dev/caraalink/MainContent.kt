package dev.caraalink

import android.content.Intent
import android.hardware.usb.UsbManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.settings.HeadUnitDisplaySettings
import dev.caraalink.settings.LanguageSettings
import dev.caraalink.settings.QiblaSettings
import dev.caraalink.settings.UpdateSettings
import dev.caraalink.ui.AutoCloseOnConnect
import dev.caraalink.ui.BackContext
import dev.caraalink.ui.KeepScreenOnEffect
import dev.caraalink.ui.MainNavigation
import dev.caraalink.ui.MainNavigationArgs
import dev.caraalink.ui.PRIMARY_SCREENS
import dev.caraalink.ui.Screen
import dev.caraalink.ui.backDestination
import dev.caraalink.ui.rememberConnection
import dev.caraalink.ui.shouldKeepScreenOn
import dev.caraalink.ui.theme.AaBridgeTheme
import dev.caraalink.ui.WhatsNewDialog
import dev.caraalink.update.ChangelogRepository
import dev.caraalink.update.ReleaseNote
import dev.aditixl7.BuildConfig
import dev.aditixl7.R

@Composable
fun MainContent(activity: MainActivity, firstScreen: Screen) {
    val connection = rememberConnection()
    val uiLog = remember { DiagnosticLogger(activity, "ui") }
    KeepScreenOnEffect(shouldKeepScreenOn(connection.phase))
    AaBridgeTheme {
        AutoCloseOnConnect(activity)
        var screen by rememberSaveable { mutableStateOf(firstScreen) }
        var fromSettings by rememberSaveable { mutableStateOf(false) }
        var settingsOrigin by rememberSaveable { mutableStateOf(Screen.HOME) }
        var qiblaEnabled by remember { mutableStateOf(QiblaSettings.enabled(activity)) }
        var mirrorEnabled by remember { mutableStateOf(HeadUnitDisplaySettings.mirrorMode(activity)) }
        val onScreenChange: (Screen, Boolean) -> Unit = { destination, staysFromSettings ->
            if (destination == Screen.SETTINGS) {
                settingsOrigin = screen
            }
            uiLog.log("navigate: ${screen.name} -> ${destination.name} fromSettings=$staysFromSettings")
            screen = destination
            fromSettings = staysFromSettings
        }
        val onQiblaEnabledChange: (Boolean) -> Unit = { enabled ->
            qiblaEnabled = enabled
            if (!enabled && settingsOrigin == Screen.QIBLA) settingsOrigin = Screen.HOME
        }
        val onMirrorEnabledChange: (Boolean) -> Unit = { enabled ->
            mirrorEnabled = enabled
            HeadUnitDisplaySettings.setMirrorMode(activity, enabled)
            if (!enabled && settingsOrigin == Screen.MIRROR) settingsOrigin = Screen.HOME
        }
        MainContentEffects(qiblaEnabled, mirrorEnabled, screen, onScreenChange)
        val whatsNewNote = rememberWhatsNewNote(activity)
        var showWhatsNew by rememberSaveable { mutableStateOf(whatsNewNote != null) }
        val markChangelogSeen = {
            UpdateSettings.setChangelogLastSeenVersion(activity, BuildConfig.VERSION_NAME)
        }
        val isRootScreen = screen in PRIMARY_SCREENS || screen == Screen.SETUP
        val back = {
            val (destination, staysFromSettings) = backDestination(
                fromSettings,
                screen,
                settingsOrigin,
            )
            onScreenChange(destination, staysFromSettings)
        }
        androidx.activity.compose.BackHandler(enabled = !isRootScreen) { back() }
        MainNavigation(
            MainNavigationArgs(
                activity = activity,
                screen = screen,
                backContext = BackContext(fromSettings, settingsOrigin),
                connection = connection,
                qiblaEnabled = qiblaEnabled,
                onQiblaEnabledChange = onQiblaEnabledChange,
                mirrorEnabled = mirrorEnabled,
                onMirrorEnabledChange = onMirrorEnabledChange,
                onScreenChange = onScreenChange,
                connectCommandRequested = activity.connectCommandRequested.value,
                connectCommandRequestedAtMs = activity.connectCommandRequestedAtMs.longValue,
                onConnectConsumed = { activity.connectCommandRequested.value = false },
                onLanguageChanged = { lang ->
                    LanguageSettings.setAppLanguage(activity, lang)
                    activity.recreate()
                },
            ),
        )
        if (showWhatsNew && whatsNewNote != null) {
            WhatsNewDialog(
                notes = whatsNewNote.notes,
                onSeen = {
                    markChangelogSeen()
                    showWhatsNew = false
                },
                onViewAll = {
                    onScreenChange(Screen.CHANGELOG, true)
                    markChangelogSeen()
                    showWhatsNew = false
                },
            )
        }
    }
}

@Composable
private fun MainContentEffects(
    qiblaEnabled: Boolean,
    mirrorEnabled: Boolean,
    screen: Screen,
    onScreenChange: (Screen, Boolean) -> Unit,
) {
    androidx.compose.runtime.LaunchedEffect(qiblaEnabled, screen) {
        if (!qiblaEnabled && screen == Screen.QIBLA) {
            onScreenChange(Screen.HOME, false)
        }
    }
    androidx.compose.runtime.LaunchedEffect(mirrorEnabled, screen) {
        if (!mirrorEnabled && screen == Screen.MIRROR) {
            onScreenChange(Screen.HOME, false)
        }
    }
}

@Composable
private fun rememberWhatsNewNote(activity: MainActivity): ReleaseNote? {
    return remember {
        val launchedByCar = activity.intent?.action == UsbManager.ACTION_USB_ACCESSORY_ATTACHED &&
            activity.intent?.flags?.and(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0
        val seenVersion = UpdateSettings.changelogLastSeenVersion(activity)
        if (!launchedByCar && seenVersion != BuildConfig.VERSION_NAME) {
            ChangelogRepository.current(activity)
        } else {
            null
        }
    }
}
