package dev.caraalink.link.qd

import org.junit.Assert.assertEquals
import org.junit.Test

class QdPhoneSizesTest {
    @Test
    fun aspectAndEvenRounding() {
        val s = qdPhoneSizes(1920, 1080, 1280, 720)
        assertEquals(1920, s.long)
        assertEquals(1080, s.short)
        // car wider than phone aspect -> mirror height = carH, width even
        assertEquals(1280, s.mirrorWidth)
        assertEquals(720, s.mirrorHeight)
    }

    @Test
    fun evenIntRoundsUpOdd() {
        assertEquals(4, evenInt(3))
        assertEquals(4, evenInt(4))
    }
}
