package dev.caraalink.video

import android.app.Presentation
import android.content.Context
import android.view.Display
import android.view.WindowManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PresentationKeyguardTest {

    @Test
    fun showAboveKeyguardAddsShowWhenLockedOnly() {
        val presentation = Presentation(RuntimeEnvironment.application, defaultDisplay())
        presentation.showAboveKeyguard()
        val flags = presentation.window?.attributes?.flags ?: 0
        assertTrue("FLAG_SHOW_WHEN_LOCKED should be set", flags and WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED != 0)
        assertEquals(
            "FLAG_DISMISS_KEYGUARD must not be set: it can unlock the phone from the car screen",
            0,
            flags and WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD,
        )
    }

    @Test
    fun carDisplayFlagsIncludePublic() {
        val flags = CarDisplay.VIRTUAL_DISPLAY_FLAGS
        assertTrue("FLAG_PUBLIC should be set", flags and android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC != 0)
        assertTrue("FLAG_PRESENTATION should be set", flags and android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION != 0)
        assertTrue("FLAG_OWN_CONTENT_ONLY should be set", flags and android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY != 0)
        assertEquals(0, flags and android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR)
    }

    private fun defaultDisplay(): Display {
        val wm = RuntimeEnvironment.application.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return wm.defaultDisplay
    }
}
