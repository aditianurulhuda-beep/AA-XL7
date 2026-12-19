package dev.caraalink.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoConstantsTest {

    @Test
    fun baseValuesArePositive() {
        assertTrue(VideoConstants.BASE_WIDTH > 0f)
        assertTrue(VideoConstants.REFERENCE_DPI > 0)
    }

    @Test
    fun dpiRangeIsValid() {
        assertTrue(VideoConstants.DPI_MIN < VideoConstants.DPI_MAX)
    }

    @Test
    fun defaultsAreReasonable() {
        assertEquals(30, VideoConstants.DEFAULT_FRAME_RATE)
        assertEquals(6000, VideoConstants.DEFAULT_BITRATE_KBPS)
        assertEquals(160, VideoConstants.DEFAULT_MANUAL_DPI)
    }
}