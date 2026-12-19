package dev.caraalink.video

import android.hardware.display.DisplayManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CarDisplayFlagsTest {

    @Test
    fun carDisplayIsPublicPresentationForBackgroundVisibility() {
        val flags = CarDisplay.VIRTUAL_DISPLAY_FLAGS
        // Public presentation display: PUBLIC flag so the Presentation can be
        // shown while the app is in the background and no Activity task is
        // focused (e.g. widget-only connect, foreground-service-owned virtual
        // display). Without PUBLIC the display is private and the car screen
        // stays black for AA video.
        assertTrue(flags and DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC != 0)
        assertTrue(flags and DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION != 0)
        assertTrue(flags and DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY != 0)
        assertEquals(0, flags and DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR)
    }
}
