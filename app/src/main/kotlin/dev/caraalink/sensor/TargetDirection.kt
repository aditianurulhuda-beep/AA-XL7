package dev.caraalink.sensor

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Radius rata-rata Bumi untuk Haversine (km). */
private const val EARTH_RADIUS_KM = 6371.0088

/**
 * Arah awal (initial great-circle bearing) dari titik asal ke titik tujuan,
 * diukur searah jarum jam dari Utara sejati dalam rentang 0..360.
 */
internal fun initialBearingDegrees(
    fromLat: Double,
    fromLon: Double,
    toLat: Double,
    toLon: Double,
): Float {
    val phi1 = Math.toRadians(fromLat)
    val phi2 = Math.toRadians(toLat)
    val deltaLambda = Math.toRadians(toLon - fromLon)
    val y = sin(deltaLambda) * cos(phi2)
    val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(deltaLambda)
    return CompassFilter.normalize(Math.toDegrees(atan2(y, x)).toFloat())
}

/** Jarak great-circle (Haversine) antara dua titik dalam km. */
internal fun greatCircleDistanceKm(
    fromLat: Double,
    fromLon: Double,
    toLat: Double,
    toLon: Double,
): Double {
    val phi1 = Math.toRadians(fromLat)
    val phi2 = Math.toRadians(toLat)
    val deltaPhi = Math.toRadians(toLat - fromLat)
    val deltaLambda = Math.toRadians(toLon - fromLon)
    val a = sin(deltaPhi / 2) * sin(deltaPhi / 2) +
        cos(phi1) * cos(phi2) * sin(deltaLambda / 2) * sin(deltaLambda / 2)
    return 2 * EARTH_RADIUS_KM * asin(sqrt(min(1.0, a)))
}

/**
 * Deviasi arah tujuan terhadap arah hadap, bertanda: positif berarti tujuan
 * di kanan, negatif berarti di kiri, dalam rentang (-180, 180].
 */
internal fun targetDeviationDegrees(headingDegrees: Float, targetBearingDegrees: Float): Float =
    CompassFilter.shortestDelta(from = headingDegrees, to = targetBearingDegrees)
