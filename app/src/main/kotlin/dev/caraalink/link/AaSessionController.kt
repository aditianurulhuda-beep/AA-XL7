package dev.caraalink.link

import dev.caraalink.settings.VideoSettings
import dev.caraalink.util.Threads

import android.content.Context
import android.os.Handler
import android.view.Surface
import dev.caraalink.aa.AaReconnectBus
import dev.caraalink.aa.AaRecoveryPolicy
import dev.caraalink.aa.AaServiceDiscovery
import dev.caraalink.aa.AaSessionProbe
import dev.caraalink.aa.AaVideoDecoder
import dev.caraalink.aa.ProbeFailure
import dev.caraalink.aa.AndroidAutoServer
import dev.caraalink.aa.RecoveryAction
import dev.caraalink.aa.RecoveryConfig
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.diagnostics.PerfStats
import dev.caraalink.video.CarDisplay
import dev.caraalink.video.CarScreen

/**
 * Owns the Android Auto session lifecycle inside a [CarSession]: opening
 * it once the AA server is up, polling for it while the car waits, and
 * the watchdog that restarts a frozen session. Extracted from CarSession
 * so the transport lifecycle there stays one concern; the pure decision
 * functions (mayAutoOpenAa/aaStalled/lostServer) remain on CarSession's
 * companion. The Handler field is CarSession's shared handler (its main
 * looper) -- watchdog cancellation therefore removes only [aaWatchdogTick]
 * by identity, never removeCallbacksAndMessages(null), which would cancel
 * unrelated posts sharing the handler.
 *
 * [recoveryConfig] is a constructor parameter (not part of [Config]) because
 * it is the only dependency with a real default and it varies per car link
 * (the 90 s pre-establish grace when `keepAndroidAuto` is on).
 */
