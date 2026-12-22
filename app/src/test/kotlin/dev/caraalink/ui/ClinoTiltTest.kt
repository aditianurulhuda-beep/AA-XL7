package dev.caraalink.ui

import org.junit.Assert.assertEquals
import org.junit.Test

import org.junit.Assert.assertTrue

class ClinoTiltTest {

    @Test
    fun smallLeftRightTiltMovesHorizon() {
        assertEquals(2.5f, clinoHorizonRollDegrees(2.5f), 0.001f)
        assertEquals(-4f, clinoHorizonRollDegrees(-4f), 0.001f)
    }

    @Test
    fun tiltIsClampedAndNonFiniteIsZero() {
        assertEquals(45f, clinoHorizonRollDegrees(80f), 0.001f)
        assertEquals(-45f, clinoHorizonRollDegrees(-80f), 0.001f)
        assertEquals(0f, clinoHorizonRollDegrees(Float.NaN), 0.001f)
        assertEquals(0f, clinoHorizonRollDegrees(Float.POSITIVE_INFINITY), 0.001f)
    }

    @Test
    fun rollZoneBoundaries() {
        assertEquals(ClinoZone.NORMAL, rollZone(0f))
        assertEquals(ClinoZone.NORMAL, rollZone(14.9f))
        assertEquals(ClinoZone.NORMAL, rollZone(15.0f))
        assertEquals(ClinoZone.WARNING, rollZone(22.0f))
        assertEquals(ClinoZone.DANGER, rollZone(22.1f))
        assertEquals(ClinoZone.DANGER, rollZone(-25f))
    }

    @Test
    fun pitchZoneBoundaries() {
        assertEquals(ClinoZone.NORMAL, pitchZone(14.9f))
        assertEquals(ClinoZone.NORMAL, pitchZone(15.0f))
        assertEquals(ClinoZone.WARNING, pitchZone(15.1f))
        assertEquals(ClinoZone.WARNING, pitchZone(25.0f))
        assertEquals(ClinoZone.DANGER, pitchZone(25.1f))
    }

    @Test
    fun worseZonePicksHigherSeverity() {
        assertEquals(ClinoZone.NORMAL, worseZone(ClinoZone.NORMAL, ClinoZone.NORMAL))
        assertEquals(ClinoZone.WARNING, worseZone(ClinoZone.NORMAL, ClinoZone.WARNING))
        assertEquals(ClinoZone.DANGER, worseZone(ClinoZone.WARNING, ClinoZone.DANGER))
    }
}
