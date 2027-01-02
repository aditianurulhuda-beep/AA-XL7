package dev.caraalink.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM tests for the speedometer scale and the debug mock curve. */
class SpeedometerMathTest {

    private companion object {
        const val DELTA = 0.001f
        const val SAMPLES = 100
    }

    @Test
    fun sweepIs270AndMaxMapsTo360() {
        assertEquals(270f, SPEEDOMETER_SWEEP_DEGREES, DELTA)
        assertEquals(360f, speedArcAngleDeg(SPEEDOMETER_MAX_KMH), DELTA)
    }

    @Test
    fun arcAngleMapsScaleEndpoints() {
        assertEquals(SPEEDOMETER_START_ANGLE, speedArcAngleDeg(0f), DELTA)
        assertEquals(
            SPEEDOMETER_START_ANGLE + SPEEDOMETER_SWEEP_DEGREES,
            speedArcAngleDeg(SPEEDOMETER_MAX_KMH),
            DELTA,
        )
        assertEquals(
            SPEEDOMETER_START_ANGLE + SPEEDOMETER_SWEEP_DEGREES / 2f,
            speedArcAngleDeg(SPEEDOMETER_MAX_KMH / 2f),
            DELTA,
        )
    }

    @Test
    fun arcFractionMapsTheScaleLinearly() {
        assertEquals(0f, speedArcFraction(0f), DELTA)
        assertEquals(0.5f, speedArcFraction(SPEEDOMETER_MAX_KMH / 2f), DELTA)
        assertEquals(1f, speedArcFraction(SPEEDOMETER_MAX_KMH), DELTA)
    }

    @Test
    fun arcFractionClampsOutOfRangeReadings() {
        assertEquals(0f, speedArcFraction(-20f), DELTA)
        assertEquals(1f, speedArcFraction(SPEEDOMETER_MAX_KMH * 2f), DELTA)
    }

    @Test
    fun bandBoundariesAreLowAmberRed() {
        assertEquals(SpeedBand.LOW, speedBand(0f))
        assertEquals(SpeedBand.LOW, speedBand(38.9f))
        assertEquals(SpeedBand.AMBER, speedBand(SPEEDOMETER_LOW_BAND_KMH))
        assertEquals(SpeedBand.AMBER, speedBand(59.9f))
        assertEquals(SpeedBand.AMBER, speedBand(60f))
        assertEquals(SpeedBand.AMBER, speedBand(99.9f))
        assertEquals(SpeedBand.RED, speedBand(SPEEDOMETER_AMBER_THRESHOLD_KMH))
        assertEquals(SpeedBand.RED, speedBand(240f))
    }

    @Test
    fun mockCycleStartsAtZeroAndPeaksHalfway() {
        assertEquals(0f, mockSpeedAt(0L), DELTA)
        assertEquals(MOCK_MAX_SPEED_KMH, mockSpeedAt(MOCK_CYCLE_DURATION_MS / 2), DELTA)
    }

    @Test
    fun mockCycleReturnsToZeroAndRepeats() {
        assertEquals(0f, mockSpeedAt(MOCK_CYCLE_DURATION_MS), DELTA)
        assertEquals(0f, mockSpeedAt(MOCK_CYCLE_DURATION_MS * 3), DELTA)
        assertEquals(
            mockSpeedAt(MOCK_CYCLE_DURATION_MS / 4),
            mockSpeedAt(MOCK_CYCLE_DURATION_MS + MOCK_CYCLE_DURATION_MS / 4),
            DELTA,
        )
    }

    @Test
    fun mockCycleStaysWithinTheVisibleRange() {
        val stepMs = MOCK_CYCLE_DURATION_MS / SAMPLES
        var elapsedMs = 0L
        while (elapsedMs <= MOCK_CYCLE_DURATION_MS) {
            val speed = mockSpeedAt(elapsedMs)
            assertTrue("speed $speed out of range at $elapsedMs", speed >= 0f && speed <= MOCK_MAX_SPEED_KMH)
            elapsedMs += stepMs
        }
    }
}
