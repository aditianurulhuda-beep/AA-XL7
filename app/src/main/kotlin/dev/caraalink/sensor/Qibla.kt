package dev.caraalink.sensor

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Koordinat Ka'bah (Makkah) sebagai acuan arah kiblat. */
internal const val KAABA_LATITUDE = 21.422487
internal const val KAABA_LONGITUDE = 39.826206

/** Radius rata-rata Bumi untuk Haversine (km). */
private const val EARTH_RADIUS_KM = 6371.0088

/** Selisih sudut maksimum agar dianggap sudah menghadap kiblat. */
internal const val QIBLA_ALIGN_TOLERANCE_DEGREES = 3f

private const val FULL_CIRCLE_DEGREES = 360f
private const val HALF_CIRCLE_DEGREES = 180f

/**
 * Arah kiblat (initial great-circle bearing) dari [userLat]/[userLon] ke
 * Ka'bah, diukur searah jarum jam dari Utara sejati dalam rentang 0..360.
 */
internal fun qiblaBearingDegrees(userLat: Double, userLon: Double): Float {
    val phi1 = Math.toRadians(userLat)
    val phi2 = Math.toRadians(KAABA_LATITUDE)
    val deltaLambda = Math.toRadians(KAABA_LONGITUDE - userLon)
    val y = sin(deltaLambda) * cos(phi2)
    val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(deltaLambda)
    return normalizeDegrees(Math.toDegrees(atan2(y, x)).toFloat())
}

/** Jarak great-circle (Haversine) dari [userLat]/[userLon] ke Ka'bah dalam km. */
internal fun qiblaDistanceKm(userLat: Double, userLon: Double): Double {
    val phi1 = Math.toRadians(userLat)
    val phi2 = Math.toRadians(KAABA_LATITUDE)
    val deltaPhi = Math.toRadians(KAABA_LATITUDE - userLat)
    val deltaLambda = Math.toRadians(KAABA_LONGITUDE - userLon)
    val a = sin(deltaPhi / 2) * sin(deltaPhi / 2) +
        cos(phi1) * cos(phi2) * sin(deltaLambda / 2) * sin(deltaLambda / 2)
    return 2 * EARTH_RADIUS_KM * asin(sqrt(min(1.0, a)))
}

/**
 * Sudut putar penanda kiblat relatif terhadap arah hadap perangkat
 * (0 = di atas/lurus ke depan), searah jarum jam dalam rentang 0..360.
 */
internal fun qiblaPointerDegrees(headingDegrees: Float, qiblaBearingDegrees: Float): Float =
    normalizeDegrees(qiblaBearingDegrees - headingDegrees)

/**
 * Heading sejati dari heading magnetik (rotation vector) ditambah deklinasi
 * magnetik lokal (positif ke timur).
 */
internal fun trueHeadingDegrees(magneticHeadingDegrees: Float, declinationDegrees: Float): Float =
    normalizeDegrees(magneticHeadingDegrees + declinationDegrees)

/** Selisih sudut terpendek (0..180) antara heading dan arah kiblat. */
internal fun qiblaAlignmentDeltaDegrees(headingDegrees: Float, qiblaBearingDegrees: Float): Float {
    val delta = normalizeDegrees(qiblaBearingDegrees - headingDegrees)
    return if (delta > HALF_CIRCLE_DEGREES) FULL_CIRCLE_DEGREES - delta else delta
}

/** True bila selisih heading terhadap arah kiblat dalam toleransi [toleranceDegrees]. */
internal fun isQiblaAligned(
    headingDegrees: Float,
    qiblaBearingDegrees: Float,
    toleranceDegrees: Float = QIBLA_ALIGN_TOLERANCE_DEGREES,
): Boolean = abs(qiblaAlignmentDeltaDegrees(headingDegrees, qiblaBearingDegrees)) <= toleranceDegrees

private fun normalizeDegrees(degrees: Float): Float {
    if (!degrees.isFinite()) return 0f
    val wrapped = degrees % FULL_CIRCLE_DEGREES
    return if (wrapped < 0f) wrapped + FULL_CIRCLE_DEGREES else wrapped
}
