package dev.caraalink.service

import dev.caraalink.settings.StandbySettings
import dev.caraalink.settings.SetupSettings
import dev.caraalink.settings.NetworkSettings

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.usb.UsbAccessory
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import dev.caraalink.MainActivity
import dev.caraalink.connection.CarLink
import dev.caraalink.connection.ConnectionPhase
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.connection.ConnectionStateHolder
import dev.caraalink.connection.WirelessPhase
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.link.CarSession
import dev.caraalink.link.TransportEnd
import dev.aditixl7.R
import dev.caraalink.trip.TripStats
import dev.caraalink.aa.AaSessionProbe
import dev.caraalink.ui.LaunchSourceHolder
import dev.caraalink.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import dev.caraalink.wireless.CarHello
import dev.caraalink.wireless.RememberedCar

/**
 * Keeps the USB link alive while the app is backgrounded (screen off is
 * expected and fine — see claude/roadmap.md; this does NOT force the screen
 * on, only holds a partial wake lock so the CPU doesn't doze mid-read).
 * The cable diagnostics (sniffer/ADB probe) are owned by
 * [UsbAccessoryStarter].
 *
 * Thin orchestrator: cable entry/session lifecycle lives in
 * [UsbAccessoryStarter], passive broadcasts in [UsbLinkReceiver], USB attempt
 * metrics in [UsbMetrics], and the foreground notification/QS tile in
 * [FgsStatusNotifier]. Wireless lifecycle stays in [WirelessSessionController].
 */
class UsbLinkForegroundService : Service(), WirelessSessionController.Host, UsbAccessoryStarter.Host {

    private val handler = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private var session: CarSession? = null
    private var stopping = false
    // Background standby (QS toggle): stay alive watching for the network
    // that last carried a successful connection, then start one LAN search.
    private var standbyMode = false
    private val standbyWatcher by lazy {
        StandbyWatcher(
            this,
            handler,
            onTrigger = {
                wirelessController.standbyTriggeredAttempt = true
                wirelessController.beginLan()
            },
            onServerDead = { notifyRetryConnect(getString(R.string.notif_standby_server_dead)) },
        )
    }

    /** Foreground-type policy; the microphone type is declared only while an AA session is up. */
    private val foregroundPolicy by lazy {
        ForegroundTypePolicy(
            this,
            isStandby = { standbyMode },
            targetName = { wirelessController.targetName },
            log = { phoneLog.log(it) },
        )
    }

    /** Foreground notification + Quick Settings tile sync. */
    private val statusNotifier by lazy {
        FgsStatusNotifier(
            this,
            isStandby = { standbyMode },
            targetName = { wirelessController.targetName },
        )
    }

    private val usbMetrics by lazy { UsbMetrics(this) }

    private val receivers by lazy {
        UsbLinkReceiver(
            context = this,
            handler = handler,
            log = { msg -> Log.i(TAG, msg) },
            phoneLog = { msg -> phoneLog.log(msg) },
            mediaLog = { msg -> mediaLog.log(msg) },
            onDetachExpired = {
                stopping = true
                stopSelfCleanly()
            },
        )
    }

    private val accessoryStarter = UsbAccessoryStarter(
        context = this,
        handler = handler,
        host = this,
        usbMetrics = usbMetrics,
        foregroundPolicy = foregroundPolicy,
        receivers = receivers,
    )

    /** Wireless discovery/hello/reconnect lifecycle; this service stays its Host. */
    private val standbyArming by lazy {
        StandbyArming(
            this,
            setStandbyMode = { standbyMode = it },
            isStandbyMode = { standbyMode },
            foregroundPolicy = foregroundPolicy,
            standbyWatcher = standbyWatcher,
            statusNotifier = statusNotifier,
        )
    }

    private val wirelessController: WirelessSessionController by lazy {
        WirelessSessionController(this, handler, wirelessLog, this)
    }

    private val wirelessLog by lazy { DiagnosticLogger(this, "wireless") }
    private val phoneLog by lazy { DiagnosticLogger(this, "phone") }
    private val mediaLog by lazy { DiagnosticLogger(this, "media") }

