package dev.caraalink.sensor

import android.view.Surface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class GyroSensorTest {

    @Test
    fun zeroThenSmallRotationProducesTilt() {
        val sensor = GyroSensor(RuntimeEnvironment.getApplication())
        // Baseline at identity orientation.
        sensor.zero()
        sensor.applyOrientation(floatArrayOf(0f, 0f, 0f, 1f), Surface.ROTATION_0)
        assertTrue(kotlin.math.abs(sensor.tiltLr.value) < 0.5f)
        assertTrue(kotlin.math.abs(sensor.tiltFb.value) < 0.5f)

        // Small rotation around X axis should move pitch.
        sensor.applyOrientation(floatArrayOf(0.1f, 0f, 0f, 0.995f), Surface.ROTATION_0)
        assertTrue(kotlin.math.abs(sensor.tiltFb.value) > 0.5f)
        assertTrue(kotlin.math.abs(sensor.tiltLr.value) < 0.5f)
    }

    @Test
    fun yAxisRotationMovesLeftRightTilt() {
        val sensor = GyroSensor(RuntimeEnvironment.getApplication())
        sensor.zero()
        sensor.applyOrientation(floatArrayOf(0f, 0f, 0f, 1f), Surface.ROTATION_0)

        sensor.applyOrientation(floatArrayOf(0f, 0.1f, 0f, 0.995f), Surface.ROTATION_0)
        assertTrue(kotlin.math.abs(sensor.tiltLr.value) > 0.5f)
        assertTrue(kotlin.math.abs(sensor.tiltFb.value) < 0.5f)
    }

    @Test
    fun leftRightTiltIsConsistentBeforeAndAfterZero() {
        val context = RuntimeEnvironment.getApplication()
        val upright = floatArrayOf(0.70710678f, 0f, 0f, 0.70710678f)
        val uprightLean = floatArrayOf(0.704416f, -0.0616284f, 0.0616284f, 0.704416f)

        val beforeZero = GyroSensor(context)
        beforeZero.applyOrientation(upright, Surface.ROTATION_0)
        assertTrue(kotlin.math.abs(beforeZero.tiltLr.value) < 0.5f)
        assertTrue(kotlin.math.abs(beforeZero.tiltFb.value) < 0.5f)
        beforeZero.applyOrientation(uprightLean, Surface.ROTATION_0)
        val beforeLr = beforeZero.tiltLr.value
        assertTrue(kotlin.math.abs(beforeLr) > 5f)
        assertTrue(kotlin.math.abs(beforeZero.tiltFb.value) < 1f)

        val afterZero = GyroSensor(context)
        afterZero.zero()
        afterZero.applyOrientation(upright, Surface.ROTATION_0)
        afterZero.applyOrientation(uprightLean, Surface.ROTATION_0)
        assertTrue(kotlin.math.abs(afterZero.tiltLr.value) > 5f)
        assertEquals(beforeLr, afterZero.tiltLr.value, 0.5f)
        assertTrue(kotlin.math.abs(afterZero.tiltFb.value) < 1f)
    }

    @Test
    fun pitchIsConsistentBeforeAndAfterZero() {
        val context = RuntimeEnvironment.getApplication()
        val upright = floatArrayOf(0.70710678f, 0f, 0f, 0.70710678f)
        val uprightPitch = floatArrayOf(0.7660444f, 0f, 0f, 0.6427876f)

        val beforeZero = GyroSensor(context)
        beforeZero.applyOrientation(upright, Surface.ROTATION_0)
        beforeZero.applyOrientation(uprightPitch, Surface.ROTATION_0)
        val beforeFb = beforeZero.tiltFb.value
        assertTrue(kotlin.math.abs(beforeFb) > 5f)
        assertTrue(kotlin.math.abs(beforeZero.tiltLr.value) < 1f)

        val afterZero = GyroSensor(context)
        afterZero.zero()
        afterZero.applyOrientation(upright, Surface.ROTATION_0)
        afterZero.applyOrientation(uprightPitch, Surface.ROTATION_0)
        assertTrue(kotlin.math.abs(afterZero.tiltFb.value) > 5f)
        assertEquals(beforeFb, afterZero.tiltFb.value, 0.5f)
        assertTrue(kotlin.math.abs(afterZero.tiltLr.value) < 1f)
    }

    @Test
    fun purePitchAfterZeroDoesNotProduceRollRegardlessOfMountYaw() {
        val baselines = listOf(
            quaternionMultiply(rotationZ(90f), rotationX(90f)),
            quaternionMultiply(rotationZ(35f), rotationX(70f)),
        )
        for (baseline in baselines) {
            val sensor = GyroSensor(RuntimeEnvironment.getApplication())
            sensor.zero()
            sensor.applyOrientation(baseline, Surface.ROTATION_0)
            assertEquals(0f, sensor.tiltLr.value, 0.01f)
            assertEquals(0f, sensor.tiltFb.value, 0.01f)

            // Condongkan ponsel maju-mundur murni sekitar sumbu X lokal, tanpa roll.
            for (pitchDeg in listOf(10f, 25f, -20f)) {
                val current = quaternionMultiply(baseline, rotationX(pitchDeg))
                sensor.applyOrientation(current, Surface.ROTATION_0)
                assertEquals("pitch=$pitchDeg roll harus 0", 0f, sensor.tiltLr.value, 0.01f)
                assertTrue("pitch=$pitchDeg harus menggerakkan tiltFb", kotlin.math.abs(sensor.tiltFb.value) > 5f)
            }
        }
    }

    @Test
    fun purePitchKeepsRollZeroWithMountedSideLean() {
        val sensor = GyroSensor(RuntimeEnvironment.getApplication())
        // Holder terpasang miring 20° ke samping; zero di posisi ini.
        val baseline = quaternionMultiply(rotationX(90f), rotationZ(-20f))
        sensor.zero()
        sensor.applyOrientation(baseline, Surface.ROTATION_0)
        assertEquals(0f, sensor.tiltLr.value, 0.01f)
        assertEquals(0f, sensor.tiltFb.value, 0.01f)

        for (pitchDeg in listOf(30f, -30f)) {
            val current = quaternionMultiply(baseline, rotationX(pitchDeg))
            sensor.applyOrientation(current, Surface.ROTATION_0)
            assertEquals("pitch=$pitchDeg roll harus tetap 0", 0f, sensor.tiltLr.value, 0.5f)
            assertTrue(kotlin.math.abs(sensor.tiltFb.value) > 25f)
        }
    }

    @Test
    fun screenTiltedUpTowardsSkyMovesHorizonToGround() {
        val sensor = GyroSensor(RuntimeEnvironment.getApplication())
        val upright = rotationX(90f)
        sensor.zero()
        sensor.applyOrientation(upright, Surface.ROTATION_0)
        assertEquals(0f, sensor.tiltFb.value, 0.01f)

        // Layar makin menghadap ke atas (mobil turunan) -> pitch negatif (ground).
        val tiltedUp = quaternionMultiply(upright, rotationX(-15f))
        sensor.applyOrientation(tiltedUp, Surface.ROTATION_0)
        assertEquals(-15f, sensor.tiltFb.value, 0.1f)
        assertEquals(0f, sensor.tiltLr.value, 0.01f)

        // Layar makin menghadap ke bawah (mobil tanjakan) -> pitch positif (sky).
        val tiltedDown = quaternionMultiply(upright, rotationX(15f))
        sensor.applyOrientation(tiltedDown, Surface.ROTATION_0)
        assertEquals(15f, sensor.tiltFb.value, 0.1f)
        assertEquals(0f, sensor.tiltLr.value, 0.01f)
    }

    @Test
    fun leftRightTiltSignMatchesTiltDirection() {
        val sensor = GyroSensor(RuntimeEnvironment.getApplication())
        val upright = rotationX(90f)
        sensor.zero()
        sensor.applyOrientation(upright, Surface.ROTATION_0)

        // Miring ke kanan -> roll positif.
        val tiltedRight = quaternionMultiply(upright, rotationZ(-15f))
        sensor.applyOrientation(tiltedRight, Surface.ROTATION_0)
        assertEquals(15f, sensor.tiltLr.value, 0.1f)
        assertEquals(0f, sensor.tiltFb.value, 0.01f)

        // Miring ke kiri -> roll negatif.
        val tiltedLeft = quaternionMultiply(upright, rotationZ(15f))
        sensor.applyOrientation(tiltedLeft, Surface.ROTATION_0)
        assertEquals(-15f, sensor.tiltLr.value, 0.1f)
        assertEquals(0f, sensor.tiltFb.value, 0.01f)
    }

    @Test
    fun landscapeTiltMatchesPortraitForBothRotations() {
        val context = RuntimeEnvironment.getApplication()
        val upright = rotationX(90f)
        data class LandscapeCase(
            val rotation: Int,
            val base: FloatArray,
            val pitchRotation: FloatArray,
        )
        val cases = listOf(
            // Ponsel diputar 90° berlawanan arah jarum jam: sumbu X layar = -sumbu Y perangkat.
            LandscapeCase(
                rotation = Surface.ROTATION_90,
                base = quaternionMultiply(upright, rotationZ(90f)),
                pitchRotation = rotationY(15f),
            ),
            // Ponsel diputar 90° searah jarum jam: sumbu X layar = sumbu Y perangkat.
            LandscapeCase(
                rotation = Surface.ROTATION_270,
                base = quaternionMultiply(upright, rotationZ(-90f)),
                pitchRotation = rotationY(-15f),
            ),
        )

        for (case in cases) {
            val sensor = GyroSensor(context)
            sensor.zero()
            sensor.applyOrientation(case.base, case.rotation)
            assertEquals("rotation=${case.rotation} baseline roll", 0f, sensor.tiltLr.value, 0.01f)
            assertEquals("rotation=${case.rotation} baseline pitch", 0f, sensor.tiltFb.value, 0.01f)

            // Miring ke kanan relatif terhadap layar landscape -> roll positif.
            sensor.applyOrientation(quaternionMultiply(case.base, rotationZ(-15f)), case.rotation)
            assertEquals("rotation=${case.rotation} roll kanan", 15f, sensor.tiltLr.value, 0.1f)
            assertEquals("rotation=${case.rotation} roll kanan pitch", 0f, sensor.tiltFb.value, 0.01f)

            // Layar menghadap atas (turunan) -> pitch negatif, tanpa roll.
            sensor.applyOrientation(quaternionMultiply(case.base, case.pitchRotation), case.rotation)
            assertEquals("rotation=${case.rotation} pitch roll", 0f, sensor.tiltLr.value, 0.01f)
            assertEquals("rotation=${case.rotation} pitch negatif", -15f, sensor.tiltFb.value, 0.1f)
        }
    }

    @Test
    fun rotatingFromPortraitToLandscapeKeepsZeroBaseline() {
        val sensor = GyroSensor(RuntimeEnvironment.getApplication())
        val upright = rotationX(90f)
        sensor.zero()
        sensor.applyOrientation(upright, Surface.ROTATION_0)

        // Ponsel diputar 90° ke landscape sambil tetap tegak; zero tidak berubah.
        val landscape = quaternionMultiply(upright, rotationZ(90f))
        sensor.applyOrientation(landscape, Surface.ROTATION_90)
        assertEquals(0f, sensor.tiltLr.value, 0.01f)
        assertEquals(0f, sensor.tiltFb.value, 0.01f)
    }

    private fun rotationX(degrees: Float): FloatArray {
        val rad = Math.toRadians(degrees.toDouble())
        val s = kotlin.math.sin(rad / 2).toFloat()
        return floatArrayOf(s, 0f, 0f, kotlin.math.cos(rad / 2).toFloat())
    }

    private fun rotationY(degrees: Float): FloatArray {
        val rad = Math.toRadians(degrees.toDouble())
        val s = kotlin.math.sin(rad / 2).toFloat()
        return floatArrayOf(0f, s, 0f, kotlin.math.cos(rad / 2).toFloat())
    }

    private fun rotationZ(degrees: Float): FloatArray {
        val rad = Math.toRadians(degrees.toDouble())
        val s = kotlin.math.sin(rad / 2).toFloat()
        return floatArrayOf(0f, 0f, s, kotlin.math.cos(rad / 2).toFloat())
    }

    private fun quaternionMultiply(a: FloatArray, b: FloatArray): FloatArray {
        val ax = a[0]
        val ay = a[1]
        val az = a[2]
        val aw = a[3]
        val bx = b[0]
        val by = b[1]
        val bz = b[2]
        val bw = b[3]
        return floatArrayOf(
            aw * bx + ax * bw + ay * bz - az * by,
            aw * by - ax * bz + ay * bw + az * bx,
            aw * bz + ax * by - ay * bx + az * bw,
            aw * bw - ax * bx - ay * by - az * bz,
        )
    }
}
