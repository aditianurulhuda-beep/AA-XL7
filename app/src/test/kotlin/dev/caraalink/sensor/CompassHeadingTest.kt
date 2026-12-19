package dev.caraalink.sensor

import org.junit.Assert.assertEquals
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

    /**
     * Rotation matrix 4x4 `getRotationMatrix` untuk ponsel dengan yaw [yawDeg]
     * (searah jarum jam dari Utara) dan pitch [pitchDeg] dari rebah (0° = layar
     * menghadap atas) menuju tegak (90° = layar vertikal).
     */
    private fun matrix(yawDeg: Float, pitchDeg: Float): FloatArray {
        val yaw = Math.toRadians(yawDeg.toDouble())
        val pitch = Math.toRadians(pitchDeg.toDouble())
        val cy = cos(yaw)
        val sy = sin(yaw)
        val cp = cos(pitch)
        val sp = sin(pitch)

        // Sumbu perangkat (kanan X, atas Y, normal layar Z) dalam koordinat dunia
        // (Timur, Utara, Atas).
        val x = doubleArrayOf(cy, -sy, 0.0)
        val y = doubleArrayOf(sy * cp, cy * cp, sp)
        val z = doubleArrayOf(-sy * sp, -cy * sp, cp)

        // Baris rotation matrix = sumbu dunia dinyatakan dalam koordinat perangkat.
        return floatArrayOf(
            x[0].toFloat(), y[0].toFloat(), z[0].toFloat(), 0f,
            x[1].toFloat(), y[1].toFloat(), z[1].toFloat(), 0f,
            x[2].toFloat(), y[2].toFloat(), z[2].toFloat(), 0f,
            0f, 0f, 0f, 1f,
        )
    }
}