    // WirelessSessionController.Host: the service-side state the controller drives.
    override var currentSession: CarSession?
        get() = session
        set(value) {
            session = value
        }

    override var isStopping: Boolean
        get() = stopping
        set(value) {
            stopping = value
        }

    override val isStandbyMode: Boolean
        get() = standbyMode

    override fun createSession(onEnded: (String, TransportEnd) -> Unit): CarSession =
        newSession(null, keepAndroidAuto = true) { endedSession, reason, end ->
            handler.post { if (session === endedSession) onEnded(reason, end) }
        }

    // UsbAccessoryStarter.Host: cable session factory.
    override fun createUsbSession(
        accessory: UsbAccessory,
        onEnded: (CarSession, String, TransportEnd) -> Unit,
    ): CarSession = newSession(accessory, keepAndroidAuto = false) { endedSession, reason, end ->
        onEnded(endedSession, reason, end)
    }

    override fun startForegroundWireless() = foregroundPolicy.startSession(wireless = true)

    override fun needsLocationForWireless(): Boolean = needsLocationForWifiDirect()

    override fun hasWirelessFineLocation(): Boolean = hasFineLocation()

    override fun refreshNotification() {
        accessoryStarter.maybeScheduleReconnect(ConnectionStateHolder.snapshot)
        statusNotifier.updateNotification(ConnectionStateHolder.snapshot)
    }

    override fun closeWireless(disconnect: Boolean) = wirelessController.closeWireless(disconnect)

    override fun stopSelfOnly() = stopSelf()

