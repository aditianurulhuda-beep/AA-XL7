package dev.caraalink.aa

import java.io.EOFException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AaRecoveryPolicyTest {

    private val t0 = 1_000_000L

    private fun outcome(
        attempt: Int = 1,
        success: Boolean = false,
        postEstablish: Boolean = false,
        failure: ProbeFailure = ProbeFailure.TRANSIENT_EOF,
        stage: ProbeStage = ProbeStage.CONNECT,
        elapsedMs: Long = 1_000L,
    ) = AttemptOutcome(
        attempt = attempt,
        success = success,
        postEstablish = postEstablish,
        failure = failure,
        stage = stage,
        elapsedMs = elapsedMs,
    )

    private fun failure(
        attempt: Int,
        postEstablish: Boolean,
        failure: ProbeFailure,
        stage: ProbeStage = ProbeStage.CONNECT,
    ) = outcome(attempt, false, postEstablish, failure, stage)

    private fun assertRetry(action: RecoveryAction, minDelayMs: Long? = null) {
        assertTrue("expected Retry, was $action", action is RecoveryAction.Retry)
        minDelayMs?.let { assertEquals("retry delay", it, (action as RecoveryAction.Retry).delayMs) }
    }

    // --- classification -------------------------------------------------

    @Test
    fun `connect refused is a wedge`() {
        assertEquals(
            ProbeFailure.WEDGE_REFUSED,
            classifyProbeFailure(ConnectException("Connection refused"), ProbeStage.CONNECT),
        )
    }

    @Test
    fun `tcp connect timeout is transient because the server may still be starting`() {
        assertEquals(
            ProbeFailure.TRANSIENT_TIMEOUT,
            classifyProbeFailure(SocketTimeoutException("connect timed out"), ProbeStage.CONNECT),
        )
    }

    @Test
    fun `read or tls timeout after tcp is a wedge`() {
        assertEquals(
            ProbeFailure.WEDGE_TIMEOUT,
            classifyProbeFailure(SocketTimeoutException("read timed out"), ProbeStage.VERSION),
        )
        assertEquals(
            ProbeFailure.WEDGE_TIMEOUT,
            classifyProbeFailure(SocketTimeoutException("tls read timed out"), ProbeStage.TLS),
        )
    }

    @Test
    fun `connection reset and eof are transient`() {
        assertEquals(
            ProbeFailure.TRANSIENT_RESET,
            classifyProbeFailure(SocketException("Connection reset"), ProbeStage.OBSERVE),
        )
        assertEquals(ProbeFailure.TRANSIENT_EOF, classifyProbeFailure(EOFException(""), ProbeStage.OBSERVE))
    }

    @Test
    fun `ssl timeout is a wedge and other ssl errors are a protocol wedge`() {
        assertEquals(
            ProbeFailure.WEDGE_TIMEOUT,
            classifyProbeFailure(SSLException("handshake timeout"), ProbeStage.TLS),
        )
        assertEquals(
            ProbeFailure.WEDGE_PROTOCOL,
            classifyProbeFailure(SSLException("bad certificate"), ProbeStage.TLS),
        )
    }

    @Test
    fun `unknown failures stay unknown and are not wedges`() {
        val failure = classifyProbeFailure(RuntimeException("boom"), ProbeStage.TLS)
        assertEquals(ProbeFailure.UNKNOWN, failure)
        assertFalse(failure.isWedge)
    }

    // --- wedge / flapping thresholds -------------------------------------

    @Test
    fun `three refusals in thirty seconds rebuild the AA session`() {
        val policy = AaRecoveryPolicy()
        policy.record(t0, failure(1, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
        assertRetry(policy.record(t0 + 5_000, failure(2, postEstablish = true, ProbeFailure.WEDGE_REFUSED)))
        assertTrue(
            policy.record(t0 + 10_000, failure(3, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
            is RecoveryAction.RebuildAa,
        )
    }

    @Test
    fun `refusals outside the wedge window do not escalate`() {
        // Keep the post-establish flapping budget out of the way so this
        // tests the 30s wedge window in isolation.
        val policy = AaRecoveryPolicy(RecoveryConfig(maxPostEstablishFailures = 100))
        policy.record(t0, failure(1, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
        policy.record(t0 + 1_000, failure(2, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
        // Only the new refusal is inside the 30s window.
        assertRetry(
            policy.record(
                t0 + 31_000,
                failure(3, postEstablish = true, ProbeFailure.WEDGE_REFUSED),
            ),
        )
    }

    @Test
    fun `three post-establish failures in three minutes rebuild even without a wedge`() {
        val policy = AaRecoveryPolicy()
        policy.record(t0, failure(1, postEstablish = true, ProbeFailure.TRANSIENT_EOF, ProbeStage.OBSERVE))
        assertRetry(
            policy.record(
                t0 + 10_000,
                failure(2, postEstablish = true, ProbeFailure.TRANSIENT_EOF, ProbeStage.OBSERVE),
            ),
        )
        assertTrue(
            policy.record(
                t0 + 20_000,
                failure(3, postEstablish = true, ProbeFailure.TRANSIENT_EOF, ProbeStage.OBSERVE),
            ) is RecoveryAction.RebuildAa,
        )
    }

    @Test
    fun `post-establish backoff grows and caps`() {
        val policy = AaRecoveryPolicy(
            RecoveryConfig(maxPostEstablishFailures = 100, wedgeConnectFailures = 100),
        )
        val delays = generateSequence(0) { it + 1 }
            .map { index ->
                val action = policy.record(
                    t0 + index * 100_000,
                    failure(index + 1, postEstablish = true, ProbeFailure.TRANSIENT_EOF, ProbeStage.OBSERVE),
                )
                (action as RecoveryAction.Retry).delayMs
            }
            .take(6)
            .toList()
        assertEquals(
            listOf(5_000L, 10_000L, 20_000L, 40_000L, 60_000L, 60_000L),
            delays,
        )
    }

    @Test
    fun `backoff schedule starts at the configured initial delay`() {
        val policy = AaRecoveryPolicy()
        assertEquals(2_000L, policy.backoffDelayMs(0))
        assertEquals(5_000L, policy.backoffDelayMs(1))
        assertEquals(60_000L, policy.backoffDelayMs(99))
    }

    // --- pre-establish grace / budget --------------------------------------

    @Test
    fun `pre-establish failures retry until the grace elapses then rebuild`() {
        val policy = AaRecoveryPolicy(
            RecoveryConfig(preEstablishGraceMs = 10_000L, maxPreEstablishFailures = 100),
        )
        assertRetry(policy.record(t0, failure(1, false, ProbeFailure.TRANSIENT_TIMEOUT)))
        assertRetry(policy.record(t0 + 5_000, failure(2, false, ProbeFailure.TRANSIENT_TIMEOUT)))
        assertTrue(
            policy.record(t0 + 10_000, failure(3, false, ProbeFailure.TRANSIENT_TIMEOUT))
            is RecoveryAction.RebuildAa,
        )
    }

    @Test
    fun `pre-establish attempt budget rebuilds before the grace`() {
        val policy = AaRecoveryPolicy(
            RecoveryConfig(preEstablishGraceMs = 1_000_000L, maxPreEstablishFailures = 3),
        )
        assertRetry(policy.record(t0, failure(1, false, ProbeFailure.TRANSIENT_TIMEOUT)))
        assertRetry(policy.record(t0 + 1_000, failure(2, false, ProbeFailure.TRANSIENT_TIMEOUT)))
        assertTrue(
            policy.record(t0 + 2_000, failure(3, false, ProbeFailure.TRANSIENT_TIMEOUT))
            is RecoveryAction.RebuildAa,
        )
    }

    // --- rebuild / full rebuild budgets, cooldown ---------------------------

    @Test
    fun `cooldown retries instead of an immediate second AA rebuild`() {
        val policy = AaRecoveryPolicy(
            RecoveryConfig(maxAaRebuilds = 2, maxPostEstablishFailures = 100),
        )
        policy.record(t0, failure(1, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
        policy.record(t0 + 1_000, failure(2, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
        assertTrue(
            policy.record(t0 + 2_000, failure(3, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
            is RecoveryAction.RebuildAa,
        )
        // One second after the rebuild: the wedge is still real, but the 30s
        // cooldown applies and there is AA rebuild budget left.
        assertRetry(
            policy.record(t0 + 3_000, failure(4, postEstablish = true, ProbeFailure.WEDGE_REFUSED)),
            minDelayMs = 29_000L,
        )
    }

    @Test
    fun `second escalation inside the AA rebuild window is a full rebuild`() {
        val policy = AaRecoveryPolicy(RecoveryConfig(maxAaRebuilds = 1))
        policy.record(t0, failure(1, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
        policy.record(t0 + 1_000, failure(2, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
        assertTrue(
            policy.record(t0 + 2_000, failure(3, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
            is RecoveryAction.RebuildAa,
        )
        // Past the 30s cooldown, the next wedge escalates to a full car-link
        // rebuild because the AA rebuild budget for the 5min window is used.
        assertTrue(
            policy.record(t0 + 32_000, failure(4, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
            is RecoveryAction.FullRebuild,
        )
    }

    @Test
    fun `full rebuild budget exhaustion notifies the user`() {
        val policy = AaRecoveryPolicy(
            RecoveryConfig(maxAaRebuilds = 1, maxFullRebuilds = 2, wedgeConnectFailures = 1),
        )
        fun wedge(attempt: Int, now: Long): RecoveryAction =
            policy.record(now, failure(attempt, postEstablish = true, ProbeFailure.WEDGE_REFUSED))

        assertTrue(wedge(1, t0) is RecoveryAction.RebuildAa)
        assertTrue(wedge(2, t0 + 31_000) is RecoveryAction.FullRebuild)
        assertTrue(wedge(3, t0 + 62_000) is RecoveryAction.FullRebuild)
        assertTrue(wedge(4, t0 + 93_000) is RecoveryAction.NotifyUser)
    }

    @Test
    fun `incident replay rebuilds AA then escalates to a full rebuild`() {
        val policy = AaRecoveryPolicy(RecoveryConfig(maxAaRebuilds = 1))
        var now = t0
        val actions = mutableListOf<RecoveryAction>()
        // 05:19:20-05:19:30: six ECONNREFUSED ~150ms apart after an established session.
        repeat(6) { index ->
            now += 150L
            actions.add(
                policy.record(
                    now,
                    failure(index + 1, postEstablish = true, ProbeFailure.WEDGE_REFUSED),
                ),
            )
        }
        assertTrue(actions[2] is RecoveryAction.RebuildAa)
        // The AA rebuild budget for the 5min window is used, so the next
        // escalation is a full car-link rebuild (the manual 05:20:08 action).
        assertTrue(actions[3] is RecoveryAction.FullRebuild)
    }

    // --- healthy / success resets ------------------------------------------

    @Test
    fun `a successful handshake clears the failure windows`() {
        val policy = AaRecoveryPolicy()
        policy.record(t0, failure(1, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
        policy.record(t0 + 1_000, failure(2, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
        policy.record(t0 + 2_000, outcome(3, success = true, postEstablish = true))
        assertRetry(
            policy.record(t0 + 3_000, failure(4, postEstablish = true, ProbeFailure.WEDGE_REFUSED)),
        )
    }

    @Test
    fun `sixty seconds of healthy video clears escalation counters`() {
        val policy = AaRecoveryPolicy()
        policy.record(t0, failure(1, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
        policy.record(t0 + 1_000, failure(2, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
        assertTrue(
            policy.record(t0 + 2_000, failure(3, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
            is RecoveryAction.RebuildAa,
        )
        // Start the healthy clock early, then let it run for the full minute.
        policy.recordHealthy(t0 + 1_000, fps = 30f, active = true, silentMs = 1_000)
        policy.recordHealthy(t0 + 62_000, fps = 30f, active = true, silentMs = 1_000)
        // After a genuinely healthy minute, one wedge is a retry, not a rebuild.
        assertRetry(
            policy.record(t0 + 63_000, failure(4, postEstablish = true, ProbeFailure.WEDGE_REFUSED)),
        )
    }

    @Test
    fun `a still screen that answers pings counts as healthy`() {
        val policy = AaRecoveryPolicy()
        policy.record(t0, failure(1, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
        policy.recordHealthy(t0 + 62_000, fps = 0f, active = true, silentMs = 1_000)
        policy.recordHealthy(t0 + 124_000, fps = 0f, active = true, silentMs = 3_000)
        // The healthy timer reached 60s with a quiet but alive session.
        assertRetry(
            policy.record(t0 + 125_000, failure(2, postEstablish = true, ProbeFailure.WEDGE_REFUSED)),
        )
    }

    @Test
    fun `healthy requires an active connection`() {
        val policy = AaRecoveryPolicy()
        policy.record(t0, failure(1, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
        policy.recordHealthy(t0 + 62_000, fps = 30f, active = false, silentMs = 0)
        assertRetry(
            policy.record(t0 + 63_000, failure(2, postEstablish = true, ProbeFailure.WEDGE_REFUSED)),
        )
    }

    // --- user stop / snapshot ----------------------------------------------

    @Test
    fun `user stop prevents auto recovery`() {
        val policy = AaRecoveryPolicy()
        policy.markStopped("user stop")
        assertTrue(
            policy.record(t0, failure(1, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
            is RecoveryAction.Stop,
        )
    }

    @Test
    fun `snapshot reports counters and the last action`() {
        val policy = AaRecoveryPolicy()
        policy.record(t0, failure(1, postEstablish = true, ProbeFailure.WEDGE_REFUSED))
        val snapshot = policy.snapshot(t0 + 1_000)
        assertTrue(snapshot.everEstablished)
        assertEquals(1, snapshot.postEstablishFailures)
        assertEquals(1, snapshot.wedgeFailures)
        assertFalse(snapshot.stopped)
        assertTrue(snapshot.lastAction.contains("retry"))
    }
}