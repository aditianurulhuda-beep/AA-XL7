package dev.caraalink.settings

import dev.caraalink.target.TargetDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TargetDestinationSettingsTest {

    @Test
    fun saveLoadAndClear() {
        val app = RuntimeEnvironment.getApplication()
        TargetDestinationSettings.clear(app)
        assertNull(TargetDestinationSettings.load(app))

        TargetDestinationSettings.save(app, TargetDestination("Monas", -6.1753924, 106.8271528))
        val loaded = TargetDestinationSettings.load(app)
        assertEquals("Monas", loaded?.name)
        assertEquals(-6.1753924, loaded!!.latitude, 0.0000001)
        assertEquals(106.8271528, loaded.longitude, 0.0000001)

        TargetDestinationSettings.clear(app)
        assertNull(TargetDestinationSettings.load(app))
    }

    @Test
    fun invalidCoordinatesAreIgnored() {
        val app = RuntimeEnvironment.getApplication()
        TargetDestinationSettings.clear(app)
        TargetDestinationSettings.save(app, TargetDestination("Bad", 95.0, 106.0))
        assertNull(TargetDestinationSettings.load(app))
    }
}
