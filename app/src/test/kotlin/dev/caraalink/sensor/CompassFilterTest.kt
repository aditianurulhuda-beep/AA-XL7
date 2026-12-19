package dev.caraalink.sensor

import org.junit.Assert.assertEquals
import org.junit.Test

class CompassFilterTest {

    @Test
    fun smoothingMovesPartwayTowardNewHeading() {
        val filter = CompassFilter(smoothingFactor = 0.2f, deadbandDegrees = 0f)
        assertEquals(0f, filter.update(0f), 0.01f)
        assertEquals(20f, filter.update(100f), 0.01f)
        assertEquals(36f, filter.update(100f), 0.01f)
    }

    @Test
    fun smallChangesInsideDeadbandDoNotMoveDisplayedHeading() {
        val filter = CompassFilter(smoothingFactor = 1f, deadbandDegrees = 2f)
        assertEquals(0f, filter.update(0f), 0.01f)
        assertEquals(0f, filter.update(1f), 0.01f)
        assertEquals(0f, filter.update(1.9f), 0.01f)
        assertEquals(2f, filter.update(2f), 0.01f)
        // After moving to 2, a 1 degree change back is still within the deadband.
        assertEquals(2f, filter.update(1f), 0.01f)
        assertEquals(0f, filter.update(0f), 0.01f)
    }

    @Test
    fun smoothingTakesShortestPathAcrossZero() {
        val filter = CompassFilter(smoothingFactor = 0.5f, deadbandDegrees = 0f)
        assertEquals(350f, filter.update(350f), 0.01f)
        // 350 -> 10 is +20 across north, not -340.
        assertEquals(0f, filter.update(10f), 0.01f)
    }

    @Test
    fun deadbandHandlesWrapAroundAtZero() {
        val filter = CompassFilter(smoothingFactor = 1f, deadbandDegrees = 2f)
        assertEquals(355f, filter.update(355f), 0.01f)
        // +1 across north (355 -> 356) is inside the deadband.
        assertEquals(355f, filter.update(356f), 0.01f)
        // +5 across north (355 -> 4) crosses the deadband and wraps to 4.
        assertEquals(4f, filter.update(4f), 0.01f)
    }

    @Test
    fun normalizeAndShortestDeltaHandleWrap() {
        assertEquals(0f, CompassFilter.normalize(360f), 0.01f)
        assertEquals(350f, CompassFilter.normalize(-10f), 0.01f)
        assertEquals(20f, CompassFilter.shortestDelta(350f, 10f), 0.01f)
        assertEquals(-20f, CompassFilter.shortestDelta(10f, 350f), 0.01f)
    }

    @Test
    fun nonFiniteInputKeepsLastDisplayedHeading() {
        val filter = CompassFilter(smoothingFactor = 1f, deadbandDegrees = 0f)
        assertEquals(45f, filter.update(45f), 0.01f)
        assertEquals(45f, filter.update(Float.NaN), 0.01f)
    }
}
