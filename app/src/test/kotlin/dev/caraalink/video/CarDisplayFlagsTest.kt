package dev.caraalink.video

import android.hardware.display.DisplayManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CarDisplayFlagsTest {

    @Test
    fun carDisplayIsPrivateLikeUpstream() {
        val flags = CarDisplay.VIRTUAL_DISPLAY_FLAGS
        // Private virtual display, exactly upstream (createVirtualDisplay(..., 0)).
        // No PUBLIC, so the keyguard has no window on the car display. The
        // tradeoff is that the presentation may not be visible while the app
        // has no focused task (widget/background), which is out of scope here.
        assertEquals(0, flags)
        assertEquals(0, flags and DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC)
        assertEquals(0, flags and DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION)
        assertEquals(0, flags and DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY)
        assertEquals(0, flags and DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR)
    }
}
