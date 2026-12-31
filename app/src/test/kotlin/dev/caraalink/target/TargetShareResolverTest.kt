package dev.caraalink.target

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TargetShareResolverTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @Test
    fun resolvesCoordinatesFromLongLinkWithoutRedirect() = runTest {
        val result = resolveSharedTarget(
            text = "Monas\nhttps://www.google.com/maps/place/Monas/@-6.1753924,106.8271528,17z",
            subject = null,
            defaultName = "Destination",
            ioDispatcher = dispatcher,
            resolvers = TargetShareResolvers(
                redirectResolver = { error("redirect must not run for long links") },
            ),
        )
        assertNotNull(result)
        assertEquals("Monas", result!!.name)
        assertEquals(-6.1753924, result.latitude, 0.0000001)
        assertEquals(106.8271528, result.longitude, 0.0000001)
    }

    @Test
    fun followsShortLinkRedirectToCoordinates() = runTest {
        val result = resolveSharedTarget(
            text = "Monas\nhttps://maps.app.goo.gl/AbCdEf",
            subject = null,
            defaultName = "Destination",
            ioDispatcher = dispatcher,
            resolvers = TargetShareResolvers(
                redirectResolver = {
                    "https://www.google.com/maps/place/Monas/@-6.1753924,106.8271528,17z"
                },
            ),
        )
        assertNotNull(result)
        assertEquals(-6.1753924, result!!.latitude, 0.0000001)
    }

    @Test
    fun keepsShortLinkWhenRedirectFails() = runTest {
        val result = resolveSharedTarget(
            text = "https://maps.app.goo.gl/AbCdEf",
            subject = null,
            defaultName = "Destination",
            ioDispatcher = dispatcher,
            resolvers = TargetShareResolvers(
                redirectResolver = { error("network down") },
            ),
        )
        assertNull(result)
    }

    @Test
    fun fallsBackToGeocoderWhenLinkHasNoCoordinates() = runTest {
        var geocodedQuery: String? = null
        val result = resolveSharedTarget(
            text = "Kota Tua\nhttps://www.google.com/maps/place/Kota+Tua",
            subject = null,
            defaultName = "Destination",
            ioDispatcher = dispatcher,
            resolvers = TargetShareResolvers(
                geocode = { query ->
                    geocodedQuery = query
                    -6.1376 to 106.8133
                },
            ),
        )
        assertNotNull(result)
        assertEquals("Kota Tua", result!!.name)
        assertEquals(-6.1376, result.latitude, 0.0001)
        assertEquals("Kota Tua", geocodedQuery)
    }

    @Test
    fun returnsNullWhenGeocoderFindsNothing() = runTest {
        val result = resolveSharedTarget(
            text = "Unknown Place\nhttps://www.google.com/maps/place/Unknown+Place",
            subject = null,
            defaultName = "Destination",
            ioDispatcher = dispatcher,
            resolvers = TargetShareResolvers(geocode = { null }),
        )
        assertNull(result)
    }

    @Test
    fun returnsNullWhenTextHasNoMapsLink() = runTest {
        val result = resolveSharedTarget(
            text = "just text",
            subject = null,
            defaultName = "Destination",
            ioDispatcher = dispatcher,
        )
        assertNull(result)
    }

    @Test
    fun usesLooseTextCoordinatesWhenShortLinkRedirectFails() = runTest {
        val result = resolveSharedTarget(
            text = "Toko Bu Ratna\n-6.9292,109.6721\nhttps://maps.app.goo.gl/AbCdEf",
            subject = null,
            defaultName = "Destination",
            ioDispatcher = dispatcher,
            resolvers = TargetShareResolvers(redirectResolver = { error("network down") }),
        )
        assertNotNull(result)
        assertEquals("Toko Bu Ratna", result!!.name)
        assertEquals(-6.9292, result.latitude, 0.0001)
        assertEquals(109.6721, result.longitude, 0.0001)
    }

    @Test
    fun fallsBackToWebGeocoderWhenPlatformGeocoderMisses() = runTest {
        val result = resolveSharedTarget(
            text = "Toko Bu Ratna",
            subject = null,
            defaultName = "Destination",
            ioDispatcher = dispatcher,
            resolvers = TargetShareResolvers(
                geocode = { null },
                webGeocode = { -6.9292 to 109.6721 },
            ),
        )
        assertNotNull(result)
        assertEquals("Toko Bu Ratna", result!!.name)
        assertEquals(-6.9292, result.latitude, 0.0001)
        assertEquals(109.6721, result.longitude, 0.0001)
    }

    @Test
    fun triesPlacePathNameWhenSubjectHintMisses() = runTest {        val queries = mutableListOf<String>()
        val result = resolveSharedTarget(
            text = "Check out on Google Maps: https://www.google.com/maps/place/Toko+Bu+Ratna,+Kabupaten+Pekalongan/data=!4m2!3m1!1s0x1",
            subject = "Toko Bu Ratna",
            defaultName = "Destination",
            ioDispatcher = dispatcher,
            resolvers = TargetShareResolvers(
                geocode = { q ->
                    queries += q
                    if (q.contains("Pekalongan")) -6.9 to 109.6 else null
                },
                webGeocode = { null },
            ),
        )
        assertNotNull(result)
        assertEquals("Toko Bu Ratna", result!!.name)
        assertTrue(queries.contains("Toko Bu Ratna"))
        assertTrue(queries.any { it.contains("Pekalongan") })
    }

    @Test
    fun diagnosticLogDoesNotLeakUrlOrSubject() = runTest {
        val logs = mutableListOf<String>()
        val result = resolveSharedTarget(
            text = "Some Place\nhttps://maps.app.goo.gl/p1gfdi1qrfr1db7U8",
            subject = "Private Place Name",
            defaultName = "Destination",
            ioDispatcher = dispatcher,
            resolvers = TargetShareResolvers(
                redirectResolver = { "https://www.google.com/maps/place/Some+Place/@-6.1,106.8" },
                log = { logs += it },
            ),
        )
        assertNotNull(result)
        assertTrue(logs.all { !it.contains("goo.gl") && !it.contains("Private Place Name") })
        assertTrue(logs.any { it.contains("short=true") })
    }

    @Test
    fun skipsWebGeocoderWhenPlatformGeocoderSucceeds() = runTest {
        val result = resolveSharedTarget(
            text = "Monas\nhttps://www.google.com/maps/place/Monas",
            subject = null,
            defaultName = "Destination",
            ioDispatcher = dispatcher,
            resolvers = TargetShareResolvers(
                geocode = { -6.1753924 to 106.8271528 },
                webGeocode = { error("web geocoder must not be called") },
            ),
        )
        assertNotNull(result)
        assertEquals(-6.1753924, result!!.latitude, 0.0001)
    }
}
