package dev.caraalink.settings

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PreferenceExtensionsTest {

    @Test
    fun prefsIsReadable() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = prefs(context)
        // Just ensure readable.
        assertTrue(prefs.all != null)
    }

    @Test
    fun editExtensionPersistsValue() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = prefs(context)
        prefs.edit { putBoolean("flag", true) }
        assertTrue(prefs.getBoolean("flag", false))
    }
}