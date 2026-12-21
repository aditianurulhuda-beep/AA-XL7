package dev.caraalink

import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbManager
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.caraalink.aa.AaSessionProbe
import dev.caraalink.aa.AaTlsReceiver
import dev.caraalink.aa.AaVersionProbe
import dev.caraalink.aa.AndroidAutoServer
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.diagnostics.ConnectionMetrics
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.service.UsbLinkForegroundService
import dev.caraalink.settings.AppSettings
import dev.caraalink.settings.PreferenceKeys
import dev.caraalink.settings.activityInfoOrientation
import dev.caraalink.settings.prefs
import dev.caraalink.ui.AboutScreen
import dev.caraalink.ui.ChangelogScreen
import dev.caraalink.ui.DeveloperToolsScreen
import dev.caraalink.ui.HelpScreen
import dev.caraalink.ui.ConnectCommand
import dev.caraalink.ui.HomeConnectedPage
import dev.caraalink.ui.HomeScreen
import dev.caraalink.ui.LaunchSourceHolder
import dev.caraalink.ui.SettingsScreen
import dev.caraalink.ui.AutoCloseOnConnect
import dev.caraalink.ui.SetupScreen
import dev.caraalink.ui.rememberConnection
import dev.caraalink.ui.theme.AaBridgeTheme
import dev.caraalink.ui.theme.isDarkTheme
import dev.caraalink.ui.SettingsDestination
import dev.caraalink.ui.WhatsNewDialog
import dev.caraalink.ui.isRepeatedAttach
import dev.caraalink.ui.permissionsGranted
import dev.caraalink.update.ChangelogRepository
import dev.caraalink.update.UpdateChecker
import dev.caraalink.diagnostics.CrashMarker
import dev.caraalink.connection.ConnectionStateHolder
import dev.caraalink.ui.KeepScreenOnEffect
import dev.caraalink.ui.shouldKeepScreenOn
import dev.aditixl7.BuildConfig
import dev.aditixl7.R
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.os.SystemClock
import androidx.activity.SystemBarStyle

enum class Screen { SETUP, HOME, HOME_CONNECTED, SETTINGS, HELP, ABOUT, CHANGELOG, DEV_TOOLS }

private val SETTINGS_BACK_SCREENS = setOf(Screen.HELP, Screen.ABOUT, Screen.DEV_TOOLS)

/**
 * Where Back from [screen] lands and whether the "came from Settings"
 * flag survives it: the Settings sub-pages return to Settings keeping
 * the flag; everything else (Changelog included -- it is reached via
 * About but was never a Settings sub-page in this model) goes Home
 * and clears it. Pure so navigation can be characterized without an
 * Activity.
 */
internal data class BackContext(
    val fromSettings: Boolean,
    val fromDashboard: Boolean,
)

/**
 * Where Back from [screen] lands. [fromSettings] is true while inside a
 * Settings sub-page (Help/About/DeveloperTools) so Back returns to Settings.
 * [fromDashboard] is true when Settings was opened from the connected
 * dashboard, so Back returns there instead of Home.
 */
internal fun backDestination(
    fromSettings: Boolean,
    screen: Screen,
    fromDashboard: Boolean = false,
): Pair<Screen, Boolean> =
    if (fromSettings && screen in SETTINGS_BACK_SCREENS) {
        Screen.SETTINGS to true
    } else if (screen == Screen.SETTINGS && fromDashboard) {
        Screen.HOME_CONNECTED to false
    } else {
        Screen.HOME to false
    }

/** The phone app: one Compose activity; also where Android sends the car's USB attach. */
class MainActivity : AppCompatActivity() {

    private val uiLog by lazy { DiagnosticLogger(this, "ui") }

    companion object {
        private const val TAG = "MainActivity"
    }

    /**
     * A `COMMAND_CONNECT` deep-link (QS tile fallback, retry notification)
     * arrived and awaits Home's prerequisite validation. Compose state so
     * `onNewIntent` on the running activity reaches the composed Home.
     */
    private val connectCommandRequested = mutableStateOf(false)

