package dev.caraalink

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.graphics.Color
import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbManager
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.caraalink.aa.AaSessionProbe
import dev.caraalink.aa.AaTlsReceiver
import dev.caraalink.aa.AaVersionProbe
import dev.caraalink.aa.AndroidAutoServer
import dev.caraalink.connection.ConnectionStateHolder
import dev.caraalink.diagnostics.ConnectionMetrics
import dev.caraalink.diagnostics.CrashMarker
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.service.UsbLinkForegroundService
import dev.caraalink.settings.AppearanceSettings
import dev.caraalink.settings.LanguageSettings
import dev.caraalink.settings.PreferenceKeys
import dev.caraalink.settings.SetupSettings
import dev.caraalink.settings.TargetDestinationSettings
import dev.caraalink.settings.TargetHistorySettings
import dev.caraalink.settings.activityInfoOrientation
import dev.caraalink.settings.prefs
import dev.caraalink.target.resolveSharedTarget
import dev.caraalink.ui.LaunchSourceHolder
import dev.caraalink.ui.Screen
import dev.caraalink.ui.isRepeatedAttach
import dev.caraalink.ui.permissionsGranted
import androidx.core.content.IntentCompat
import dev.caraalink.ui.theme.isDarkTheme
import dev.caraalink.update.UpdateChecker
import dev.aditixl7.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** The phone app: one Compose activity; also where Android sends the car's USB attach. */
class MainActivity : AppCompatActivity() {

    private val uiLog by lazy { DiagnosticLogger(this, "ui") }
    private val shareScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    companion object {
        private const val TAG = "MainActivity"
    }

    /**
     * A `COMMAND_CONNECT` deep-link (QS tile fallback, retry notification)
     * arrived and awaits Home's prerequisite validation. Compose state so
     * `onNewIntent` on the running activity reaches the composed Home.
     */
    internal val connectCommandRequested = mutableStateOf(false)

    /**
     * When the pending connect command arrived (elapsed realtime), for
     * Home's TTL check. Snapshot state so a second command arriving while
     * Home's validation effect is suspended still re-keys that effect.
     */
    internal val connectCommandRequestedAtMs = mutableLongStateOf(0L)

    private fun captureConnectCommand() {
        if (LaunchSourceHolder.consumeCommand(LaunchSourceHolder.COMMAND_CONNECT)) {
            connectCommandRequested.value = true
            connectCommandRequestedAtMs.longValue = SystemClock.elapsedRealtime()
        }
    }

    override fun attachBaseContext(newBase: Context) {
        // Localize the activity context from the persisted preference before
        // creation. Applying the locale at
        // attach time loads correctly-configured resources from the start;
        // swapping LocalContext mid-composition left string resources stale
        // on some OEM skins.
        super.attachBaseContext(
            LanguageSettings.contextWithLanguage(newBase, LanguageSettings.effectiveLanguage(newBase))
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyUiOrientationFromPrefs()
        applySystemBarStyle()
        Log.i(TAG, "onCreate: launch intent action=${intent?.action} extras=${intent?.extras}")
        CrashMarker.consumeLastCrash(this)?.let { summary ->
            Toast.makeText(this, getString(R.string.crash_restart, summary), Toast.LENGTH_LONG).show()
        }
        // Cold start only: recreations (rotation, language switch, theme)
        // must not hit the network again.
        if (savedInstanceState == null) {
            UpdateChecker.checkIfDue(this)
        }
        LaunchSourceHolder.capture(intent, isRecreate = savedInstanceState != null)
        captureConnectCommand()
        ConnectionMetrics.recordAppOpened(this)
        maybeAutoStartOnAttach(intent, recreated = savedInstanceState != null)
        maybeStartAaTls(intent)
        maybeHandleTargetShare(intent, recreated = savedInstanceState != null)
        val firstScreen = if (
            SetupSettings.setupComplete(this) &&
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
                val accessory = IntentCompat.getParcelableExtra(
                    intent,
                    UsbManager.EXTRA_ACCESSORY,
                    UsbAccessory::class.java,
                )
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

    /** Reads a shared Google Maps destination and stores it for the dashboard compass. */
    private fun maybeHandleTargetShare(intent: Intent?, recreated: Boolean) {
        val shareIntent = intent?.takeIf {
            it.action == Intent.ACTION_SEND &&
                !recreated &&
                it.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0 &&
                it.type?.startsWith("text/plain") == true
        } ?: return
        val text = shareIntent.getStringExtra(Intent.EXTRA_TEXT)
        val subject = shareIntent.getStringExtra(Intent.EXTRA_SUBJECT)
        shareScope.launch {
            val destination = runCatching {
                resolveSharedTarget(
                    this@MainActivity,
                    text,
                    subject,
                    getString(R.string.target_default_name),
                )
            }.onFailure { uiLog.log("target share resolve failed: ${it.message}") }.getOrNull()
            if (destination == null) {
                uiLog.log("target share unresolved: see TargetShareResolver log")
                Toast.makeText(this@MainActivity, R.string.target_share_failed, Toast.LENGTH_SHORT).show()
            } else if (!TargetDestinationSettings.save(this@MainActivity, destination)) {
                uiLog.log("target share save rejected: invalid coordinates")
                Toast.makeText(this@MainActivity, R.string.target_share_failed, Toast.LENGTH_SHORT).show()
            } else {
                TargetHistorySettings.add(this@MainActivity, destination)
                uiLog.log("target share saved: ${destination.name}")
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.target_share_saved, destination.name),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    override fun onDestroy() {
        shareScope.cancel()
        super.onDestroy()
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
        requestedOrientation = AppearanceSettings.uiOrientation(this).activityInfoOrientation()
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


    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        Log.i(TAG, "onNewIntent: action=${intent.action}")
        LaunchSourceHolder.capture(intent)
        captureConnectCommand()
        ConnectionMetrics.recordAppOpened(this)
        maybeAutoStartOnAttach(intent)
        maybeStartAaTls(intent)
        maybeHandleTargetShare(intent, recreated = false)
    }

}
