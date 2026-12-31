package dev.caraalink.sensor

import kotlin.math.abs

/** Koordinat Ka'bah (Makkah) sebagai acuan arah kiblat. */
internal const val KAABA_LATITUDE = 21.422487
internal const val KAABA_LONGITUDE = 39.826206

/** Selisih sudut maksimum agar dianggap sudah menghadap kiblat. */
internal const val QIBLA_ALIGN_TOLERANCE_DEGREES = 3f

private const val FULL_CIRCLE_DEGREES = 360f
private const val HALF_CIRCLE_DEGREES = 180f

/**
 * Arah kiblat (initial great-circle bearing) dari [userLat]/[userLon] ke
 * Ka'bah, diukur searah jarum jam dari Utara sejati dalam rentang 0..360.
 */
internal fun qiblaBearingDegrees(userLat: Double, userLon: Double): Float =
    initialBearingDegrees(userLat, userLon, KAABA_LATITUDE, KAABA_LONGITUDE)

/** Jarak great-circle (Haversine) dari [userLat]/[userLon] ke Ka'bah dalam km. */
internal fun qiblaDistanceKm(userLat: Double, userLon: Double): Double =
    greatCircleDistanceKm(userLat, userLon, KAABA_LATITUDE, KAABA_LONGITUDE)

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
