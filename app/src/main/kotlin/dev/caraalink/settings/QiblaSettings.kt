package dev.caraalink.settings

import android.content.Context
import dev.caraalink.sensor.GeoPoint

/** Preference-backed opt-in and cached location for the Qibla/prayer-times page. */
object QiblaSettings {

    /** Cache is dropped after this age so a stale fix from another city cannot drive the bearing. */
    private const val CACHE_MAX_AGE_MS = 6L * 60 * 60 * 1000

    private const val MIN_LATITUDE = -90.0
    private const val MAX_LATITUDE = 90.0
    private const val MIN_LONGITUDE = -180.0
    private const val MAX_LONGITUDE = 180.0

    fun enabled(context: Context): Boolean =
        prefs(context).getBoolean(PreferenceKeys.QIBLA_ENABLED, false)

    fun setEnabled(context: Context, value: Boolean) =
        prefs(context).edit { putBoolean(PreferenceKeys.QIBLA_ENABLED, value) }

    /** Epoch millis of the cached fix, or null if none / too old. */
    fun lastKnownLocationTime(context: Context): Long? {
        val time = prefs(context).getLong(PreferenceKeys.LAST_KNOWN_LOCATION_TIME, 0L)
        return if (time <= 0L || System.currentTimeMillis() - time > CACHE_MAX_AGE_MS) null else time
    }

    /** Accuracy in metres of the cached fix, if stored. */
    fun lastKnownLocationAccuracy(context: Context): Float? {
        val p = prefs(context)
        if (!p.contains(PreferenceKeys.LAST_KNOWN_LOCATION_ACCURACY)) return null
        return p.getFloat(PreferenceKeys.LAST_KNOWN_LOCATION_ACCURACY, 0f)
    }

    /**
     * Last known GPS fix, cached so the Qibla page has a bearing before a fresh lock.
     * Dropped once it is older than [CACHE_MAX_AGE_MS].
     */
    fun lastKnownLocation(context: Context): GeoPoint? {
        val p = prefs(context)
        val time = p.getLong(PreferenceKeys.LAST_KNOWN_LOCATION_TIME, 0L)
        if (time <= 0L || System.currentTimeMillis() - time > CACHE_MAX_AGE_MS) {
            return null
        }
        val lat = p.getString(PreferenceKeys.LAST_KNOWN_LOCATION_LAT, null)?.toDoubleOrNull()
        val lon = p.getString(PreferenceKeys.LAST_KNOWN_LOCATION_LON, null)?.toDoubleOrNull()
        return if (lat == null || lon == null || !validCoordinates(lat, lon)) {
            null
        } else {
            GeoPoint(lat, lon)
        }
    }

    fun setLastKnownLocation(
        context: Context,
        point: GeoPoint,
        accuracyMeters: Float? = null,
        timeMs: Long = System.currentTimeMillis(),
    ) {
        if (!validCoordinates(point.latitude, point.longitude)) return
        prefs(context).edit {
            putString(PreferenceKeys.LAST_KNOWN_LOCATION_LAT, point.latitude.toString())
            putString(PreferenceKeys.LAST_KNOWN_LOCATION_LON, point.longitude.toString())
            putLong(PreferenceKeys.LAST_KNOWN_LOCATION_TIME, timeMs)
            if (accuracyMeters != null) putFloat(PreferenceKeys.LAST_KNOWN_LOCATION_ACCURACY, accuracyMeters)
        }
    }

    private fun validCoordinates(lat: Double, lon: Double): Boolean =
        lat.isFinite() && lon.isFinite() &&
            lat in MIN_LATITUDE..MAX_LATITUDE && lon in MIN_LONGITUDE..MAX_LONGITUDE
}
