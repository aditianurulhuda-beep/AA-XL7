package dev.caraalink.aa

import org.junit.Assert.assertEquals
import org.junit.Test

class AaSessionProbeRetryTest {
    @Test
    fun stopsWhenNotRunning() {
        assertEquals(
            AaSessionProbe.Companion.RetryAction.STOP,
            AaSessionProbe.retryActionAfterAttempt(
                running = false,
                everEstablished = false,
                elapsedMs = 0,
                giveUpAfterMs = 25_000,
            ),
        )
    }

    @Test
    fun resetsAndContinuesAfterEstablishedSession() {
        assertEquals(
            AaSessionProbe.Companion.RetryAction.RESET_AND_CONTINUE,
            AaSessionProbe.retryActionAfterAttempt(
                running = true,
                everEstablished = true,
                elapsedMs = 100_000,
                giveUpAfterMs = 25_000,
            ),
        )
    }

    @Test
    fun givesUpAfterHandshakeTimeoutBeforeFirstSession() {
        assertEquals(
            AaSessionProbe.Companion.RetryAction.GIVE_UP,
            AaSessionProbe.retryActionAfterAttempt(
                running = true,
                everEstablished = false,
                elapsedMs = 25_000,
                giveUpAfterMs = 25_000,
            ),
        )
    }

    @Test
    fun sleepsBetweenAttemptsBeforeTimeout() {
        assertEquals(
            AaSessionProbe.Companion.RetryAction.SLEEP,
            AaSessionProbe.retryActionAfterAttempt(
                running = true,
                everEstablished = false,
                elapsedMs = 1_000,
                giveUpAfterMs = 25_000,
            ),
        )
    }
}
