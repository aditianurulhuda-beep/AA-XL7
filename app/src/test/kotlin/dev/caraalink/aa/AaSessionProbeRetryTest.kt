package dev.caraalink.aa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Retry-ladder tests for the recovery policy. The old behavior
 * (`RESET_AND_CONTINUE` immediately after an established session) is
 * intentionally gone: post-establish failures now back off and escalate.
 */
class AaSessionProbeRetryTest {

    private val t0 = 1_000_000L

    private fun failure(attempt: Int, postEstablish: Boolean, failure: ProbeFailure) =
        AttemptOutcome(attempt, false, postEstablish, failure, ProbeStage.CONNECT, 1_000L)

    @Test
    fun `post-establish failures never retry immediately`() {
        val policy = AaRecoveryPolicy(RecoveryConfig(maxPostEstablishFailures = 100))
        val first = policy.record(t0, failure(1, postEstablish = true, ProbeFailure.TRANSIENT_RESET))
        assertTrue(first is RecoveryAction.Retry)
        assertEquals(5_000L, (first as RecoveryAction.Retry).delayMs)
    }

    @Test
    fun `post-establish backoff grows with consecutive failures`() {
        val policy = AaRecoveryPolicy(RecoveryConfig(maxPostEstablishFailures = 100))
        val delays = buildList {
            var now = t0
            repeat(6) { index ->
                val action = policy.record(now, failure(index + 1, postEstablish = true, ProbeFailure.TRANSIENT_RESET))
                assertFalse("expected a retry, was $action", action is RecoveryAction.RebuildAa)
                add((action as RecoveryAction.Retry).delayMs)
                now += 1_000L
            }
        }
        assertEquals(listOf(5_000L, 10_000L, 20_000L, 40_000L, 60_000L, 60_000L), delays)
    }

    @Test
    fun `pre-establish retries use the configured initial delay`() {
        val policy = AaRecoveryPolicy(RecoveryConfig(maxPreEstablishFailures = 100))
        val first = policy.record(t0, failure(1, postEstablish = false, ProbeFailure.TRANSIENT_TIMEOUT))
        assertTrue(first is RecoveryAction.Retry)
        assertEquals(2_000L, (first as RecoveryAction.Retry).delayMs)
    }

    @Test
    fun `a successful session resets the backoff ladder`() {
        val policy = AaRecoveryPolicy(RecoveryConfig(maxPostEstablishFailures = 100))
        policy.record(t0, failure(1, postEstablish = true, ProbeFailure.TRANSIENT_RESET))
        policy.record(t0 + 1_000, AttemptOutcome(2, success = true, postEstablish = true, failure = ProbeFailure.NONE, stage = ProbeStage.OBSERVE, elapsedMs = 1_000L))
        val after = policy.record(t0 + 2_000, failure(3, postEstablish = true, ProbeFailure.TRANSIENT_RESET))
        assertEquals(5_000L, (after as RecoveryAction.Retry).delayMs)
    }
}