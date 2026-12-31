package dev.caraalink.target

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapsShareParserTest {

    @Test
    fun parsesCoordinatesFromPlaceLink() {
        val url = "https://www.google.com/maps/place/Monas/@-6.1753924,106.8271528,17z/data=!3m1!4b1"
        val coordinates = MapsShareParser.parseCoordinates(url)
        assertNotNull(coordinates)
        assertEquals(-6.1753924, coordinates!!.latitude, 0.0000001)
        assertEquals(106.8271528, coordinates.longitude, 0.0000001)
    }

    @Test
    fun parsesLooseCoordinatesFromPlainText() {
        val coordinates = MapsShareParser.parseLooseCoordinates("Toko Bu Ratna -6.9292, 109.6721")
        assertNotNull(coordinates)
        assertEquals(-6.9292, coordinates!!.latitude, 0.0001)
        assertEquals(109.6721, coordinates.longitude, 0.0001)
    }

    @Test
    fun looseCoordinatesNullWhenNoNumericPair() {
        assertNull(MapsShareParser.parseLooseCoordinates("Toko Bu Ratna"))
        assertNull(MapsShareParser.parseLooseCoordinates(null))
    }

    @Test
    fun parsesCoordinatesFromEncodedDataBlock() {
        val url = "https://www.google.com/maps/place/Monas/data=!4m2!3m1!1s0x2e69f3!3d-6.1753924!4d106.8271528"
        val coordinates = MapsShareParser.parseCoordinates(url)
        assertNotNull(coordinates)
        assertEquals(-6.1753924, coordinates!!.latitude, 0.0000001)
        assertEquals(106.8271528, coordinates.longitude, 0.0000001)
    }

    @Test
    fun parsesCoordinatesFromQueryParameters() {
        val q = MapsShareParser.parseCoordinates("https://maps.google.com/?q=-6.2088,106.8456")
        assertEquals(-6.2088, q!!.latitude, 0.0001)
        assertEquals(106.8456, q.longitude, 0.0001)

        val ll = MapsShareParser.parseCoordinates("https://maps.google.com/?ll=-7.2575,112.7521")
        assertEquals(-7.2575, ll!!.latitude, 0.0001)

        val destination = MapsShareParser.parseCoordinates(
            "https://www.google.com/maps/dir/?api=1&destination=-6.2,106.8",
        )
        assertEquals(-6.2, destination!!.latitude, 0.0001)
        assertEquals(106.8, destination.longitude, 0.0001)
    }

    @Test
    fun recognizesShortAndLongMapsLinks() {
        assertTrue(MapsShareParser.isMapsUrl("https://maps.app.goo.gl/AbCdEf"))
        assertTrue(MapsShareParser.isShortMapsLink("https://maps.app.goo.gl/AbCdEf"))
        assertTrue(MapsShareParser.isMapsUrl("https://www.google.co.id/maps/place/Monas/data=!4m2"))
        assertTrue(MapsShareParser.isMapsUrl("https://maps.google.com/?q=-6.2,106.8"))
        assertFalse(MapsShareParser.isShortMapsLink("https://www.google.com/maps/place/Monas"))
        assertFalse(MapsShareParser.isMapsUrl("https://example.com/?q=-6.2,106.8"))
        assertFalse(MapsShareParser.isMapsUrl("https://www.google.com/search?q=-6.2,106.8"))
    }

    @Test
    fun extractsMapsUrlFromShareText() {
        val text = "Monas\nhttps://maps.app.goo.gl/AbCdEf.\nJakarta"
        assertEquals("https://maps.app.goo.gl/AbCdEf", MapsShareParser.extractMapsUrl(text))
        assertNull(MapsShareParser.extractMapsUrl("no link here"))
        assertNull(MapsShareParser.extractMapsUrl("https://example.com/?q=-6.2,106.8"))
    }

    @Test
    fun nameHintPrefersSubjectThenTextThenUrl() {
        val url = "https://www.google.com/maps/place/Monas/@-6.175,106.827,17z"
        assertEquals("Subject", MapsShareParser.nameHint("Monas\nhttps://maps.app", "Subject", url))
        assertEquals("Monas", MapsShareParser.nameHint("Monas\nhttps://maps.app", null, url))
        assertEquals("Monas", MapsShareParser.nameHint("https://www.google.com/maps/place/Monas", null, url))
        assertEquals(
            "Kota Tua",
            MapsShareParser.nameHint(
                "https://maps.google.com/?q=Kota+Tua",
                null,
                "https://maps.google.com/?q=Kota+Tua",
            ),
        )
        assertNull(MapsShareParser.nameHint("-6.2,106.8", null, null))
    }

    @Test
    fun rejectsOutOfRangeCoordinates() {
        assertNull(MapsShareParser.parseCoordinates("https://maps.google.com/?q=95.0,106.8"))
        assertNull(MapsShareParser.parseCoordinates("https://maps.google.com/?q=-6.2,190.0"))
    }

    @Test
    fun parsesNegativeAndDecimalCoordinates() {
        val parsed = MapsShareParser.parseCoordinates("https://maps.google.com/?q=-6.2,106.8")
        assertNotNull(parsed)
        assertEquals("-6.2", parsed!!.latitude.toString())
        assertTrue(parsed.longitude > 106.0)
    }
}
