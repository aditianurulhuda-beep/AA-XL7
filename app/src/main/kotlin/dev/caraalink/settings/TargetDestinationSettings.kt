package dev.caraalink.settings

import android.content.Context
import dev.caraalink.target.TargetDestination

/** Preference-backed destination taken from a shared Google Maps link. */
object TargetDestinationSettings {

    private const val MIN_LATITUDE = -90.0
    private const val MAX_LATITUDE = 90.0
    private const val MIN_LONGITUDE = -180.0
    private const val MAX_LONGITUDE = 180.0

    fun load(context: Context): TargetDestination? {
        val p = prefs(context)
        val name = p.getString(PreferenceKeys.TARGET_DESTINATION_NAME, null)
        val latitude = p.getString(PreferenceKeys.TARGET_DESTINATION_LAT, null)?.toDoubleOrNull()
        val longitude = p.getString(PreferenceKeys.TARGET_DESTINATION_LON, null)?.toDoubleOrNull()
        if (name == null || latitude == null || longitude == null) return null
        return if (validCoordinates(latitude, longitude)) {
            TargetDestination(name, latitude, longitude)
        } else {
            null
        }
    }

    /** Stores [destination] and returns false when its coordinates are invalid. */
    fun save(context: Context, destination: TargetDestination): Boolean {
        if (!validCoordinates(destination.latitude, destination.longitude)) return false
        prefs(context).edit {
            putString(PreferenceKeys.TARGET_DESTINATION_NAME, destination.name)
            putString(PreferenceKeys.TARGET_DESTINATION_LAT, destination.latitude.toString())
            putString(PreferenceKeys.TARGET_DESTINATION_LON, destination.longitude.toString())
        }
        return true
    }

    fun clear(context: Context) {
        prefs(context).edit {
            remove(PreferenceKeys.TARGET_DESTINATION_NAME)
            remove(PreferenceKeys.TARGET_DESTINATION_LAT)
            remove(PreferenceKeys.TARGET_DESTINATION_LON)
        }
    }

    private fun validCoordinates(lat: Double, lon: Double): Boolean =
        lat.isFinite() && lon.isFinite() &&
            lat in MIN_LATITUDE..MAX_LATITUDE && lon in MIN_LONGITUDE..MAX_LONGITUDE
}
