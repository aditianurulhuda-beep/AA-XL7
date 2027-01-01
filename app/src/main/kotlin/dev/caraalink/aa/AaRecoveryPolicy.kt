package dev.caraalink.aa

import java.io.EOFException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException

/**
 * Stage of one AA probe attempt where the last I/O call happened. Used to
 * classify a timeout: before TCP is a slow server, after TCP is a wedged one.
 */
enum class ProbeStage { CONNECT, VERSION, TLS, OBSERVE }

/**
 * Why an attempt failed. The split matters for recovery: a refused/wedged
 * endpoint must not be retried in a tight loop, while a clean EOF/reset after
 * a live session is normal and only needs backoff.
 */
enum class ProbeFailure {
    NONE,
    TRANSIENT_TIMEOUT,
    TRANSIENT_EOF,
    TRANSIENT_RESET,
    TRANSIENT_INCOMPLETE,
    WEDGE_REFUSED,
    WEDGE_TIMEOUT,
    WEDGE_PROTOCOL,
    UNKNOWN,
    ;

    val isWedge: Boolean
        get() = this == WEDGE_REFUSED || this == WEDGE_TIMEOUT || this == WEDGE_PROTOCOL
}

/**
 * Classifies a probe exception from the stage it happened in. Pure so the
 * recovery policy can be unit tested without an Android device.
 *
 * `ConnectException` must be checked before `SocketException` (it subclasses
 * it); a TCP connect timeout is treated as transient because the head-unit
 * server can still be starting, while a read/TLS timeout after TCP means the
 * accepted socket is gone.
 */
fun classifyProbeFailure(t: Throwable?, stage: ProbeStage): ProbeFailure = when {
    t == null -> ProbeFailure.NONE
    t is ConnectException || t is NoRouteToHostException -> ProbeFailure.WEDGE_REFUSED
    t is SocketTimeoutException -> if (stage == ProbeStage.CONNECT) {
        ProbeFailure.TRANSIENT_TIMEOUT
    } else {
        ProbeFailure.WEDGE_TIMEOUT
    }
    t is SSLException -> if (t.message?.contains("timeout", ignoreCase = true) == true) {
        ProbeFailure.WEDGE_TIMEOUT
    } else {
        ProbeFailure.WEDGE_PROTOCOL
    }
    t is EOFException -> ProbeFailure.TRANSIENT_EOF
    t is SocketException -> if (t.message?.contains("reset", ignoreCase = true) == true) {
        ProbeFailure.TRANSIENT_RESET
    } else {
        ProbeFailure.TRANSIENT_EOF
    }
    else -> ProbeFailure.UNKNOWN
}

/** Result of one probe attempt, produced by [AaSessionProbe] and consumed by the policy. */
data class AttemptOutcome(
    val attempt: Int,
    /** TLS established and the control channel completed service discovery. */
    val success: Boolean,
    /** A session was already up before this attempt (not the first one). */
    val postEstablish: Boolean,
    val failure: ProbeFailure,
    val stage: ProbeStage,
    val elapsedMs: Long,
)

sealed interface RecoveryAction {
    /** Keep retrying with the existing loop. */
    data object Continue : RecoveryAction

    /** Wait [delayMs] before the next attempt. */
    data class Retry(val delayMs: Long, val reason: String) : RecoveryAction

    /** Stop this probe and rebuild the AA session on the current car link. */
    data class RebuildAa(val reason: String) : RecoveryAction

    /** Rebuild the whole car link (new wireless session or new cable session). */
    data class FullRebuild(val reason: String) : RecoveryAction

    /** Stop auto retries and ask the driver to intervene. */
    data class NotifyUser(val reason: String) : RecoveryAction

    /** Stop for good (only after an explicit user stop). */
    data class Stop(val reason: String) : RecoveryAction
}

/**
 * Tuning for [AaRecoveryPolicy]. Defaults are the starting point from the
 * 2026-12-30 incident; the controller passes cable/wireless-specific grace.
 *
 * All windows are inclusive of an event at `nowMs` (`now - event <= window`).
 */
