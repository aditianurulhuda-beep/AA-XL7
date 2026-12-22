package dev.caraalink.sensor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM tests for great-circle Qibla bearing, distance and needle geometry. */
class QiblaTest {

    private companion object {
        const val BEARING_DELTA = 0.05f
        const val DISTANCE_DELTA = 0.5
    }

    @Test
    fun bearingMatchesGreatCircleReferenceForIndonesianCities() {
        assertEquals(295.15f, qiblaBearingDegrees(-6.2088, 106.8456), BEARING_DELTA) // Jakarta
        assertEquals(294.03f, qiblaBearingDegrees(-7.2575, 112.7521), BEARING_DELTA) // Surabaya
        assertEquals(292.77f, qiblaBearingDegrees(3.5952, 98.6722), BEARING_DELTA) // Medan
        assertEquals(291.34f, qiblaBearingDegrees(-2.5337, 140.7181), BEARING_DELTA) // Jayapura
    }

    @Test
    fun bearingWorksAcrossHemispheresAndDateLine() {
        assertEquals(118.99f, qiblaBearingDegrees(51.5074, -0.1278), BEARING_DELTA) // London
        assertEquals(58.48f, qiblaBearingDegrees(40.7128, -74.0060), BEARING_DELTA) // New York
        for (lat in listOf(-85.0, -45.0, 0.0, 45.0, 85.0)) {
            for (lon in listOf(-180.0, -90.0, 0.0, 90.0, 180.0)) {
                val bearing = qiblaBearingDegrees(lat, lon)
                assertTrue("bearing=$bearing at ($lat,$lon)", bearing >= 0f && bearing < 360f)
            }
        }
    }

    @Test
    fun distanceMatchesHaversineReference() {
        assertEquals(7920.14, qiblaDistanceKm(-6.2088, 106.8456), DISTANCE_DELTA) // Jakarta
        assertEquals(4793.78, qiblaDistanceKm(51.5074, -0.1278), DISTANCE_DELTA) // London
        assertEquals(0.0, qiblaDistanceKm(KAABA_LATITUDE, KAABA_LONGITUDE), DISTANCE_DELTA)
    }

    @Test
    fun pointerAngleIsRelativeToHeadingAndWraps() {
        assertEquals(0f, qiblaPointerDegrees(295f, 295f), 0.01f)
        assertEquals(20f, qiblaPointerDegrees(350f, 10f), 0.01f)
        assertEquals(340f, qiblaPointerDegrees(10f, 350f), 0.01f)
        assertEquals(180f, qiblaPointerDegrees(0f, 180f), 0.01f)
    }

    @Test
    fun trueHeadingAddsDeclinationAndWraps() {
        assertEquals(3f, trueHeadingDegrees(0f, 3f), 0.01f)
        assertEquals(353f, trueHeadingDegrees(350f, 3f), 0.01f)
        assertEquals(1f, trueHeadingDegrees(359f, 2f), 0.01f)
        assertEquals(358f, trueHeadingDegrees(1f, -3f), 0.01f)
    }

    @Test
    fun alignmentUsesShortestArcAndTolerance() {
        assertEquals(20f, qiblaAlignmentDeltaDegrees(350f, 10f), 0.01f)
        assertEquals(20f, qiblaAlignmentDeltaDegrees(10f, 350f), 0.01f)
        assertTrue(isQiblaAligned(359f, 4f))
        assertTrue(isQiblaAligned(295f, 300f))
        assertFalse(isQiblaAligned(295f, 301f))
        assertTrue(isQiblaAligned(350f, 10f, toleranceDegrees = 20f))
    }
}
