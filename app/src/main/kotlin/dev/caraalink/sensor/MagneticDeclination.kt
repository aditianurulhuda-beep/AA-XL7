package dev.caraalink.sensor

import android.hardware.GeomagneticField

/**
 * Deklinasi magnetik lokal (derajat, positif ke timur) untuk mengubah heading
 * magnetik rotation vector menjadi heading sejati. Memakai model WMM bawaan
 * Android lewat [GeomagneticField], tanpa jaringan.
 */
internal fun magneticDeclinationDegrees(
    latitude: Double,
    longitude: Double,
    timeMillis: Long = System.currentTimeMillis(),
): Float {
    if (!latitude.isFinite() || !longitude.isFinite()) return 0f
    return GeomagneticField(latitude.toFloat(), longitude.toFloat(), 0f, timeMillis).declination
}