data class RecoveryConfig(
    val preEstablishGraceMs: Long = DEFAULT_PRE_ESTABLISH_GRACE_MS,
    val wedgeConnectFailures: Int = DEFAULT_WEDGE_CONNECT_FAILURES,
    val wedgeWindowMs: Long = DEFAULT_WEDGE_WINDOW_MS,
    val maxPostEstablishFailures: Int = DEFAULT_MAX_POST_ESTABLISH_FAILURES,
    val restartWindowMs: Long = DEFAULT_RESTART_WINDOW_MS,
    val maxPreEstablishFailures: Int = DEFAULT_MAX_PRE_ESTABLISH_FAILURES,
    val minCooldownMs: Long = DEFAULT_MIN_COOLDOWN_MS,
    val maxAaRebuilds: Int = DEFAULT_MAX_AA_REBUILDS,
    val rebuildWindowMs: Long = DEFAULT_REBUILD_WINDOW_MS,
    val maxFullRebuilds: Int = DEFAULT_MAX_FULL_REBUILDS,
    val fullRebuildWindowMs: Long = DEFAULT_FULL_REBUILD_WINDOW_MS,
    val backoffScheduleMs: List<Long> = DEFAULT_BACKOFF_SCHEDULE_MS,
    val backoffCapMs: Long = DEFAULT_BACKOFF_CAP_MS,
    val initialRetryDelayMs: Long = DEFAULT_INITIAL_RETRY_DELAY_MS,
    val healthyResetMs: Long = DEFAULT_HEALTHY_RESET_MS,
    val healthyMinFps: Float = DEFAULT_HEALTHY_MIN_FPS,
    val healthyMaxSilentMs: Long = DEFAULT_HEALTHY_MAX_SILENT_MS,
) {
    companion object {
        const val DEFAULT_PRE_ESTABLISH_GRACE_MS = 45_000L
        const val DEFAULT_WEDGE_CONNECT_FAILURES = 3
        const val DEFAULT_WEDGE_WINDOW_MS = 30_000L
        const val DEFAULT_MAX_POST_ESTABLISH_FAILURES = 3
        const val DEFAULT_RESTART_WINDOW_MS = 180_000L
        const val DEFAULT_MAX_PRE_ESTABLISH_FAILURES = 8
        const val DEFAULT_MIN_COOLDOWN_MS = 30_000L
        const val DEFAULT_MAX_AA_REBUILDS = 1
        const val DEFAULT_REBUILD_WINDOW_MS = 300_000L
        const val DEFAULT_MAX_FULL_REBUILDS = 3
        const val DEFAULT_FULL_REBUILD_WINDOW_MS = 1_200_000L
        val DEFAULT_BACKOFF_SCHEDULE_MS = listOf(5_000L, 10_000L, 20_000L, 40_000L, 60_000L)
        const val DEFAULT_BACKOFF_CAP_MS = 60_000L
        const val DEFAULT_INITIAL_RETRY_DELAY_MS = 2_000L
        const val DEFAULT_HEALTHY_RESET_MS = 60_000L
        const val DEFAULT_HEALTHY_MIN_FPS = 15f
        const val DEFAULT_HEALTHY_MAX_SILENT_MS = 5_000L
    }
}

/**
 * Pure recovery state machine for the AA probe.
 *
 * The controller owns one instance per car session and passes it to every
 * probe, so counters survive probe restarts but reset with the car session
 * (or explicitly on a head-unit restart / user stop).
 *
 * Decisions are deterministic functions of (events, nowMs); no clocks, no
 * Android imports, no I/O. The probe turns an action into a sleep or a
 * callback; the controller turns it into a rebuild.
 */
class AaRecoveryPolicy(private val config: RecoveryConfig = RecoveryConfig()) {

    private val wedgeTimes = mutableListOf<Long>()
    private val preEstablishFailures = mutableListOf<Long>()
    private val postEstablishFailures = mutableListOf<Long>()
    private val rebuildTimes = mutableListOf<Long>()
    private val fullRebuildTimes = mutableListOf<Long>()

    /** Set when any session was up since this policy was created/reset. */
    var everEstablished: Boolean = false
        private set

    /** Last action returned, for log/metrics snapshots. */
    var lastAction: RecoveryAction = RecoveryAction.Continue
        private set

    private var healthySince = 0L
    private var lastRebuildAt: Long? = null
    private var lastFullRebuildAt: Long? = null
    private var stopped = false
    private var stopReason = ""
    private var lastFailure = ProbeFailure.NONE
    /** Consecutive failures since the last success; drives the backoff ladder. */
    private var consecutiveFailures = 0

    /** True after the policy has seen a successful handshake (or a rebuild). */
    fun hasEstablished(): Boolean = everEstablished

