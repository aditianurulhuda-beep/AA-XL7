package dev.caraalink.sensor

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
    private const val HOURS_PER_DAY = 24.0

    private const val JULIAN_DAY_REFERENCE = 2451545.0
    private const val MEAN_ANOMALY_OFFSET = 357.529
    private const val MEAN_ANOMALY_RATE = 0.98560028
    private const val MEAN_LONGITUDE_OFFSET = 280.459
    private const val MEAN_LONGITUDE_RATE = 0.98564736
    private const val EQUATION_OF_CENTER_1 = 1.915
    private const val EQUATION_OF_CENTER_2 = 0.020
    private const val OBLIQUITY_BASE = 23.439
    private const val OBLIQUITY_RATE = 0.00000036
    private const val EOT_FACTOR = 4.0
    private const val DHUHR_BASE_HOUR = 12.0
    private const val HALF_TURN_DEGREES = 180.0
    private const val FULL_TURN_DEGREES = 360.0
    private const val JULIAN_MONTH_OFFSET = 14
    private const val JULIAN_MONTH_DIVISOR = 12
    private const val JULIAN_YEAR_OFFSET = 4800
    private const val JULIAN_MONTH_ADJUST = 3
    private const val JULIAN_DAY_MULTIPLIER = 153
    private const val JULIAN_DAY_ADDEND = 2
    private const val JULIAN_DAY_DIVISOR = 5
    private const val JULIAN_DAYS_PER_YEAR = 365
    private const val JULIAN_LEAP_DIVISOR_1 = 4
    private const val JULIAN_LEAP_DIVISOR_2 = 100
    private const val JULIAN_LEAP_DIVISOR_3 = 400
    private const val JULIAN_DAY_ORIGIN = 32045
    private const val JULIAN_DAY_HALF = 0.5
    private const val COS_H_LOWER_BOUND = -1.0
    private const val COS_H_UPPER_BOUND = 1.0
    private const val ASR_SHIFT = 1.0

    fun calculate(
        latitude: Double,
        longitude: Double,
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): PrayerTimes {
        val jd = julianDay(date)
        val n = jd - JULIAN_DAY_REFERENCE

        val gDeg = MEAN_ANOMALY_OFFSET + MEAN_ANOMALY_RATE * n
        val lDeg = MEAN_LONGITUDE_OFFSET + MEAN_LONGITUDE_RATE * n
        val g = Math.toRadians(gDeg)
        val lambda = Math.toRadians(lDeg) +
            Math.toRadians(EQUATION_OF_CENTER_1) * sin(g) +
            Math.toRadians(EQUATION_OF_CENTER_2) * sin(2.0 * g)
        val epsilon = Math.toRadians(OBLIQUITY_BASE - OBLIQUITY_RATE * n)
        val alpha = atan2(cos(epsilon) * sin(lambda), cos(lambda))
        val delta = asin(sin(epsilon) * sin(lambda))
        val declDeg = Math.toDegrees(delta)

        val lNorm = fixAngle(lDeg)
        val alphaNorm = fixAngle(Math.toDegrees(alpha))
        var diff = lNorm - alphaNorm
        if (diff > HALF_TURN_DEGREES) diff -= FULL_TURN_DEGREES
        if (diff < -HALF_TURN_DEGREES) diff += FULL_TURN_DEGREES
        val eotMinutes = EOT_FACTOR * diff

        val zone = date.atStartOfDay(zoneId)
        val tzHours = zone.offset.totalSeconds / SECONDS_PER_HOUR
        val dhuhr = DHUHR_BASE_HOUR + tzHours - longitude / DEGREES_PER_HOUR - eotMinutes / MINUTES_PER_HOUR

        val haSun = hourAngle(latitude, declDeg, SUNSET_ALTITUDE_DEGREES)
        val sunset = if (haSun == null) null else dhuhr + haSun / DEGREES_PER_HOUR
        val sunrise = if (haSun == null) null else hoursToLocalTime(dhuhr - haSun / DEGREES_PER_HOUR)

        val haFajr = hourAngle(latitude, declDeg, -FAJR_ANGLE_DEGREES)
        val fajr = if (haFajr == null) null else hoursToLocalTime(dhuhr - haFajr / DEGREES_PER_HOUR)

        val haIsha = hourAngle(latitude, declDeg, -ISHA_ANGLE_DEGREES)
        val isha = if (haIsha == null) null else hoursToLocalTime(dhuhr + haIsha / DEGREES_PER_HOUR)

        val asrAlt = Math.toDegrees(atan(ASR_SHIFT / (ASR_SHIFT + tan(abs(Math.toRadians(latitude) - delta)))))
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
            if (cosH < COS_H_LOWER_BOUND || cosH > COS_H_UPPER_BOUND) null else Math.toDegrees(acos(cosH))
        }
    }

    private fun hoursToLocalTime(hours: Double): LocalTime {
        var h = hours % HOURS_PER_DAY
        if (h < 0.0) h += HOURS_PER_DAY
        val totalMinutes = (h * MINUTES_PER_HOUR).roundToInt()
        val hh = (totalMinutes / MINUTES_PER_HOUR.toInt()) % HOURS_PER_DAY.toInt()
        val mm = totalMinutes % MINUTES_PER_HOUR.toInt()
        return LocalTime.of(hh, mm)
    }

    private fun fixAngle(a: Double): Double {
        var x = a % FULL_TURN_DEGREES
        if (x < 0.0) x += FULL_TURN_DEGREES
        return x
    }

    // Fliegel-Van Flandern algorithm for Julian Day Number.
    private fun julianDay(date: LocalDate): Double {
        val y = date.year
        val m = date.monthValue
        val d = date.dayOfMonth
        val a = (JULIAN_MONTH_OFFSET - m) / JULIAN_MONTH_DIVISOR
        val yy = y + JULIAN_YEAR_OFFSET - a
        val mm = m + JULIAN_MONTH_DIVISOR * a - JULIAN_MONTH_ADJUST
        val jdn = d + (JULIAN_DAY_MULTIPLIER * mm + JULIAN_DAY_ADDEND) / JULIAN_DAY_DIVISOR +
            JULIAN_DAYS_PER_YEAR * yy + yy / JULIAN_LEAP_DIVISOR_1 - yy / JULIAN_LEAP_DIVISOR_2 +
            yy / JULIAN_LEAP_DIVISOR_3 - JULIAN_DAY_ORIGIN
        return jdn.toDouble() - JULIAN_DAY_HALF
    }
}

/** A prayer slot used to say which prayer is active now. */
enum class PrayerSlot {
    FAJR,
    DHUHR,
    ASR,
    MAGHRIB,
    ISHA,
}

/** Returns the prayer slot that contains [now], or null during daytime. */
fun PrayerTimes.activePrayer(now: LocalTime): PrayerSlot? =
    if (isha != null && !now.isBefore(isha)) PrayerSlot.ISHA
    else if (maghrib != null && !now.isBefore(maghrib)) PrayerSlot.MAGHRIB
    else if (asr != null && !now.isBefore(asr)) PrayerSlot.ASR
    else if (!now.isBefore(dhuhr)) PrayerSlot.DHUHR
    else if (sunrise != null && !now.isBefore(sunrise)) null
    else if (fajr != null && !now.isBefore(fajr)) PrayerSlot.FAJR
    else if (isha != null) PrayerSlot.ISHA
    else null
