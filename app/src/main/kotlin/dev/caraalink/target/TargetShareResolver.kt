package dev.caraalink.target

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import android.util.Log
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * Resolves a Google Maps share into a [TargetDestination]. Coordinates are
 * read from the shared link; when the link has no coordinates, forward
 * geocoding of the place name is the fallback.
 */
internal suspend fun resolveSharedTarget(
    context: Context,
    text: String?,
    subject: String?,
    defaultName: String,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
): TargetDestination? = resolveSharedTarget(
    text = text,
    subject = subject,
    defaultName = defaultName,
    ioDispatcher = ioDispatcher,
    resolvers = TargetShareResolvers(
        redirectResolver = ::followRedirects,
        geocode = { query -> geocode(context, query) },
        webGeocode = { query -> webGeocode(query) },
        log = { Log.w(TAG, it) },
    ),
)

/** Injectable network and geocoder steps, replaced with stubs in tests. */
internal data class TargetShareResolvers(
    val redirectResolver: (String) -> String = ::followRedirects,
    val geocode: suspend (String) -> Pair<Double, Double>? = { null },
    val webGeocode: suspend (String) -> Pair<Double, Double>? = { null },
    val log: (String) -> Unit = { },
)

/** Core resolver with injectable network and geocoder steps, for tests. */
internal suspend fun resolveSharedTarget(
    text: String?,
    subject: String?,
    defaultName: String,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    resolvers: TargetShareResolvers = TargetShareResolvers(),
): TargetDestination? = withContext(ioDispatcher) {
    val originalUrl = MapsShareParser.extractMapsUrl(text)
    val shortLink = originalUrl?.let { MapsShareParser.isShortMapsLink(it) }
    val resolvedUrl = when {
        originalUrl == null -> null
        shortLink == true -> runCatching { resolvers.redirectResolver(originalUrl) }.getOrDefault(originalUrl)
        else -> originalUrl
    }
    resolvers.log("resolving share: url=$originalUrl short=$shortLink subject=$subject")
    val coordinates = resolvedUrl?.let { MapsShareParser.parseCoordinates(it) }
        ?: MapsShareParser.parseLooseCoordinates(text)
    val hint = MapsShareParser.nameHint(text, subject, resolvedUrl)
    val name = hint?.takeIf { it.isNotBlank() } ?: defaultName
    if (coordinates != null) {
        TargetDestination(name, coordinates.latitude, coordinates.longitude)
    } else {
        if (originalUrl == null) resolvers.log("shared text contains no Google Maps URL")
        geocodeDestination(name, hint, MapsShareParser.placePathName(resolvedUrl), resolvers)
    }
}

/** Try geocoding the hint then the fuller place-path address; null when both miss. */
private suspend fun geocodeDestination(
    name: String,
    hint: String?,
    placeName: String?,
    resolvers: TargetShareResolvers,
): TargetDestination? {
    val candidates = listOfNotNull(hint, placeName).filter { it.isNotBlank() }.distinct()
    if (candidates.isEmpty()) resolvers.log("no coordinates in link and no place-name hint")
    val geocoded = candidates.firstNotNullOfOrNull { q ->
        resolvers.geocode(q) ?: resolvers.webGeocode(q)
    }
    if (geocoded == null) {
        if (candidates.isNotEmpty()) resolvers.log("geocoding returned nothing for $candidates")
        return null
    }
    return TargetDestination(name, geocoded.first, geocoded.second)
}

private const val TAG = "TargetShareResolver"

private const val MAX_REDIRECTS = 5
private const val REDIRECT_MIN = 300
private const val REDIRECT_MAX = 399
private const val NETWORK_TIMEOUT_MS = 8_000
private const val USER_AGENT = "Mozilla/5.0 (Android) XL7Assistant"

/** Follow HTTP redirects manually so the short link does not download a full page. */
private fun followRedirects(url: String): String {
    var current = url
    repeat(MAX_REDIRECTS) {
        val connection = (URL(current).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            requestMethod = "GET"
            connectTimeout = NETWORK_TIMEOUT_MS
            readTimeout = NETWORK_TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
        }
        val next = try {
            val code = connection.responseCode
            val location = connection.getHeaderField("Location")
            if (code in REDIRECT_MIN..REDIRECT_MAX && !location.isNullOrBlank()) {
                URL(URL(current), location).toString()
            } else {
                null
            }
        } finally {
            connection.disconnect()
        }
        if (next == null) return current
        current = next
    }
    return current
}

private suspend fun geocode(context: Context, query: String): Pair<Double, Double>? = runCatching {
    if (!Geocoder.isPresent()) return@runCatching null
    val geocoder = Geocoder(context, Locale.getDefault())
    val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        suspendCancellableCoroutine<List<Address>?> { continuation ->
            geocoder.getFromLocationName(query, MAX_GEOCODER_RESULTS) { result ->
                continuation.resume(result)
            }
        }
    } else {
        @Suppress("DEPRECATION")
        geocoder.getFromLocationName(query, MAX_GEOCODER_RESULTS)
    }
    addresses?.firstOrNull { validCoordinates(it.latitude, it.longitude) }
        ?.let { it.latitude to it.longitude }
}.getOrNull()

private const val WEB_GEOCODE_URL = "https://nominatim.openstreetmap.org/search?format=json&limit=1&q="

/** Web geocoding fallback (OpenStreetMap Nominatim) when the platform Geocoder misses. */
private fun webGeocode(query: String): Pair<Double, Double>? = runCatching {
    val url = URL(WEB_GEOCODE_URL + URLEncoder.encode(query, "UTF-8"))
    val connection = (url.openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = true
        requestMethod = "GET"
        connectTimeout = NETWORK_TIMEOUT_MS
        readTimeout = NETWORK_TIMEOUT_MS
        setRequestProperty("User-Agent", USER_AGENT)
    }
    val body = try {
        connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
    val first = JSONArray(body).optJSONObject(0) ?: return@runCatching null
    val lat = first.optString("lat").toDoubleOrNull()
    val lon = first.optString("lon").toDoubleOrNull()
    if (lat == null || lon == null || !validCoordinates(lat, lon)) null else lat to lon
}.getOrNull()

private const val MAX_GEOCODER_RESULTS = 3

private const val MAX_LATITUDE = 90.0
private const val MIN_LATITUDE = -90.0
private const val MAX_LONGITUDE = 180.0
private const val MIN_LONGITUDE = -180.0

private fun validCoordinates(lat: Double, lon: Double): Boolean =
    lat.isFinite() && lon.isFinite() && lat in MIN_LATITUDE..MAX_LATITUDE && lon in MIN_LONGITUDE..MAX_LONGITUDE