    /**
     * When the pending connect command arrived (elapsed realtime), for
     * Home's TTL check. Snapshot state so a second command arriving while
     * Home's validation effect is suspended still re-keys that effect.
     */
    private val connectCommandRequestedAtMs = mutableStateOf(0L)

    private fun captureConnectCommand() {
        if (LaunchSourceHolder.consumeCommand(LaunchSourceHolder.COMMAND_CONNECT)) {
            connectCommandRequested.value = true
            connectCommandRequestedAtMs.value = SystemClock.elapsedRealtime()
        }
    }

    // True when the next recreate() is triggered by a language switch; skips
    // the automatic GitHub update check so changing language doesn't hit the
    // network on every tap.
    private var skipUpdateCheckOnRecreate = false

    override fun attachBaseContext(newBase: Context) {
        // Localize the activity context from the persisted preference before
        // creation. Applying the locale at
        // attach time loads correctly-configured resources from the start;
        // swapping LocalContext mid-composition left string resources stale
        // on some OEM skins.
        super.attachBaseContext(
            AppSettings.contextWithLanguage(newBase, AppSettings.effectiveLanguage(newBase))
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("skip_update_check_on_recreate", skipUpdateCheckOnRecreate)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Skip automatic update check when this recreate was triggered by a
        // language switch (flag persisted via onSaveInstanceState below).
        skipUpdateCheckOnRecreate = savedInstanceState?.getBoolean("skip_update_check_on_recreate") ?: false
        applyUiOrientationFromPrefs()
        applySystemBarStyle()
        Log.i(TAG, "onCreate: launch intent action=${intent?.action} extras=${intent?.extras}")
        CrashMarker.consumeLastCrash(this)?.let { summary ->
            Toast.makeText(this, getString(R.string.crash_restart, summary), Toast.LENGTH_LONG).show()
        }
        if (!skipUpdateCheckOnRecreate) {
            UpdateChecker.checkIfDue(this)
        }
        LaunchSourceHolder.capture(intent, isRecreate = savedInstanceState != null)
        captureConnectCommand()
        ConnectionMetrics.recordAppOpened(this)
        maybeAutoStartOnAttach(intent, recreated = savedInstanceState != null)
        maybeStartAaTls(intent)
        val firstScreen = if (
            AppSettings.setupComplete(this) &&
            permissionsGranted(this)
        ) Screen.HOME else Screen.SETUP
        try {
            setContent {
                MainContent(activity = this@MainActivity, firstScreen = firstScreen)
            }
        } catch (ignored: Throwable) {
            Log.e(TAG, "setContent crashed", ignored)
            // Fall back to a blank screen rather than crashing the app outright.
        }
    }

    @Composable
    private fun MainContent(activity: MainActivity, firstScreen: Screen) {
        val connection = rememberConnection()
        KeepScreenOnEffect(shouldKeepScreenOn(connection.phase))
        AaBridgeTheme {
            AutoCloseOnConnect(activity)
            var screen by rememberSaveable { mutableStateOf(firstScreen) }
            var fromSettings by rememberSaveable { mutableStateOf(false) }
            var settingsOpenedFromDashboard by rememberSaveable { mutableStateOf(false) }
            val onScreenChange: (Screen, Boolean) -> Unit = { destination, staysFromSettings ->
                if (destination == Screen.SETTINGS) {
                    settingsOpenedFromDashboard = screen == Screen.HOME_CONNECTED
                }
                uiLog.log("navigate: ${screen.name} -> ${destination.name} fromSettings=$staysFromSettings")
                screen = destination
                fromSettings = staysFromSettings
            }
            val whatsNewNote = remember {
                val launchedByCarFlag = launchedByCar(activity.intent)
                val seenVersion = AppSettings.changelogLastSeenVersion(activity)
                if (!launchedByCarFlag && seenVersion != BuildConfig.VERSION_NAME) {
                    ChangelogRepository.current(activity)
                } else {
                    null
                }
            }
            var showWhatsNew by rememberSaveable { mutableStateOf(whatsNewNote != null) }
            val markChangelogSeen = {
                AppSettings.setChangelogLastSeenVersion(activity, BuildConfig.VERSION_NAME)
            }
            val back = {
                val (destination, staysFromSettings) = backDestination(
                    fromSettings,
                    screen,
                    settingsOpenedFromDashboard,
                )
                onScreenChange(destination, staysFromSettings)
            }
            // Home and the connected dashboard are siblings: system Back on either
            // minimizes the app instead of navigating between them. In-app toggles
            // (the dashboard chevron) still use back() to switch.
            val isRootScreen = screen == Screen.HOME || screen == Screen.SETUP || screen == Screen.HOME_CONNECTED
            BackHandler(enabled = !isRootScreen) { back() }
            MainNavigation(
                activity = activity,
                screen = screen,
                backContext = BackContext(fromSettings, settingsOpenedFromDashboard),
                connection = connection,
                onScreenChange = onScreenChange,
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
    private fun MainNavigation(
        activity: MainActivity,
        screen: Screen,
        backContext: BackContext,
        connection: ConnectionSnapshot,
        onScreenChange: (Screen, Boolean) -> Unit,
    ) {
        val back = {
            val (destination, staysFromSettings) = backDestination(
                backContext.fromSettings,
                screen,
                backContext.fromDashboard,
            )
            onScreenChange(destination, staysFromSettings)
        }
        when (screen) {
            Screen.SETUP -> SetupScreen(onDone = { onScreenChange(Screen.HOME, false) }, activity = activity)
            Screen.HOME -> HomeScreen(
                onOpenSettings = {
                    onScreenChange(Screen.SETTINGS, false)
                },
                onPermissionsRevoked = { onScreenChange(Screen.SETUP, false) },
                onOpenHomeConnected = { onScreenChange(Screen.HOME_CONNECTED, false) },
                connectCommand = ConnectCommand(
                    requested = activity.connectCommandRequested.value,
                    atMs = activity.connectCommandRequestedAtMs.value,
                ),
                onConnectConsumed = { activity.connectCommandRequested.value = false },
            )
            Screen.HOME_CONNECTED -> HomeConnectedPage(
                connection = connection,
                onBack = back,
                onOpenSettings = {
                    onScreenChange(Screen.SETTINGS, false)
                },
            )
            Screen.SETTINGS -> SettingsScreen(
                activity = activity,
                onBack = back,
                onNavigateDestination = { destination ->
                    onScreenChange(
                        when (destination) {
                            SettingsDestination.HELP -> Screen.HELP
                            SettingsDestination.ABOUT -> Screen.ABOUT
                            SettingsDestination.DEV_TOOLS -> Screen.DEV_TOOLS
                        },
                        true,
                    )
                },
                onLanguageChange = { lang ->
                    activity.uiLog.log("language changed to $lang")
                    activity.skipUpdateCheckOnRecreate = true
                    AppSettings.setAppLanguage(activity, lang)
                    activity.recreate()
                },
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
        }
    }

    /**
     * Debug-build-only headless entry point for the AA TLS receiver, so it can
     * be driven over adb rather than by tapping Developer Tools:
     *
     *   adb shell am start -n com.aditianurulhuda.aaxl7/dev.caraalink.MainActivity --es aa_tls start \
     *       [--es aa_mode dial|listen] [--es aa_role server|client|auto] \
     *       [--ei aa_port 5277] [--es aa_host 127.0.0.1]
     *
     *   adb shell am start -n com.aditianurulhuda.aaxl7/dev.caraalink.MainActivity --es aa_tls stop
     *
     * Refuses to do anything outside a debuggable build, so a release APK
     * can't be poked into opening a listener from the shell.
     */
    private fun maybeStartAaTls(intent: Intent?) {
        val probe = intent?.getStringExtra("aa_probe")
        if (probe != null) {
            handleAaProbe(probe, intent)
            return
        }
        val op = intent?.getStringExtra("aa_tls") ?: return
        handleAaTls(op, intent)
    }

    private fun handleAaProbe(probe: String, intent: Intent) {
        if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0) return
        when (probe) {
            "stop" -> { AaVersionProbe.active?.stop(); AaSessionProbe.active?.stop() }
            "session" -> if (AaSessionProbe.active == null) {
                val cfg = AaSessionProbe.Config(
                    versionMajor = intent.getIntExtra("aa_vmajor", -1).takeIf { it >= 0 },
                    versionMinor = intent.getIntExtra("aa_vminor", -1).takeIf { it >= 0 },
                )
                AaSessionProbe(this, cfg).start()
            }
            else -> if (AaVersionProbe.active == null) AaVersionProbe(this).start()
        }
    }

    private fun handleAaTls(op: String, intent: Intent) {
        val debuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (debuggable) {
            if (op == "stop") {
                Log.i(TAG, "aa_tls: stopping receiver")
                AaTlsReceiver.active?.stop()
                Toast.makeText(this, getString(R.string.aa_tls_stopped), Toast.LENGTH_SHORT).show()
            } else if (AaTlsReceiver.active != null) {
                Log.w(TAG, "aa_tls: receiver already running, ignoring '$op'")
                Toast.makeText(this, getString(R.string.aa_tls_already_running), Toast.LENGTH_SHORT).show()
            } else {
                val mode = when (intent.getStringExtra("aa_mode")?.lowercase()) {
                    "listen" -> AaTlsReceiver.Mode.LISTEN
                    else -> AaTlsReceiver.Mode.DIAL
                }
                val role = when (intent.getStringExtra("aa_role")?.lowercase()) {
                    "server" -> AaTlsReceiver.TlsRole.SERVER
                    "client" -> AaTlsReceiver.TlsRole.CLIENT
                    else -> AaTlsReceiver.TlsRole.AUTO
                }
                val config = AaTlsReceiver.Config(
                    mode = mode,
                    host = intent.getStringExtra("aa_host") ?: "127.0.0.1",
                    port = intent.getIntExtra("aa_port", AndroidAutoServer.PORT),
                    tlsRole = role,
                )
                Log.i(TAG, "aa_tls: starting receiver $config")
                AaTlsReceiver(this, config).start()
                Toast.makeText(
                    this,
                    getString(R.string.aa_tls_started, mode.name, role.name),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        } else {
            Log.w(TAG, "aa_tls='$op' ignored: not a debuggable build")
        }
    }

    private fun maybeAutoStartOnAttach(intent: Intent?, recreated: Boolean = false) {
        if (intent?.action == UsbManager.ACTION_USB_ACCESSORY_ATTACHED) {
            val fromRecents = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
            if (!isRepeatedAttach(recreated || fromRecents, ConnectionStateHolder.snapshot)) {
                @Suppress("DEPRECATION")
                val accessory = intent.getParcelableExtra<UsbAccessory>(UsbManager.EXTRA_ACCESSORY)
                if (accessory != null) {
                    Log.i(TAG, "maybeAutoStartOnAttach: launched via attach intent, starting car session")
                    val serviceIntent = Intent(this, UsbLinkForegroundService::class.java)
                        .setAction(UsbLinkForegroundService.ACTION_START_SESSION)
                        .putExtra(UsbManager.EXTRA_ACCESSORY, accessory)
                    startForegroundService(serviceIntent)
                }
            }
        }
    }

    // When the app is already running, picking it in the USB chooser delivers
    // the attach intent here instead of onCreate.
    override fun onResume() {
        super.onResume()
        applyUiOrientationFromPrefs()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Re-apply orientation preference after any configuration change
        // (rotation, dark/light mode, font scale, etc.) so the activity is
        // not recreated and the UI stays in place.
        applyUiOrientationFromPrefs()
        applySystemBarStyle()
    }

    /**
     * Status/navigation bar icon contrast follows the resolved theme mode (not
     * only the system one), so the bars stay readable when Theme is forced to
     * Light or Dark in Settings.
     */
    private fun applySystemBarStyle() {
        val style = SystemBarStyle.auto(
            Color.TRANSPARENT,
            Color.TRANSPARENT,
            detectDarkMode = { resources -> isDarkTheme(this, resources.configuration) },
        )
        // Edge-to-edge may not be supported on all OEM skins / API levels -- don't let it crash launch.
        runCatching { enableEdgeToEdge(style, style) }
            .onFailure { Log.w(TAG, "enableEdgeToEdge failed", it) }
    }

    /** A Theme change made in Settings must repaint the system bars too. */
    private val themeModeListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == PreferenceKeys.THEME_MODE) applySystemBarStyle()
        }

    /** Logs every persisted preference change so user actions are traceable.
     *  Only the key is logged by default; values are included only for the
     *  video/mic tuning keys where the number matters for debugging, so device
     *  identity (car address/name, gateway, ...) never lands in the shared log. */
    private val valueLoggedKeys = setOf(
        PreferenceKeys.VIDEO_RESOLUTION_MODE,
        PreferenceKeys.VIDEO_RESOLUTION_CUSTOM_WIDTH,
        PreferenceKeys.VIDEO_RESOLUTION_CUSTOM_HEIGHT,
        PreferenceKeys.VIDEO_FRAME_RATE,
        PreferenceKeys.VIDEO_BITRATE_KBPS,
        PreferenceKeys.VIDEO_DPI_AUTO,
        PreferenceKeys.VIDEO_DPI_MANUAL,
        PreferenceKeys.VIDEO_DOWNSCALE_720P,
        PreferenceKeys.CAR_ORIENTATION,
        PreferenceKeys.AA_AUTO_CROP,
        PreferenceKeys.AA_FILL_MODE,
        PreferenceKeys.AA_AUDIO_ROUTE,
        PreferenceKeys.AA_MIC_GAIN,
        PreferenceKeys.DEBUG_VERBOSE_LOGGING,
        PreferenceKeys.DEBUG_OVERLAY,
    )
    private val userPrefListener =
        SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == null) return@OnSharedPreferenceChangeListener
            val value = if (key in valueLoggedKeys) "=${prefs.all[key]}" else ""
            uiLog.log("pref changed: $key$value")
        }

    private fun applyUiOrientationFromPrefs() {
        requestedOrientation = AppSettings.uiOrientation(this).activityInfoOrientation()
    }

    override fun onStart() {
        super.onStart()
        prefs(this).registerOnSharedPreferenceChangeListener(themeModeListener)
        prefs(this).registerOnSharedPreferenceChangeListener(userPrefListener)
        // No auto-connect: LAN/hotspot is started explicitly with "Connect without a cable".
        // Auto-starting caused repeated session churn that broke the car's connect-back.
    }

    override fun onStop() {
        prefs(this).unregisterOnSharedPreferenceChangeListener(themeModeListener)
        prefs(this).unregisterOnSharedPreferenceChangeListener(userPrefListener)
        super.onStop()
    }

    /** The car's USB attach opens the app right as the driver sets off; no pop-up then. */
    private fun launchedByCar(intent: Intent?): Boolean =
        intent?.action == UsbManager.ACTION_USB_ACCESSORY_ATTACHED &&
            intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        Log.i(TAG, "onNewIntent: action=${intent.action}")
        LaunchSourceHolder.capture(intent)
        captureConnectCommand()
        ConnectionMetrics.recordAppOpened(this)
        maybeAutoStartOnAttach(intent)
        maybeStartAaTls(intent)
    }

}
