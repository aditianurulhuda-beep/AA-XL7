package dev.caraalink.settings

import android.content.Context
import dev.caraalink.sensor.GeoPoint

/** Preference-backed opt-in and cached location for the Qibla/prayer-times page. */
object QiblaSettings {

    /** Cache is dropped after this age so a stale fix from another city cannot drive the bearing. */
    private const val CACHE_MAX_AGE_MS = 6L * 60 * 60 * 1000

    /** Stale fallback is allowed to be older, but still bounded so a fix from another city
     *  saved long ago cannot drive the bearing indefinitely. Wider than [CACHE_MAX_AGE_MS]
     *  so the Qibla page still has *some* bearing when no fresh GPS lock arrives. */
    private const val STALE_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000

    private const val MIN_LATITUDE = -90.0
    private const val MAX_LATITUDE = 90.0
    private const val MIN_LONGITUDE = -180.0
    private const val MAX_LONGITUDE = 180.0

    fun enabled(context: Context): Boolean =
        prefs(context).getBoolean(PreferenceKeys.QIBLA_ENABLED, false)

    fun setEnabled(context: Context, value: Boolean) =
        prefs(context).edit { putBoolean(PreferenceKeys.QIBLA_ENABLED, value) }

    fun locationPermissionRequested(context: Context): Boolean =
        prefs(context).getBoolean(PreferenceKeys.QIBLA_LOCATION_PERMISSION_REQUESTED, false)

    fun setLocationPermissionRequested(context: Context, value: Boolean) =
        prefs(context).edit { putBoolean(PreferenceKeys.QIBLA_LOCATION_PERMISSION_REQUESTED, value) }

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
        return readCachedPoint(p)
    }

    /** Last known GPS fix, ignoring the strict cache age but still bounded by
     *  [STALE_MAX_AGE_MS] (fallback for display when no fresh fix). */
    fun lastKnownLocationStale(context: Context): GeoPoint? {
        val p = prefs(context)
        val time = p.getLong(PreferenceKeys.LAST_KNOWN_LOCATION_TIME, 0L)
        if (time <= 0L || System.currentTimeMillis() - time > STALE_MAX_AGE_MS) {
            return null
        }
        return readCachedPoint(p)
    }

    private fun readCachedPoint(p: android.content.SharedPreferences): GeoPoint? {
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
        timeMs: Long = System.currentTimeMillis(),
    ) {
        if (!validCoordinates(point.latitude, point.longitude)) return
        prefs(context).edit {
            putString(PreferenceKeys.LAST_KNOWN_LOCATION_LAT, point.latitude.toString())
            putString(PreferenceKeys.LAST_KNOWN_LOCATION_LON, point.longitude.toString())
            putLong(PreferenceKeys.LAST_KNOWN_LOCATION_TIME, timeMs)
        }
    }

    private fun validCoordinates(lat: Double, lon: Double): Boolean =
        lat.isFinite() && lon.isFinite() &&
            lat in MIN_LATITUDE..MAX_LATITUDE && lon in MIN_LONGITUDE..MAX_LONGITUDE
}
