package dev.caraalink.ui

import dev.aditixl7.R
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeRingPureTest {

    @Test
    fun formatElapsedFormatsMinutesAndSeconds() {
        assertEquals("0:00", formatElapsed(0))
        assertEquals("0:05", formatElapsed(5))
        assertEquals("1:00", formatElapsed(60))
        assertEquals("2:03", formatElapsed(123))
    }

    @Test
    fun searchStageResEarly() {
        assertEquals(R.string.home_search_car_hint, searchStageRes(0))
        assertEquals(R.string.home_search_car_hint, searchStageRes(14))
    }

    @Test
    fun searchStageResMid() {
        assertEquals(R.string.home_search_stage_mid, searchStageRes(15))
        assertEquals(R.string.home_search_stage_mid, searchStageRes(44))
    }

    @Test
    fun searchStageResLate() {
        assertEquals(R.string.home_search_stage_late, searchStageRes(45))
        assertEquals(R.string.home_search_stage_late, searchStageRes(100))
    }
}