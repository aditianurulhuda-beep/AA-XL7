package dev.caraalink.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Test

class ProtocolSnifferTest {

    @Test
    fun emptyDataReturnsEmptyString() {
        assertEquals("", ProtocolSniffer.hexPreview(ByteArray(0)))
    }

    @Test
    fun shortDataIsFullyFormatted() {
        assertEquals("[00 01 0F]", ProtocolSniffer.hexPreview(byteArrayOf(0, 1, 15)))
    }

    @Test
    fun dataLongerThanMaxIsTruncatedWithEllipsis() {
        val data = ByteArray(40) { it.toByte() }
        val result = ProtocolSniffer.hexPreview(data, 4)
        assertEquals("[00 01 02 03 ...]", result)
    }

    @Test
    fun customMaxIsRespected() {
        val data = byteArrayOf(0xAA.toByte(), 0xBB.toByte())
        assertEquals("[AA ...]", ProtocolSniffer.hexPreview(data, 1))
    }
}