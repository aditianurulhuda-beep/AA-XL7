package dev.caraalink.sensor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class CompassHeadingTest {

    @Test
    fun flatPhoneUsesScreenTopAsHeading() {
        assertEquals(0f, headingFromRotationMatrix(matrix(yawDeg = 0f, pitchDeg = 0f)), 0.01f)
        assertEquals(90f, headingFromRotationMatrix(matrix(yawDeg = 90f, pitchDeg = 0f)), 0.01f)
        assertEquals(180f, headingFromRotationMatrix(matrix(yawDeg = 180f, pitchDeg = 0f)), 0.01f)
        assertEquals(270f, headingFromRotationMatrix(matrix(yawDeg = 270f, pitchDeg = 0f)), 0.01f)
    }

    @Test
    fun headingStaysConstantWhileHolderTilts() {
        for (pitch in listOf(0f, 30f, 60f, 75f, 90f, 105f, 120f)) {
            assertEquals(
                "pitch=$pitch",
                45f,
                headingFromRotationMatrix(matrix(yawDeg = 45f, pitchDeg = pitch)),
                0.01f,
            )
        }
    }

    @Test
    fun uprightPhoneIsNotSingular() {
        // Phone tegak menghadap pengendara (punggung layar ke depan).
        assertEquals(0f, headingFromRotationMatrix(matrix(yawDeg = 0f, pitchDeg = 90f)), 0.01f)
        assertEquals(135f, headingFromRotationMatrix(matrix(yawDeg = 135f, pitchDeg = 90f)), 0.01f)
    }

    @Test
    fun uprightPhoneKeepsHeadingUsable() {
        assertTrue(hasUsableHeading(matrix(yawDeg = 30f, pitchDeg = 90f)))
        assertTrue(hasUsableHeading(matrix(yawDeg = 30f, pitchDeg = 0f)))
        assertTrue(hasUsableHeading(matrix(yawDeg = 30f, pitchDeg = 90f, rollDeg = 60f)))
    }

    @Test
    fun phoneRolledOntoItsSideIsNotUsable() {
        // Pitch 90° lalu roll 90° membuat sumbu X perangkat vertikal.
        assertFalse(hasUsableHeading(matrix(yawDeg = 30f, pitchDeg = 90f, rollDeg = 90f)))
    }

    /**
     * Rotation matrix 4x4 `getRotationMatrix` untuk ponsel dengan yaw [yawDeg]
     * (searah jarum jam dari Utara), pitch [pitchDeg] dari rebah (0° = layar
     * menghadap atas) menuju tegak (90° = layar vertikal), lalu roll [rollDeg]
     * pada sumbu normal layar.
     */
    private fun matrix(yawDeg: Float, pitchDeg: Float, rollDeg: Float = 0f): FloatArray {
        val yaw = Math.toRadians(yawDeg.toDouble())
        val pitch = Math.toRadians(pitchDeg.toDouble())
        val roll = Math.toRadians(rollDeg.toDouble())
        val cy = cos(yaw)
        val sy = sin(yaw)
        val cp = cos(pitch)
        val sp = sin(pitch)
        val cr = cos(roll)
        val sr = sin(roll)

        // Sumbu perangkat (kanan X, atas Y, normal layar Z) dalam koordinat dunia
        // (Timur, Utara, Atas), sebelum roll.
        val x0 = doubleArrayOf(cy, -sy, 0.0)
        val y0 = doubleArrayOf(sy * cp, cy * cp, sp)
        val z = doubleArrayOf(-sy * sp, -cy * sp, cp)

        // Roll memutar X dan Y pada sumbu Z perangkat.
        val x = DoubleArray(3) { x0[it] * cr + y0[it] * sr }
        val y = DoubleArray(3) { -x0[it] * sr + y0[it] * cr }

        // Baris rotation matrix = sumbu dunia dinyatakan dalam koordinat perangkat.
        return floatArrayOf(
            x[0].toFloat(), y[0].toFloat(), z[0].toFloat(), 0f,
            x[1].toFloat(), y[1].toFloat(), z[1].toFloat(), 0f,
            x[2].toFloat(), y[2].toFloat(), z[2].toFloat(), 0f,
            0f, 0f, 0f, 1f,
        )
    }
}
