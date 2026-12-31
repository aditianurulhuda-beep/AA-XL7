package dev.caraalink.target

import java.net.URLDecoder

/** Coordinates parsed from a shared Google Maps link. */
internal data class SharedCoordinates(
    val latitude: Double,
    val longitude: Double,
)

/**
 * Pure parser for the text Google Maps sends through ACTION_SEND. It accepts
 * long Maps links, short maps.app.goo.gl links (after redirect resolution),
 * and place-name hints from the share subject or text.
 */
internal object MapsShareParser {

    private const val MAX_LATITUDE = 90.0
    private const val MIN_LATITUDE = -90.0
    private const val MAX_LONGITUDE = 180.0
    private const val MIN_LONGITUDE = -180.0
    private const val SHORT_HOST = "maps.app.goo.gl"
    private const val GOO_HOST = "goo.gl"
    private const val MAPS_PATH = "/maps"
    private const val MAPS_HOST_PREFIX = "maps.google."
    private const val UTF_8 = "UTF-8"
    private val TRAILING_URL_CHARS = charArrayOf(')', '.', ',', ';', '!', '?', '"', '\'')

    private val URL_REGEX = Regex("https?://[^\\s<>\"']+")
    private val LAZY_COORD_PAIR_REGEX = Regex("(-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?)")
    private val LOOSE_COORD_PAIR_REGEX = Regex("(-?\\d+(?:\\.\\d+)?),\\s*(-?\\d+(?:\\.\\d+)?)")
    private val AT_PATTERN = Regex("@(-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?)")
    private val DATA_PATTERN = Regex("!3d(-?\\d+(?:\\.\\d+)?)!4d(-?\\d+(?:\\.\\d+)?)")
    private val PLACE_PATH_PATTERN = Regex("/place/([^/?#]+)")
    private val GOOGLE_HOST_PATTERN = Regex("^(?:www\\.|maps\\.)?google\\.[a-z]{2,3}(?:\\.[a-z]{2})?$")
    private val QUERY_COORD_PATTERN = Regex(
        "^(?:loc:)?\\s*(-?\\d+(?:\\.\\d+)?)\\s*,\\s*(-?\\d+(?:\\.\\d+)?)(?:\\s*\\(.*\\))?\\s*$",
    )
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val COORD_QUERY_KEYS = setOf("q", "query", "ll", "center", "destination", "daddr", "sll")

    /** First URL in [text] whose host/path belongs to Google Maps, or null. */
    fun extractMapsUrl(text: String?): String? {
        val raw = text ?: return null
        return URL_REGEX.findAll(raw)
            .map { match -> match.value.trimEnd { it in TRAILING_URL_CHARS } }
            .firstOrNull { isMapsUrl(it) }
    }

    /** True for long Google Maps links and Maps short links. */
    fun isMapsUrl(url: String): Boolean {
        val parts = splitUrl(url) ?: return false
        return when {
            parts.host == SHORT_HOST -> true
            parts.host == GOO_HOST -> parts.path.startsWith(MAPS_PATH)
            !GOOGLE_HOST_PATTERN.matches(parts.host) -> false
            else -> parts.host.startsWith(MAPS_HOST_PREFIX) || parts.path.startsWith(MAPS_PATH)
        }
    }

    /** True for links that need an HTTP redirect before coordinates are visible. */
    fun isShortMapsLink(url: String): Boolean {
        val parts = splitUrl(url) ?: return false
        return parts.host == SHORT_HOST || (parts.host == GOO_HOST && parts.path.startsWith(MAPS_PATH))
    }

    /** Coordinates embedded in a Maps URL, if any. */
    fun parseCoordinates(url: String): SharedCoordinates? {
        val parts = splitUrl(url) ?: return null
        return parseQueryCoordinates(parts.query)
            ?: AT_PATTERN.find(url)?.let { parsePair(it.groupValues[1], it.groupValues[2]) }
            ?: DATA_PATTERN.find(url)?.let { parsePair(it.groupValues[1], it.groupValues[2]) }
    }

    /** Place-name from the `/place/<name>` path segment, for geocoding when the
     *  subject hint is too short (e.g. a full address in the link path). */
    fun placePathName(url: String?): String? = url?.let { fromPlacePath(it) }