    /** Builds a session and hands it its own end callback (which needs the session identity). */
    private fun newSession(
        accessory: UsbAccessory?,
        keepAndroidAuto: Boolean,
        onEnded: (CarSession, String, TransportEnd) -> Unit,
    ): CarSession {
        lateinit var s: CarSession
        s = CarSession(
            this,
            accessory,
            keepAndroidAuto,
            onAaSessionActiveChanged = { active ->
                foregroundPolicy.setAaSessionActive(active)
                handler.post { foregroundPolicy.reconcileMic() }
            },
        ) { reason, end -> onEnded(s, reason, end) }
        return s
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateCollectJob: Job? = null

    /**
     * Handles a new connection snapshot with previous-phase awareness so that
     * short-lived transitions are not lost due to StateFlow conflation.
     *
     * The state-machine decision lives in [ConnectionSnapshotProcessor] (via
     * [UsbMetrics]); this method only executes the resulting effects on
     * Android objects (Handler, service settings, metrics, widget). The
     * cable-side stop rule runs first so a terminal ERROR can tear the
     * service down before the notification is refreshed.
     */
    private fun onConnectionSnapshot(
        snapshot: ConnectionSnapshot,
        previousPhase: ConnectionPhase?,
        previousWireless: WirelessPhase?,
    ) {
        accessoryStarter.maybeScheduleReconnect(snapshot)
        statusNotifier.updateNotification(snapshot)
        statusNotifier.syncQsTile(snapshot)

        val effects = usbMetrics.process(snapshot, previousPhase, previousWireless)

        if (effects.notifyWirelessStreaming) {
            handler.post { wirelessController.onWirelessStreaming() }
        }
        if (effects.resetReconnectScheduler) {
            handler.post { accessoryStarter.onLinkStreaming() }
        }
        if (effects.setCarConnectedOnce) {
            SetupSettings.setCarConnectedOnce(this)
        }
        if (effects.recordUsbStreaming) {
            usbMetrics.recordStreaming()
        }
        if (effects.refreshWidget) {
            WidgetUpdater.refreshAll(this)
        }
        if (snapshot.phase == ConnectionPhase.STREAMING && previousPhase != ConnectionPhase.STREAMING) {
            TripStats.startTrip(this)
        }
        if (previousPhase == ConnectionPhase.STREAMING && snapshot.phase != ConnectionPhase.STREAMING) {
            TripStats.endTrip(this)
        }
    }

    override fun onCreate() {
        super.onCreate()
        statusNotifier.createChannel()
        receivers.register()
        // drop(1): act on changes only, matching the former listener semantics
        // (registration never fired for the then-current snapshot).
        // Exception handling + previous-phase tracking so one bad snapshot cannot mute
        // the service and short-lived phase transitions are not conflated away.
        var previousPhase: ConnectionPhase? = ConnectionStateHolder.snapshot.phase
        var previousWireless: WirelessPhase? = ConnectionStateHolder.snapshot.wireless
        val thisService = this
        stateCollectJob = serviceScope.launch {
            ConnectionStateHolder.state.drop(1).collect { snapshot ->
                runCatching {
                    onConnectionSnapshot(snapshot, previousPhase, previousWireless)
                }.onFailure { e ->
                    DiagnosticLogger(thisService, "UsbLinkForegroundService")
                        .log("onConnectionSnapshot failed: ${e.message}")
                }
                previousPhase = snapshot.phase
                previousWireless = snapshot.wireless
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "onStartCommand: action=${intent?.action}")
        when (intent?.action) {
            ACTION_START_SNIFFER -> accessoryStarter.handleStart(intent, recordUsbAttempt = false)
            ACTION_START_ADB_PROBE -> accessoryStarter.handleStart(intent, recordUsbAttempt = false)
            ACTION_START_SESSION -> accessoryStarter.handleStart(intent, recordUsbAttempt = true)
            ACTION_START_WIRELESS -> {
                val address = intent.getStringExtra(EXTRA_CAR_ADDRESS)
                val target = address?.let { RememberedCar(intent.getStringExtra(EXTRA_CAR_NAME) ?: it, it) }
                    ?: NetworkSettings.wirelessCar(this)
                wirelessController.beginWireless(target)
            }
            ACTION_START_LAN -> wirelessController.beginLan()
            ACTION_STANDBY_ON -> standbyArming.enable()
            ACTION_STANDBY_OFF -> {
                standbyArming.disable()
                stopSelfCleanly()
            }
            ACTION_STOP -> {
                Log.i(TAG, "onStartCommand: ACTION_STOP")
                stopping = true
                stopSelfCleanly()
            }
            ACTION_DISCONNECT -> {
                Log.i(TAG, "onStartCommand: ACTION_DISCONNECT")
                disconnectKeepingAa()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        // Shared teardown: stopSelfCleanly() and onDestroy() used to duplicate this
        // and drift (onDestroy used to skip AaSessionProbe.stop(), the standby flag
        // reset and the reconnect scheduler cancel). tornDown makes the second
        // caller a no-op when teardown already ran before stopSelf().
        teardown(stopForegroundAndSelf = false)
        // Service-lifetime-only cleanup; not part of a normal cleanUp().
        stateCollectJob?.cancel()
        stateCollectJob = null
        serviceScope.coroutineContext[Job]?.cancel()
        receivers.unregister()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * One body for every exit path (user stop, retry give-up, service destroy).
     * [stopForegroundAndSelf] is false from onDestroy, where stopForeground/stopSelf
     * are implied by the lifecycle and would be redundant.
     */
    private fun teardown(stopForegroundAndSelf: Boolean) {
        if (tornDown) return
        tornDown = true
        foregroundPolicy.markEnded()
        standbyWatcher.unregister()
        standbyMode = false
        StandbySettings.setStandbyEnabled(this, false)
        // The service is gone: any pending metrics attempt is over.
        usbMetrics.recordAttemptEnded()
        wirelessController.standbyTriggeredAttempt = false
        // Stops the cable session, diagnostics and any pending reconnect.
        accessoryStarter.shutdown()
        wirelessController.closeWireless(disconnect = true)
        // Wireless sessions leave Android Auto running for a handover; the service ending is the last owner.
        AaSessionProbe.active?.stop()
        // Searching phases end with the service; NOT_FOUND, FAILED and WIFI_OFF stay for Home.
        ConnectionStateHolder.update {
            val active = it.wireless == WirelessPhase.SEARCHING ||
                it.wireless == WirelessPhase.CONNECTING ||
                it.wireless == WirelessPhase.RECONNECTING
            it.copy(link = CarLink.NONE, wireless = if (active) WirelessPhase.IDLE else it.wireless)
        }
        releaseWakeLock()
        if (stopForegroundAndSelf) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    @SuppressLint("WakelockTimeout")
    override fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        // Unbounded: the wake lock spans the whole USB session and is released in
        // releaseWakeLock() on stop/destroy, so a timeout would spuriously drop it.
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "caraalink:usb-link").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    override fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun needsLocationForWifiDirect() = Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2

    private fun hasFineLocation() =
        checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    override fun notifyRetryConnect(text: String) {
        FgsNotifications.notifyRetry(this, text)
    }

    private var cleaningUp = false
    private var tornDown = false

    override fun stopSelfCleanly() {
        // A session stopped in here reports ERROR, which reaches maybeScheduleReconnect and calls back in.
        if (cleaningUp || tornDown) return
        cleaningUp = true
        try {
            teardown(stopForegroundAndSelf = true)
        } finally {
            cleaningUp = false
        }
    }

    /**
     * Ring tap while connected: drop the car link only. Gearhead's head unit
     * server cannot be restarted by us once we close its socket, so the local
     * AA session and this foreground service stay alive and the next connect
     * hands the session over to the rebuilt car link. Only turning the AA
     * server off (or the app/process ending) really ends the session.
     */
    private fun disconnectKeepingAa() {
        if (cleaningUp || tornDown) return
        // Branch on the link that was live: only a wireless ring tap keeps the
        // loopback AA session (and this service) alive for the next connect.
        // A cable ring tap must tear the service down fully, since the cable
        // session was built with keepAndroidAuto = false and AA really closes.
        val wasWireless = ConnectionStateHolder.snapshot.link == CarLink.WIRELESS
        wirelessController.closeWireless(disconnect = true)
        accessoryStarter.stopSession()
        ConnectionStateHolder.update {
            it.copy(
                link = CarLink.NONE,
                phase = ConnectionPhase.DISCONNECTED,
                wireless = WirelessPhase.IDLE,
            )
        }
        if (wasWireless) {
            stopping = false
            runCatching { foregroundPolicy.startSession(wireless = true) }
                .onFailure { Log.w(TAG, "foreground re-declare after disconnect failed", it) }
            refreshNotification()
        } else {
            stopping = true
            stopSelfCleanly()
        }
    }

    companion object {
        private const val TAG = "UsbLinkForegroundService"
        internal const val CHANNEL_ID = "usb_link"
        internal const val NOTIFICATION_ID = 1
        internal const val OPEN_TO_RECONNECT_ID = 4

        // Distinct PendingIntent identities (request code + action) per
        // purpose: PendingIntent equality ignores extras, so sharing
        // requestCode 0/component with the FGS or boot intents would make
        // the system hand back a created-earlier PendingIntent without
        // this one's deep-link extras.
        internal const val REQUEST_OPEN_APP = 41
        internal const val REQUEST_RETRY_CONNECT = 42
        internal const val REQUEST_STOP = 43
        internal const val ACTION_OPEN_APP = "dev.caraalink.action.OPEN_APP"
        internal const val ACTION_RETRY_CONNECT = "dev.caraalink.action.RETRY_CONNECT"

        /** "Connect again" deep-link: MainActivity + source/command extras. */
        internal fun retryConnectPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
                .setAction(ACTION_RETRY_CONNECT)
                .apply {
                    putExtra(LaunchSourceHolder.EXTRA_SOURCE, LaunchSourceHolder.SOURCE_NOTIFICATION_RETRY)
                    putExtra(LaunchSourceHolder.EXTRA_COMMAND, LaunchSourceHolder.COMMAND_CONNECT)
                }
            return PendingIntent.getActivity(
                context, REQUEST_RETRY_CONNECT, intent, PendingIntent.FLAG_IMMUTABLE,
            )
        }

        /** Stop-service intent for the foreground-service notification. */
        internal fun stopServicePendingIntent(context: Context): PendingIntent =
            PendingIntent.getService(
                context,
                REQUEST_STOP,
                Intent(context, UsbLinkForegroundService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE,
            )

        /** Plain "open the app" intent for the foreground-service notification. */
        internal fun openAppPendingIntent(context: Context): PendingIntent =
            PendingIntent.getActivity(
                context,
                REQUEST_OPEN_APP,
                Intent(context, MainActivity::class.java).setAction(ACTION_OPEN_APP),
                PendingIntent.FLAG_IMMUTABLE,
            )
        internal const val SEARCH_TIMEOUT_MS = 90_000L

        /**
         * Foreground types for the service: connectedDevice always; location
         * only for a Wi-Fi Direct wireless start on API ≤ 32 (scans counted
         * as location access up to Android 12) with the permission granted,
         * so a reconnect mid-drive keeps working; microphone only when
         * [withMic] and on API ≥ 30 (the type does not exist below, and
         * passing it throws).
         */
        @SuppressLint("InlinedApi")
        internal fun foregroundTypes(
            wireless: Boolean,
            sdkInt: Int,
            hasFineLocation: Boolean,
            withMic: Boolean,
        ): Int {
            var types = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            if (wireless && sdkInt <= Build.VERSION_CODES.S_V2 && hasFineLocation) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            }
            if (withMic && sdkInt >= Build.VERSION_CODES.R) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            return types
        }

        /**
         * Whether the microphone type may be declared on the very call that
         * starts the service: from API 33 the C2D (microphone) type is
         * exempt from the already-running requirement, so a background
         * session start may include it; below that every type must have been
         * granted to an FGS that is already running, so it must wait for the
         * first session-driven redeclare.
         */
        internal fun sdkAllowsStartWithMic(sdkInt: Int): Boolean =
            sdkInt >= Build.VERSION_CODES.TIRAMISU

        const val ACTION_START_SNIFFER = "dev.caraalink.service.action.START_SNIFFER"
        const val ACTION_START_ADB_PROBE = "dev.caraalink.service.action.START_ADB_PROBE"
        const val ACTION_STOP = "dev.caraalink.service.action.STOP"
        /** Drop the car link but keep the local AA session and this service alive for a handover. */
        const val ACTION_DISCONNECT = "dev.caraalink.service.action.DISCONNECT"
        const val ACTION_START_SESSION = "dev.caraalink.service.action.START_SESSION"
        /** A session that just failed stops the service; a leftover ERROR seen by a later update must not. */
        internal fun shouldStopOnError(previous: ConnectionPhase?, snapshot: ConnectionSnapshot): Boolean =
            snapshot.phase == ConnectionPhase.ERROR &&
                previous != ConnectionPhase.ERROR &&
                snapshot.link != CarLink.WIRELESS

        /**
         * Pure terminal rule: a fresh non-wireless ERROR stops the service only
         * when no live session can reopen it. Split out so the snapshot callback
         * stays a thin state-machine wrapper and the rule is unit-testable.
         */
        internal fun shouldStopService(
            previous: ConnectionPhase?,
            snapshot: ConnectionSnapshot,
            hasSession: Boolean,
        ): Boolean = shouldStopOnError(previous, snapshot) && !hasSession

        /**
         * Hello ports to try for [primaryPort]: the advertised/last port first,
         * then legacy 10930 -- unless [legacyFallback] is off (tier-1 cached-IP
         * fast path: one guess, then let tier-2 mDNS discover the current port).
         */
        internal fun helloPorts(primaryPort: Int, legacyFallback: Boolean): List<Int> =
            if (legacyFallback) listOf(primaryPort, CarHello.PORT).distinct() else listOf(primaryPort)

        const val ACTION_START_WIRELESS = "dev.caraalink.service.action.START_WIRELESS"
        const val ACTION_START_LAN = "dev.caraalink.service.action.START_LAN"
        const val ACTION_STANDBY_ON = "dev.caraalink.service.action.STANDBY_ON"
        const val ACTION_STANDBY_OFF = "dev.caraalink.service.action.STANDBY_OFF"

        const val EXTRA_CAR_ADDRESS = "car_address"
        const val EXTRA_CAR_NAME = "car_name"
    }
}