    /**
     * Records one attempt. A success clears the failure windows; a failure
     * updates the relevant window and returns the next action.
     */
    fun record(nowMs: Long, outcome: AttemptOutcome): RecoveryAction {
        prune(nowMs)
        if (outcome.success) {
            everEstablished = true
            consecutiveFailures = 0
            preEstablishFailures.clear()
            postEstablishFailures.clear()
            wedgeTimes.clear()
            lastAction = RecoveryAction.Continue
            return lastAction
        }
        consecutiveFailures++
        if (outcome.postEstablish) {
            everEstablished = true
            postEstablishFailures.add(nowMs)
        } else {
            preEstablishFailures.add(nowMs)
        }
        if (outcome.failure.isWedge) wedgeTimes.add(nowMs)
        lastFailure = outcome.failure
        return decide(nowMs)
    }

    /**
     * Feeds the watchdog's health signal. A session that is active and either
     * producing frames or answering pings for [RecoveryConfig.healthyResetMs]
     * clears all escalation counters, so a genuinely good link is not held
     * hostage to an earlier wedge.
     */
    fun recordHealthy(nowMs: Long, fps: Float, active: Boolean, silentMs: Long) {
        if (!everEstablished || !isHealthy(fps, active, silentMs)) {
            healthySince = 0L
            return
        }
        if (healthySince == 0L) healthySince = nowMs
        if (nowMs - healthySince < config.healthyResetMs) return
        preEstablishFailures.clear()
        postEstablishFailures.clear()
        wedgeTimes.clear()
        rebuildTimes.clear()
        fullRebuildTimes.clear()
        lastRebuildAt = null
        lastFullRebuildAt = null
        healthySince = nowMs
    }

    /** Clears the healthy timer when the session is gone. */
    fun recordUnhealthy(nowMs: Long) {
        prune(nowMs)
        healthySince = 0L
    }

    private fun isHealthy(fps: Float, active: Boolean, silentMs: Long): Boolean =
        active && (fps >= config.healthyMinFps || silentMs <= config.healthyMaxSilentMs)

    /** Explicit user stop: no auto rebuild, no auto retry. */
    fun markStopped(reason: String = "user stop") {
        stopped = true
        stopReason = reason
    }

    /** Clears all counters for a new car session / deliberate head-unit restart. */
    fun reset() {
        wedgeTimes.clear()
        preEstablishFailures.clear()
        postEstablishFailures.clear()
        rebuildTimes.clear()
        fullRebuildTimes.clear()
        everEstablished = false
        consecutiveFailures = 0
        healthySince = 0L
        lastRebuildAt = null
        lastFullRebuildAt = null
        stopReason = ""
        lastAction = RecoveryAction.Continue
        stopped = false
    }

    /** Snapshot for logs/metrics; windows are counted at [nowMs]. */
    fun snapshot(nowMs: Long): Snapshot {
        prune(nowMs)
        return Snapshot(
            everEstablished = everEstablished,
            preEstablishFailures = preEstablishFailures.size,
            postEstablishFailures = postEstablishFailures.size,
            wedgeFailures = countInWindow(wedgeTimes, nowMs, config.wedgeWindowMs),
            aaRebuilds = countInWindow(rebuildTimes, nowMs, config.rebuildWindowMs),
            fullRebuilds = countInWindow(fullRebuildTimes, nowMs, config.fullRebuildWindowMs),
            stopped = stopped,
            lastAction = lastAction.describe(),
        )
    }

    data class Snapshot(
        val everEstablished: Boolean,
        val preEstablishFailures: Int,
        val postEstablishFailures: Int,
        val wedgeFailures: Int,
        val aaRebuilds: Int,
        val fullRebuilds: Int,
        val stopped: Boolean,
        val lastAction: String,
    )