    /** Best place-name hint from share subject, share text, or the URL itself. */
    fun nameHint(text: String?, subject: String?, url: String?): String? =
        cleanName(subject)
            ?: text?.lineSequence()?.mapNotNull { line -> cleanName(line) }?.firstOrNull()
            ?: url?.let { fromPlacePath(it) }
            ?: url?.let { fromQueryName(it) }

    /**
     * First valid "lat, lon" numeric pair anywhere in [text], for shares whose
     * link carries no coordinates. Returns null when no usable pair exists.
     */
    fun parseLooseCoordinates(text: String?): SharedCoordinates? {
        val match = text?.let { LOOSE_COORD_PAIR_REGEX.find(it) } ?: return null
        return parsePair(match.groupValues[1], match.groupValues[2])
    }

    /** Query value for [key], URL-decoded. Exposed for place-name hints. */
    fun queryValue(url: String, key: String): String? {
        val query = splitUrl(url)?.query ?: return null
        return query.split('&')
            .map { part -> part.split('=', limit = 2) }
            .firstOrNull { pair -> pair.first().equals(key, ignoreCase = true) }
            ?.let { pair -> decode(pair.getOrElse(1) { "" }) }
    }

    private data class UrlParts(val host: String, val path: String, val query: String)

    private fun splitUrl(url: String): UrlParts? {
        val schemeEnd = url.indexOf("://")
        if (schemeEnd < 0) return null
        val rest = url.substring(schemeEnd + "://".length)
        val hostEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
            .let { index -> if (index < 0) rest.length else index }
        val host = rest.substring(0, hostEnd).lowercase()
        val afterHost = rest.substring(hostEnd)
        val queryIndex = afterHost.indexOf('?')
        val pathPart = if (queryIndex >= 0) afterHost.substring(0, queryIndex) else afterHost
        val path = pathPart.substringBefore('#')
        val query = if (queryIndex >= 0) afterHost.substring(queryIndex + 1).substringBefore('#') else ""
        return if (host.isBlank()) null else UrlParts(host, path, query)
    }

    private fun parseQueryCoordinates(query: String): SharedCoordinates? =
        query.split('&')
            .map { part -> part.split('=', limit = 2) }
            .filter { pair -> pair.first().lowercase() in COORD_QUERY_KEYS }
            .mapNotNull { pair -> parseQueryPair(pair) }
            .firstOrNull()

    private fun parseQueryPair(pair: List<String>): SharedCoordinates? {
        val value = decode(pair.getOrElse(1) { "" })
        val match = QUERY_COORD_PATTERN.matchEntire(value) ?: return null
        return parsePair(match.groupValues[1], match.groupValues[2])
    }

    private fun parsePair(latRaw: String, lonRaw: String): SharedCoordinates? {
        val latitude = latRaw.toDoubleOrNull()
        val longitude = lonRaw.toDoubleOrNull()
        if (latitude == null || longitude == null) return null
        return if (isValidCoordinates(latitude, longitude)) {
            SharedCoordinates(latitude, longitude)
        } else {
            null
        }
    }

    private fun isValidCoordinates(latitude: Double, longitude: Double): Boolean {
        val latInRange = latitude.isFinite() && latitude in MIN_LATITUDE..MAX_LATITUDE
        val lonInRange = longitude.isFinite() && longitude in MIN_LONGITUDE..MAX_LONGITUDE
        return latInRange && lonInRange
    }

    private fun cleanName(raw: String?): String? {
        val collapsed = raw?.let { URL_REGEX.replace(it, " ") }
            ?.replace(WHITESPACE_REGEX, " ")
            ?.trim()
            ?.trim('.', ',', ';', '-', '|')
        return collapsed?.takeIf {
            it.isNotBlank() &&
                !QUERY_COORD_PATTERN.matches(it) &&
                LAZY_COORD_PAIR_REGEX.matchEntire(it) == null
        }
    }

    private fun fromPlacePath(url: String): String? =
        splitUrl(url)?.path
            ?.let { path -> PLACE_PATH_PATTERN.find(path) }
            ?.let { match -> cleanName(decode(match.groupValues[1]).replace('+', ' ')) }

    private fun fromQueryName(url: String): String? =
        listOf("q", "query", "destination")
            .asSequence()
            .mapNotNull { key -> queryValue(url, key) }
            .mapNotNull { value -> cleanName(value) }
            .firstOrNull()

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, UTF_8) }.getOrDefault(value)
}
