package dev.caraalink.sensor

import android.view.Surface
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class CompassSensorTest {

    @Test
    fun rotationVectorPathUpdatesHeadingInPortrait() {
        val sensor = CompassSensor(RuntimeEnvironment.getApplication())
        sensor.applyOrientation(floatArrayOf(0f, 0f, -0.7071f, 0.7071f), Surface.ROTATION_0)
        assertEquals(90f, sensor.heading.value, 0.5f)
    }

    @Test
    fun rotationVectorPathUpdatesHeadingInLandscape() {
        val sensor = CompassSensor(RuntimeEnvironment.getApplication())
        val portrait = floatArrayOf(0f, 0f, -0.7071f, 0.7071f)
        val rotated = quaternionMultiply(portrait, floatArrayOf(0f, 0f, 0.7071f, 0.7071f))
        sensor.applyOrientation(rotated, Surface.ROTATION_90)
        assertEquals(90f, sensor.heading.value, 0.5f)
    }

    private fun quaternionMultiply(a: FloatArray, b: FloatArray): FloatArray {
        val ax = a[0]; val ay = a[1]; val az = a[2]; val aw = a[3]
        val bx = b[0]; val by = b[1]; val bz = b[2]; val bw = b[3]
        return floatArrayOf(
            aw * bx + ax * bw + ay * bz - az * by,
            aw * by - ax * bz + ay * bw + az * bx,
            aw * bz + ax * by - ay * bx + az * bw,
            aw * bw - ax * bx - ay * by - az * bz,
        )
    }
}