class AaSessionController(
    private val config: Config,
    private val recoveryConfig: RecoveryConfig = RecoveryConfig(),
) {
    /**
     * The controller's four dependencies plus the owner callbacks: the
     * context/logger/display/Handler objects the session drives, and the
     * callbacks back into the owning [CarSession] (release check + frame
     * stats). The recovery policy is *not* here: it is a constructor
     * parameter of [AaSessionController] because it is the only dependency
     * with a real default and it varies per car link, so it does not belong
     * in this value object.
     */
    class Config constructor(
        val context: Context,
        val logger: DiagnosticLogger,
        val display: CarDisplay,
        val main: Handler,
        val callbacks: Callbacks,
    ) {
        /** Callbacks back into the owning [CarSession] plus frame stats. */
        class Callbacks(
            val isReleased: () -> Boolean,
            val frameStats: () -> MirrorFramePump.Stats,
        )

        /** Convenience accessor: reads better than `callbacks.isReleased()`. */
        fun isReleased(): Boolean = callbacks.isReleased()

        /** Convenience accessor: reads better than `callbacks.frameStats()`. */
        fun frameStats(): MirrorFramePump.Stats = callbacks.frameStats()
    }

    /**
     * AA session up/down, forwarded to the service's foreground-type policy
     * (null: ignore). Assigned by the owner after construction instead of being
     * a constructor parameter, so it is not another entry in an already long
     * [Config] list.
     */
    @Volatile
    var onAaSessionActiveChanged: ((Boolean) -> Unit)? = null

    private var aaDecoder: AaVideoDecoder? = null

    /** Resolution the current AA presentation was built for, used when resuming the decoder. */
    private var aaResolution: Pair<Int, Int>? = null

    // `active` is null between an old probe stopping and the new one starting on the thread
    // below, so two calls could race through; this flag closes that gap.
    @Volatile private var openingAa = false

    /** Last probe opened for this car session; kept so self-diagnosis can read its state. */
    @Volatile
    var currentProbe: AaSessionProbe? = null
        private set

    /** Failure of the last AA probe attempt. */
    val lastAaFailure: ProbeFailure
        get() = currentProbe?.lastAttemptFailure ?: ProbeFailure.NONE

    /** True while an AA session is up. */
    val aaSessionActive: Boolean
        get() = currentProbe?.isConnectionActive ?: false

    /** True once video has arrived from Android Auto. */
    val aaHasReceivedVideo: Boolean
        get() = currentProbe?.hasReceivedVideo ?: false

    @Volatile private var pollThread: Thread? = null

    // Confirmed from a real log: when gearhead's own head-unit-server is
    // wedged/recovering, a fixed 10s stall timeout fires faster than it can
    // actually come back -- every restarted probe's FIRST attempt alone (TLS
    // handshake against an unresponsive peer) was eating most of that 10s,
    // so the watchdog kept killing and replacing the probe (always logging
    // "attempt 1/8", never getting to attempt 2) every ~10-15s for 42
    // straight seconds before one attempt happened to land. That's a worse,
    // self-inflicted version of "have to restart head unit server" -- back
    // off the stall threshold on each consecutive watchdog-triggered restart
    // instead of hammering it at the same fixed interval forever.
    private var watchdogRestartStreak = 0
    private var inactiveSince = 0L
    private var statsAt = Triple(0L, 0L, 0L)

    /** Shared with every probe of this car session; survives probe restarts. */
    private val recoveryPolicy = AaRecoveryPolicy(recoveryConfig)

    /** Full car-link rebuild requested by the AA recovery supervisor (level 2). */
    @Volatile
    var onFullRebuildRequested: (String) -> Unit = {}

    @Volatile private var recoveryActionInFlight = false

    @Volatile private var rebuildInFlight = false

    @Volatile private var autoLaunchedAa = false

    /** True while the car is in its own menu / reverse camera: keep AA alive when its surface goes away. */
    @Volatile private var keepAaOnSurfaceRelease = false

    /**
     * HOME/BACK from the head unit means "leave AA on the car screen", usually
     * for CarbitLink's own menu or the reverse camera. The loopback AA session
     * stays up; the next CONFIG_CAPTURE (or car-side tap) re-shows it without a
     * new handshake, which gearhead's single-use server cannot answer.
     */
    fun hideAaForCarMenu() {
        if (config.display.mode != CarDisplay.Mode.AA) return
        config.main.removeCallbacks(aaWatchdogTick)
        keepAaOnSurfaceRelease = true
        autoLaunchedAa = false
        config.display.showStatus(CarScreen.CLOSED)
    }


    fun release() {
        config.main.removeCallbacks(aaWatchdogTick)
        pollThread?.interrupt()
        pollThread = null
        aaDecoder?.stop()
        aaDecoder = null
        aaResolution = null
    }

    /** A restarted head unit invalidated the AA session: allow a fresh open and reset recovery budgets. */
    fun resetAfterHeadUnitRestart() {
        autoLaunchedAa = false
        watchdogRestartStreak = 0
        recoveryPolicy.reset()
    }

    /** Explicit user stop: the supervisor must not auto-rebuild out from under the driver. */
    fun markUserStop() {
        recoveryPolicy.markStopped("user stop")
    }

    /** Rebuilds the AA session on the current car link, e.g. on an explicit user request. */
    fun requestAaRestart() {
        if (rebuildInFlight) return
        rebuildAaSession("user requested restart")
    }

    /** Applies a policy action from the probe worker on the main thread, once at a time. */
    private fun handleRecoveryAction(action: RecoveryAction) {
        if (recoveryActionInFlight) return
        recoveryActionInFlight = true
        config.main.post {
            try {
                when (action) {
                    RecoveryAction.Continue, is RecoveryAction.Retry -> Unit
                    is RecoveryAction.RebuildAa -> rebuildAaSession(action.reason)
                    is RecoveryAction.FullRebuild -> fullRebuild(action.reason)
                    is RecoveryAction.NotifyUser -> notifyRecovery(action.reason)
                    is RecoveryAction.Stop -> config.logger.log("AA recovery: stop requested (${action.reason})")
                }
            } finally {
                recoveryActionInFlight = false
            }
        }
    }

    /** Level 1: tear down the stale probe/session and reopen AA on the same car link. */
    private fun rebuildAaSession(reason: String) {
        if (rebuildInFlight) return
        rebuildInFlight = true
        config.logger.log("AA recovery: rebuilding AA session ($reason)")
        PerfStats.aaRecoveryActions++
        PerfStats.aaRebuilds++
        // Await the old socket on a worker so the UI thread is not blocked by
        // a slow teardown; reopen on the main thread afterwards.
        Threads.newThread({
            AaSessionProbe.stopActiveAndAwait(AA_PROBE_TEARDOWN_TIMEOUT_MS)
            config.main.post {
                try {
                    if (config.isReleased()) return@post
                    // Reset only the probe/fresh-open state; leave recoveryPolicy counters
                    // intact so the AA rebuild budget can fill and escalate to FullRebuild.
                    autoLaunchedAa = false
                    watchdogRestartStreak = 0
                    if (CarSession.mayAutoOpenAa(config.isReleased(), config.display.screen)) openAndroidAuto()
                } finally {
                    rebuildInFlight = false
                }
            }
        }, "AA-rebuild").start()
    }

    /** Level 2: the AA rebuild budget is used up; rebuild the whole car link. */
    private fun fullRebuild(reason: String) {
        if (rebuildInFlight) return
        rebuildInFlight = true
        config.logger.log("AA recovery: full car-link rebuild ($reason)")
        PerfStats.aaRecoveryActions++
        PerfStats.aaFullRebuilds++
        Threads.newThread({
            AaSessionProbe.stopActiveAndAwait(AA_PROBE_TEARDOWN_TIMEOUT_MS)
            config.main.post {
                try {
                    if (config.isReleased()) return@post
                    onFullRebuildRequested(reason)
                } finally {
                    rebuildInFlight = false
                }
            }
        }, "AA-full-rebuild").start()
    }

    /** Level 3: budgets exhausted -- stop auto retries and ask the driver to intervene. */
    private fun notifyRecovery(reason: String) {
        config.logger.log("AA recovery: manual intervention needed ($reason)")
        PerfStats.aaRecoveryActions++
        config.display.showStatus(CarScreen.NOT_RESPONDING)
        AndroidAutoServer.notifyNeedsTap(config.context, notResponding = true)
        startServerPoll(NOT_RESPONDING_RETRY_MS)
    }

    /** First CONFIG_CAPTURE of a session launches AA; later repeats must not re-open it. */
    fun autoLaunchOnce() {
        if (!autoLaunchedAa) {
            autoLaunchedAa = true
            openAndroidAuto()
        }
    }

    /**
     * Starts the real AA receiver (AaSessionProbe) and shows its decoded
     * video + live touch on the car's own screen, at whatever resolution
     * Settings > Video actually negotiates. Audio plays on the *phone's*
     * speaker -- CarbitLink's own wire protocol doesn't carry audio to
     * the car at all yet (not implemented anywhere, mirroring included),
     * so that's a separate, later piece of work.
     */
    fun openAndroidAuto() {
        if (!config.isReleased()) {
            if (AaSessionProbe.active != null) {
                showAaSurface()
                return
            }
            val claimed = synchronized(this) {
                if (openingAa) {
                    config.logger.log("openAndroidAuto: already opening -- ignoring concurrent call")
                    false
                } else {
                    openingAa = true
                    true
                }
            }
            if (claimed) {
                startOpeningAa()
            }
        }
    }

    private fun startOpeningAa() {
        config.display.showStatus(CarScreen.STARTING)
        config.logger.log("openAndroidAuto: checking 127.0.0.1:5277 before starting")
        Threads.newThread({
            // openingAa must clear on EVERY exit: an exception here used to leave
            // it true forever, so every later open was ignored and the car stayed
            // on STARTING with no session behind it.
            try {
                if (!AndroidAutoServer.isRunning()) {
                    config.logger.log("openAndroidAuto: server not listening -- waiting for the driver to start it")
                    config.main.post {
                        if (config.isReleased()) return@post
                        config.display.showStatus(CarScreen.WAITING)
                        AndroidAutoServer.notifyNeedsTap(config.context)
                        startServerPoll(CarSession.SERVER_POLL_MS)
                    }
                    return@newThread
                }
                // Gearhead tears down the previous session for ~2s after an exit; don't race it.
                Thread.sleep(AA_REOPEN_SETTLE_MS)
                if (!CarSession.mayAutoOpenAa(config.isReleased(), config.display.screen)) {
                    config.logger.log("openAndroidAuto: unplugged or closed while starting -- not opening")
                    return@newThread
                }
                config.logger.log("openAndroidAuto: starting AA session probe")
                val probe = AaSessionProbe(config.context, recoveryPolicy = recoveryPolicy)
                currentProbe = probe
                probe.onEstablished = { AndroidAutoServer.cancelNeedsTap(config.context) }
                probe.onGaveUp = { config.main.post { onAaNotResponding() } }
                probe.onRecoveryAction = { action -> handleRecoveryAction(action) }
                probe.onConnectionActiveChanged = { active -> onAaSessionActiveChanged?.invoke(active) }
                probe.start()
                config.main.post { if (!config.isReleased()) showAaSurface() }
            } finally {
                openingAa = false
            }
        }, "AA-server-check").start()
    }

    /** Server listening but every handshake failed: tell the driver, keep retrying. */
    private fun onAaNotResponding() {
        if (!CarSession.mayAutoOpenAa(config.isReleased(), config.display.screen)) return
        config.logger.log("AA handshake retries used up -- server not responding")
        config.display.showStatus(CarScreen.NOT_RESPONDING)
        AndroidAutoServer.notifyNeedsTap(config.context, notResponding = true)
        startServerPoll(NOT_RESPONDING_RETRY_MS)
    }

    /** While the car waits on the server, check it off the main thread and reopen Android Auto once it's up. */
    private fun startServerPoll(intervalMs: Long) {
        if (config.isReleased() || pollThread?.isAlive == true) return
        pollThread = Threads.newThread({
            try {
                while (true) {
                    Thread.sleep(intervalMs)
                    val screen = config.display.screen
                    val waiting = screen == CarScreen.WAITING || screen == CarScreen.NOT_RESPONDING
                    if (config.display.mode != CarDisplay.Mode.STATUS || !waiting) return@newThread
                    if (AndroidAutoServer.shouldAutoOpen(screen, AndroidAutoServer.isRunning())) {
                        config.main.post {
                            if (!config.isReleased() && config.display.mode == CarDisplay.Mode.STATUS &&
                                AndroidAutoServer.shouldAutoOpen(config.display.screen, true)
                            ) openAndroidAuto()
                        }
                        return@newThread
                    }
                }
            } catch (_: InterruptedException) {
            }
        }, "AA-server-poll", daemon = true).also { it.start() }
    }

    /**
     * Auto-recovery for a frozen (not disconnected) AA session: the TCP
     * socket can stay open with no data ever arriving again (head unit
     * reboot on the AA side, a wedged gearhead service, etc.) without
     * throwing anything AaSessionProbe's own reconnect logic would catch --
     * that logic only fires on an actual socket/TLS error. This pings a
     * session whose video went quiet and, if `aaStalled` says it's dead while
     * the car is actually showing the AA screen, tears down and restarts the
     * whole session instead of leaving a dead picture up indefinitely.
     */
    private val aaWatchdogTick = Runnable { watchdogTick() }

    private fun watchdogTick() {
        // One stats line per tick so a drive log shows the rate at every stage.
        val stats = config.frameStats()
        config.logger.log(
            "stats 5s: requests=${stats.requests - statsAt.first} sent=${stats.sent - statsAt.second} " +
                "encoded=${stats.encoded - statsAt.third} queued=${stats.queued} pending=${stats.pending} " +
                "| ${PerfStats.summary()}",
        )
        statsAt = Triple(stats.requests, stats.sent, stats.encoded)
        val probe = AaSessionProbe.active
        if (config.display.mode == CarDisplay.Mode.AA) {
            val now = System.currentTimeMillis()
            if (probe == null) {
                recoveryPolicy.recordUnhealthy(now)
            } else if (probe.isConnectionActive) {
                recoveryPolicy.recordHealthy(now, PerfStats.aaFps(), true, now - probe.lastMessageAt)
            } else {
                recoveryPolicy.recordUnhealthy(now)
            }
            if (probe == null) {
                // Session ended on its own (AA's Exit sends SHUTDOWN_REQUEST); don't leave a frozen frame up.
                config.logger.log("AA watchdog: session ended on its own -- showing Closed")
                watchdogRestartStreak = 0
                config.display.showStatus(CarScreen.CLOSED)
            } else if (!handleActiveProbe(probe)) {
                return
            }
        }
        config.main.postDelayed(aaWatchdogTick, AA_WATCHDOG_CHECK_MS)
    }


    /** @return true when the tick should fall through and reschedule itself. */
    private fun handleActiveProbe(probe: AaSessionProbe): Boolean {
        var reschedule = true
        val staleMs = System.currentTimeMillis() - probe.lastVideoFrameAt
        if (probe.isConnectionActive) inactiveSince = 0L
        if (probe.hasReceivedVideo && !probe.isConnectionActive) {
            // The probe owns reconnect backoff, but if it lasts this long the server is gone:
            // fall back to the Waiting flow instead of leaving the last frame frozen.
            val now = System.currentTimeMillis()
            if (inactiveSince == 0L) inactiveSince = now
            if (CarSession.lostServer(connectionActive = false, inactiveForMs = now - inactiveSince)) {
                config.logger.log("AA watchdog: no connection for ${now - inactiveSince}ms -- server lost")
                inactiveSince = 0L
                probe.stop()
                if (CarSession.mayAutoOpenAa(config.isReleased(), config.display.screen)) openAndroidAuto()
            } else {
                config.main.postDelayed(aaWatchdogTick, AA_WATCHDOG_CHECK_MS)
            }
            reschedule = false
        } else if (!probe.hasReceivedVideo) {
            val startupMs = staleMs
            if (startupMs > AA_WATCHDOG_STARTUP_MS) {
                // The server accepts but never answers ("goes deaf"); say so instead of a black screen.
                config.logger.log("AA watchdog: no video after ${startupMs}ms startup grace -- not responding")
                PerfStats.aaReconnects++
                probe.stop()
                onAaNotResponding()
            } else {
                config.main.postDelayed(aaWatchdogTick, AA_WATCHDOG_CHECK_MS)
            }
            reschedule = false
        } else {
            val stallThreshold =
                (AA_WATCHDOG_STALL_MS * (1 shl watchdogRestartStreak.coerceAtMost(MAX_RESTART_STREAK_SHIFT)))
                .coerceAtMost(AA_WATCHDOG_STALL_MAX_MS)
            // Read before the ping goes out: its answer counts on the next tick.
            val silentMs = System.currentTimeMillis() - probe.lastMessageAt
            if (staleMs >= AA_WATCHDOG_CHECK_MS) probe.ping()
            if (CarSession.aaStalled(silentMs, staleMs, stallThreshold)) {
                config.logger.log(
                    "AA watchdog: no video frame in ${staleMs}ms, " +
                        "silent for ${silentMs}ms (threshold ${stallThreshold}ms, " +
                        "streak $watchdogRestartStreak) -- restarting session",
                )
                PerfStats.aaReconnects++
                watchdogRestartStreak++
                probe.stop()
                if (CarSession.mayAutoOpenAa(config.isReleased(), config.display.screen)) openAndroidAuto()
            } else if (staleMs < AA_WATCHDOG_CHECK_MS) {
                // A frame actually arrived since the last tick -- the
                // session is genuinely healthy again, not just early
                // in its grace window. Reset the backoff.
                watchdogRestartStreak = 0
            }
        }
        return reschedule
    }


    /**
     * Video settings need a new AA session, but closing the socket makes
     * gearhead's single-use server deaf, so a silent restart would only fail.
     * Keep the live session and tell the driver to restart the server; the new
     * settings take effect on the next genuinely fresh session.
     */
    private fun onVideoSettingsChanged() {
        val probe = AaSessionProbe.active
        if (probe == null || !probe.isConnectionActive) return
        // The new resolution is not applied to the live session; the old one
        // stays negotiated until the driver restarts the head unit server, so
        // the notification below is the only signal.
        config.logger.log(
            "AA video settings changed -- live session kept, old resolution stays negotiated until AA server restart",
        )
        AndroidAutoServer.notifyNeedsTap(config.context, videoSettings = true)
    }

    private fun showAaSurface() {
        config.main.removeCallbacks(aaWatchdogTick)
        config.main.postDelayed(aaWatchdogTick, AA_WATCHDOG_CHECK_MS)
        // No mid-session resolution/DPI renegotiation exists in AA (confirmed,
        // see roadmap.md) -- the only way to apply a changed video setting is
        // a full reconnect, so arm the bus Settings signals through.
        AaReconnectBus.onVideoSettingsChanged = { onVideoSettingsChanged() }
        val aaConfig = AaServiceDiscovery.configFromSettings(config.context)
        aaResolution = aaConfig.resolution.width to aaConfig.resolution.height
        val fillMode = VideoSettings.aaFillMode(config.context)
        config.logger.log(
            "AA config: resolution=${aaConfig.resolution.width}x${aaConfig.resolution.height} " +
                "fps=${aaConfig.frameRate} density=${aaConfig.density} " +
                "widthMargin=${aaConfig.widthMargin} heightMargin=${aaConfig.heightMargin} " +
                "autoCrop=${VideoSettings.aaAutoCrop(config.context)} fillMode=$fillMode " +
                "carScreen=${CarScreenInfo.width}x${CarScreenInfo.height}",
        )
        // A restart dismisses the old presentation while staying in AA; only a real exit
        // (showStatus sets mode away from AA first) should stop the probe in onSurface(null).
        val myProbe = AaSessionProbe.active
        config.display.showAa(
            videoSize = aaConfig.resolution.width to aaConfig.resolution.height,
            margin = aaConfig.widthMargin to aaConfig.heightMargin,
            onSurface = { surface ->
                if (surface != null) {
                    // A new surface arriving means the keep-alive latch from a
                    // previous hideAaForCarMenu() has done its job; clearing it
                    // here (not at showAaSurface() entry) keeps a late-delivered
                    // stale release from stopping the session being kept.
                    keepAaOnSurfaceRelease = false
                    ensureDecoder(surface, myProbe)
                } else {
                    // End the session for real when leaving AA, not on a restart's teardown.
                    if (config.display.mode != CarDisplay.Mode.AA &&
                        AaSessionProbe.active === myProbe &&
                        !keepAaOnSurfaceRelease
                    ) {
                        myProbe?.stop()
                    }
                    aaDecoder?.stop()
                    aaDecoder = null
                }
            },
            onTouch = { pointers, actionIndex, action ->
                AaSessionProbe.active?.sendTouch(pointers, actionIndex, action)
            },
        )
    }

    /**
     * Starts the decoder that renders AA frames into the car presentation's
     * surface. Idempotent while a decoder is live, so the feed stays live
     * (including while the phone is locked) without rebuilding the
     * presentation or disturbing the AA session. A failed first start is not
     * retained: it leaves no decoder assigned, so the next surface or showAa
     * can retry instead of feeding frames into a dead codec.
     */
    private fun ensureDecoder(surface: Surface, probe: AaSessionProbe?) {
        if (aaDecoder != null) return
        val resolution = aaResolution
            ?: AaServiceDiscovery.configFromSettings(config.context).resolution.let { it.width to it.height }
        val (w, h) = resolution
        val dec = AaVideoDecoder(w, h)
        if (!dec.start(surface)) {
            dec.stop()
            return
        }
        aaDecoder = dec
        probe?.attachVideoSink { ts, nal -> aaDecoder?.feed(ts, nal) }
    }

    /**
     * There is deliberately no phone-lock feed freeze. The decoded AA feed
     * stays live and the private car display keeps the keyguard off the car
     * screen. Freezing would show a static last frame, which is wrong for
     * live navigation/maps. Screen events are still logged by the foreground
     * service for diagnostics, but they do not stop or restart the decoder.
     */
    private companion object {
        private const val AA_WATCHDOG_CHECK_MS = 5_000L
        private const val AA_WATCHDOG_STALL_MS = 10_000L
        private const val AA_WATCHDOG_STARTUP_MS = 60_000L
        private const val AA_WATCHDOG_STALL_MAX_MS = 60_000L
        private const val NOT_RESPONDING_RETRY_MS = 5_000L
        private const val AA_REOPEN_SETTLE_MS = 2_000L
        private const val AA_PROBE_TEARDOWN_TIMEOUT_MS = 5_000L
        private const val MAX_RESTART_STREAK_SHIFT = 3
    }
}
