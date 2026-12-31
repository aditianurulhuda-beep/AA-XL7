package dev.caraalink.target

/** A destination saved from a Google Maps share. */
data class TargetDestination(
    val name: String,
    val latitude: Double,
    val longitude: Double,
)

/** Coordinate bounds shared by every parser/settings validator. */
internal const val MIN_LATITUDE = -90.0
internal const val MAX_LATITUDE = 90.0
internal const val MIN_LONGITUDE = -180.0
internal const val MAX_LONGITUDE = 180.0

/** True when [latitude]/[longitude] are finite and within real-world bounds. */
internal fun isValidCoordinates(latitude: Double, longitude: Double): Boolean =
    latitude.isFinite() && longitude.isFinite() &&
        latitude in MIN_LATITUDE..MAX_LATITUDE && longitude in MIN_LONGITUDE..MAX_LONGITUDE
