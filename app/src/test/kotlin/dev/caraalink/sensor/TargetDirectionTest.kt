package dev.caraalink.sensor

import org.junit.Assert.assertEquals
import org.junit.Test

class TargetDirectionTest {

    @Test
    fun bearingMatchesCardinalDirections() {
        assertEquals(0f, initialBearingDegrees(0.0, 0.0, 1.0, 0.0), 0.1f)
        assertEquals(90f, initialBearingDegrees(0.0, 0.0, 0.0, 1.0), 0.1f)
        assertEquals(180f, initialBearingDegrees(0.0, 0.0, -1.0, 0.0), 0.1f)
        assertEquals(270f, initialBearingDegrees(0.0, 0.0, 0.0, -1.0), 0.1f)
    }

    @Test
    fun bearingAndDistanceMatchQiblaReference() {
        assertEquals(
            295.15f,
            initialBearingDegrees(-6.2088, 106.8456, KAABA_LATITUDE, KAABA_LONGITUDE),
            0.05f,
        )
        assertEquals(
            7920.14,
            greatCircleDistanceKm(-6.2088, 106.8456, KAABA_LATITUDE, KAABA_LONGITUDE),
            0.5,
        )
    }

    @Test
    fun deviationIsSignedAndWrapsAcrossNorth() {
        assertEquals(20f, targetDeviationDegrees(350f, 10f), 0.01f)
        assertEquals(-20f, targetDeviationDegrees(10f, 350f), 0.01f)
        assertEquals(0f, targetDeviationDegrees(295f, 295f), 0.01f)
        assertEquals(180f, targetDeviationDegrees(0f, 180f), 0.01f)
    }
}