    private fun decide(nowMs: Long): RecoveryAction {
        val action = if (stopped) {
            RecoveryAction.Stop(stopReason)
        } else {
            val wedgeCount = countInWindow(wedgeTimes, nowMs, config.wedgeWindowMs)
            if (wedgeCount >= config.wedgeConnectFailures) {
                escalate(nowMs, "wedge: $wedgeCount/$config.wedgeWindowMs ms (${lastFailure.describe()})")
            } else if (everEstablished) {
                val flapping = countInWindow(postEstablishFailures, nowMs, config.restartWindowMs)
                if (flapping >= config.maxPostEstablishFailures) {
                    escalate(nowMs, "no recovery: $flapping/${config.restartWindowMs} ms post-establish failures")
                } else {
                    retry(consecutiveFailures, "post-establish retry")
                }
            } else {
                val first = preEstablishFailures.firstOrNull() ?: nowMs
                val elapsed = nowMs - first
                val count = preEstablishFailures.size
                if (count >= config.maxPreEstablishFailures || elapsed >= config.preEstablishGraceMs) {
                    escalate(nowMs, "no handshake: $count attempts, ${elapsed} ms")
                } else {
                    retry((consecutiveFailures - 1).coerceAtLeast(0), "pre-establish retry")
                }
            }
        }
        return action
    }

    private fun retry(failureCount: Int, reason: String): RecoveryAction {
        val action = RecoveryAction.Retry(backoffDelayMs(failureCount), reason)
        lastAction = action
        return action
    }

    private fun escalate(nowMs: Long, reason: String): RecoveryAction {
        everEstablished = true
        val action = if (countInWindow(fullRebuildTimes, nowMs, config.fullRebuildWindowMs) >= config.maxFullRebuilds) {
            RecoveryAction.NotifyUser("$reason; full rebuild budget exhausted")
        } else if (countInWindow(rebuildTimes, nowMs, config.rebuildWindowMs) >= config.maxAaRebuilds) {
            if (inCooldown(nowMs, lastFullRebuildAt)) {
                RecoveryAction.Retry(cooldownRemaining(nowMs), "cooldown before full rebuild")
            } else {
                fullRebuildTimes.add(nowMs)
                lastFullRebuildAt = nowMs
                RecoveryAction.FullRebuild(reason)
            }
        } else if (inCooldown(nowMs, lastRebuildAt)) {
            RecoveryAction.Retry(cooldownRemaining(nowMs), "cooldown before AA rebuild")
        } else {
            rebuildTimes.add(nowMs)
            lastRebuildAt = nowMs
            RecoveryAction.RebuildAa(reason)
        }
        // Every path records the chosen action, so logs/metrics reflect the
        // decision even when no state mutation happened on this call.
        lastAction = action
        return action
    }

    /** 5, 10, 20, 40, 60 s for the first five consecutive failures, capped. */
    fun backoffDelayMs(failureCount: Int): Long {
        if (failureCount <= 0) return config.initialRetryDelayMs
        val index = (failureCount - 1).coerceIn(0, config.backoffScheduleMs.lastIndex)
        return config.backoffScheduleMs[index].coerceAtMost(config.backoffCapMs)
    }

    private fun cooldownRemaining(nowMs: Long): Long =
        lastRebuildAt?.let { (config.minCooldownMs - (nowMs - it)).coerceAtLeast(0L) } ?: 0L

    private fun inCooldown(nowMs: Long, lastAt: Long?): Boolean =
        lastAt != null && nowMs - lastAt < config.minCooldownMs

    private fun prune(nowMs: Long) {
        wedgeTimes.removeAll { nowMs - it > config.wedgeWindowMs }
        postEstablishFailures.removeAll { nowMs - it > config.restartWindowMs }
        rebuildTimes.removeAll { nowMs - it > config.rebuildWindowMs }
        fullRebuildTimes.removeAll { nowMs - it > config.fullRebuildWindowMs }
        // Pre-establish failures are bounded by the attempt budget/grace, but
        // keep the list small if a caller configures a very large budget.
        if (preEstablishFailures.size > PRE_ESTABLISH_HARD_CAP) {
            val cutoff = nowMs - config.preEstablishGraceMs
            preEstablishFailures.removeAll { it < cutoff }
        }
    }

    private fun countInWindow(times: List<Long>, nowMs: Long, windowMs: Long): Int =
        times.count { nowMs - it <= windowMs }

    private fun ProbeFailure.describe(): String = name

    companion object {
        private const val PRE_ESTABLISH_HARD_CAP = 64
    }
}

internal fun RecoveryAction.describe(): String = when (this) {
    RecoveryAction.Continue -> "continue"
    is RecoveryAction.Retry -> "retry in ${delayMs} ms: $reason"
    is RecoveryAction.RebuildAa -> "rebuild AA: $reason"
    is RecoveryAction.FullRebuild -> "full rebuild: $reason"
    is RecoveryAction.NotifyUser -> "notify user: $reason"
    is RecoveryAction.Stop -> "stop: $reason"
}
