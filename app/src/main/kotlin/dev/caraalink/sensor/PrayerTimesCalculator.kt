@file:Suppress("MagicNumber")

package dev.caraalink.sensor

import dev.aditixl7.R

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/** Calculated prayer times for a single day and location. */
data class PrayerTimes(
    val fajr: LocalTime?,
    val sunrise: LocalTime?,
    val dhuhr: LocalTime,
    val asr: LocalTime?,
    val maghrib: LocalTime?,
    val isha: LocalTime?,
)

/**
 * Offline prayer-time calculation using Kemenag-style angles (Fajr 20 deg,
 * Isha 18 deg) and Shafi'i Asr. Times that cannot be computed for the
 * given latitude (high latitudes) are returned as null.
 */
object PrayerTimesCalculator {

    private const val FAJR_ANGLE_DEGREES = 20.0
    private const val ISHA_ANGLE_DEGREES = 18.0
    private const val SUNSET_ALTITUDE_DEGREES = -0.833
    private const val SECONDS_PER_HOUR = 3600.0
    private const val MINUTES_PER_HOUR = 60.0
    private const val DEGREES_PER_HOUR = 15.0

    @Suppress("MagicNumber")
    fun calculate(
        latitude: Double,
        longitude: Double,
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): PrayerTimes {
        val jd = julianDay(date)
        val n = jd - 2451545.0

        val gDeg = 357.529 + 0.98560028 * n
        val lDeg = 280.459 + 0.98564736 * n
        val g = Math.toRadians(gDeg)
        val lambda = Math.toRadians(lDeg) +
            Math.toRadians(1.915) * sin(g) +
            Math.toRadians(0.020) * sin(2.0 * g)
        val epsilon = Math.toRadians(23.439 - 0.00000036 * n)
        val alpha = atan2(cos(epsilon) * sin(lambda), cos(lambda))
        val delta = asin(sin(epsilon) * sin(lambda))
        val declDeg = Math.toDegrees(delta)

        val lNorm = fixAngle(lDeg)
        val alphaNorm = fixAngle(Math.toDegrees(alpha))
        var diff = lNorm - alphaNorm
        if (diff > 180.0) diff -= 360.0
        if (diff < -180.0) diff += 360.0
        val eotMinutes = 4.0 * diff

        val zone = date.atStartOfDay(zoneId)
        val tzHours = zone.offset.totalSeconds / SECONDS_PER_HOUR
        val dhuhr = 12.0 + tzHours - longitude / DEGREES_PER_HOUR - eotMinutes / MINUTES_PER_HOUR

        val haSun = hourAngle(latitude, declDeg, SUNSET_ALTITUDE_DEGREES)
        val sunset = if (haSun == null) null else dhuhr + haSun / DEGREES_PER_HOUR
        val sunrise = if (haSun == null) null else hoursToLocalTime(dhuhr - haSun / DEGREES_PER_HOUR)

        val haFajr = hourAngle(latitude, declDeg, -FAJR_ANGLE_DEGREES)
        val fajr = if (haFajr == null) null else hoursToLocalTime(dhuhr - haFajr / DEGREES_PER_HOUR)

        val haIsha = hourAngle(latitude, declDeg, -ISHA_ANGLE_DEGREES)
        val isha = if (haIsha == null) null else hoursToLocalTime(dhuhr + haIsha / DEGREES_PER_HOUR)

        val asrAlt = Math.toDegrees(atan(1.0 / (1.0 + tan(abs(Math.toRadians(latitude) - delta)))))
        val haAsr = hourAngle(latitude, declDeg, asrAlt)
        val asr = if (haAsr == null) null else hoursToLocalTime(dhuhr + haAsr / DEGREES_PER_HOUR)

        val maghrib = sunset?.let { hoursToLocalTime(it) }

        return PrayerTimes(
            fajr = fajr,
            sunrise = sunrise,
            dhuhr = hoursToLocalTime(dhuhr),
            asr = asr,
            maghrib = maghrib,
            isha = isha,
        )
    }

    private fun hourAngle(latDeg: Double, declDeg: Double, altDeg: Double): Double? {
        val lat = Math.toRadians(latDeg)
        val decl = Math.toRadians(declDeg)
        val minAltitude = Math.toDegrees(asin(sin(lat) * sin(decl) - cos(lat) * cos(decl)))
        return if (altDeg < minAltitude) {
            null
        } else {
            val alt = Math.toRadians(altDeg)
            val cosH = (sin(alt) - sin(lat) * sin(decl)) / (cos(lat) * cos(decl))
            if (cosH < -1.0 || cosH > 1.0) null else Math.toDegrees(acos(cosH))
        }
    }

    private fun hoursToLocalTime(hours: Double): LocalTime {
        var h = hours % 24.0
        if (h < 0.0) h += 24.0
        val totalMinutes = (h * MINUTES_PER_HOUR).roundToInt()
        val hh = (totalMinutes / 60) % 24
        val mm = totalMinutes % 60
        return LocalTime.of(hh, mm)
    }

    private fun fixAngle(a: Double): Double {
        var x = a % 360.0
        if (x < 0.0) x += 360.0
        return x
    }

    private fun julianDay(date: LocalDate): Double {
        val y = date.year
        val m = date.monthValue
        val d = date.dayOfMonth
        val a = (14 - m) / 12
        val yy = y + 4800 - a
        val mm = m + 12 * a - 3
        val jdn = d + (153 * mm + 2) / 5 + 365 * yy + yy / 4 - yy / 100 + yy / 400 - 32045
        return jdn.toDouble() - 0.5
    }
}

/** A prayer slot used to say which prayer is active now. */
enum class PrayerSlot(val labelRes: Int) {
    FAJR(R.string.prayer_fajr),
    DHUHR(R.string.prayer_dhuhr),
    ASR(R.string.prayer_asr),
    MAGHRIB(R.string.prayer_maghrib),
    ISHA(R.string.prayer_isha),
}

/** Returns the prayer slot that contains [now], or null during daytime. */
fun PrayerTimes.activePrayer(now: LocalTime): PrayerSlot? =
    if (isha != null && !now.isBefore(isha)) PrayerSlot.ISHA
    else if (maghrib != null && !now.isBefore(maghrib)) PrayerSlot.MAGHRIB
    else if (asr != null && !now.isBefore(asr)) PrayerSlot.ASR
    else if (!now.isBefore(dhuhr)) PrayerSlot.DHUHR
    else if (sunrise != null && !now.isBefore(sunrise)) null
    else if (fajr != null && !now.isBefore(fajr)) PrayerSlot.FAJR
    else PrayerSlot.ISHA
