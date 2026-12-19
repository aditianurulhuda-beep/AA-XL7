package dev.caraalink.link

import dev.caraalink.connection.ConnectionPhase
import dev.caraalink.connection.ConnectionStateHolder
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])

class CarClientInfoHandlerTest {

    private val logger = mock(dev.caraalink.diagnostics.DiagnosticLogger::class.java)

    @Before
    fun resetState() {
        ConnectionStateHolder.update { dev.caraalink.connection.ConnectionSnapshot() }
    }

    @Test
    fun firstHandlePublishesCarNameAndAttachedPhase() {
        var restarted = false
        val handler = CarClientInfoHandler(logger) { restarted = true }
        handler.handle(JSONObject().put("carBrand", "Suzuki").put("HUID", "h1"), hasTransport = true)

        assertEquals("Suzuki", ConnectionStateHolder.snapshot.carName)
        assertEquals(ConnectionPhase.ATTACHED, ConnectionStateHolder.snapshot.phase)
        assertTrue(!restarted)
    }

    @Test
    fun changedHuidWithTransportTriggersRestart() {
        var restarted = false
        val handler = CarClientInfoHandler(logger) { restarted = true }
        handler.handle(JSONObject().put("HUID", "h1"), hasTransport = true)
        handler.handle(JSONObject().put("HUID", "h2"), hasTransport = true)

        assertTrue(restarted)
    }

    @Test
    fun changedHuidWithoutTransportDoesNotTriggerRestart() {
        var restarted = false
        val handler = CarClientInfoHandler(logger) { restarted = true }
        handler.handle(JSONObject().put("HUID", "h1"), hasTransport = true)
        handler.handle(JSONObject().put("HUID", "h2"), hasTransport = false)

        assertTrue(!restarted)
    }

    @Test
    fun placeholderCarBrandIsSanitizedToNull() {
        val handler = CarClientInfoHandler(logger) {}
        handler.handle(JSONObject().put("carBrand", "test-car-brand"), hasTransport = false)
        assertEquals(null, ConnectionStateHolder.snapshot.carName)
    }
}