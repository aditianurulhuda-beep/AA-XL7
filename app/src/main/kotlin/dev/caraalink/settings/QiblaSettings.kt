package dev.caraalink.settings

import android.content.Context
import dev.caraalink.sensor.GeoPoint

/** Preference-backed opt-in and cached location for the Qibla/prayer-times page. */
object QiblaSettings {

    private const val MIN_LATITUDE = -90.0
    private const val MAX_LATITUDE = 90.0
    private const val MIN_LONGITUDE = -180.0
    private const val MAX_LONGITUDE = 180.0

    fun enabled(context: Context): Boolean =
        prefs(context).getBoolean(PreferenceKeys.QIBLA_ENABLED, false)

    fun setEnabled(context: Context, value: Boolean) =
        prefs(context).edit { putBoolean(PreferenceKeys.QIBLA_ENABLED, value) }

    /** Last known GPS fix, cached so the Qibla page has a bearing before a fresh lock. */
    fun lastKnownLocation(context: Context): GeoPoint? {
        val p = prefs(context)
        val lat = p.getString(PreferenceKeys.LAST_KNOWN_LOCATION_LAT, null)?.toDoubleOrNull()
        val lon = p.getString(PreferenceKeys.LAST_KNOWN_LOCATION_LON, null)?.toDoubleOrNull()
        if (lat == null || lon == null || !validCoordinates(lat, lon)) return null
        return GeoPoint(lat, lon)
    }

    fun setLastKnownLocation(context: Context, point: GeoPoint) {
        if (!validCoordinates(point.latitude, point.longitude)) return
        prefs(context).edit {
            putString(PreferenceKeys.LAST_KNOWN_LOCATION_LAT, point.latitude.toString())
            putString(PreferenceKeys.LAST_KNOWN_LOCATION_LON, point.longitude.toString())
        }
    }

    private fun validCoordinates(lat: Double, lon: Double): Boolean =
        lat.isFinite() && lon.isFinite() &&
            lat in MIN_LATITUDE..MAX_LATITUDE && lon in MIN_LONGITUDE..MAX_LONGITUDE
}
