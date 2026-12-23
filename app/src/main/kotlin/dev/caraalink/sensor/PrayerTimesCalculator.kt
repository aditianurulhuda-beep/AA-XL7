@file:Suppress("MagicNumber")

package dev.caraalink.sensor

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Calculated prayer times for a single day and location. */
data class PrayerTimes(
    val fajr: LocalTime,
    val dhuhr: LocalTime,
    val asr: LocalTime,
    val maghrib: LocalTime,
    val isha: LocalTime,
)

/**
 * Offline prayer-time calculation (Muslim World League angles: Fajr 18 deg,
 * Isha 17 deg; Shafi'i Asr). No network or external service is required.
 */
object PrayerTimesCalculator {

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
        val eotMinutes = 4.0 * (lDeg - Math.toDegrees(alpha))

        val zone = date.atStartOfDay(zoneId)
        val tzHours = zone.offset.totalSeconds / 3600.0
        val dhuhr = 12.0 + tzHours - longitude / 15.0 - eotMinutes / 60.0

        val haSun = hourAngle(latitude, declDeg, -0.833)
        val sunset = dhuhr + haSun / 15.0

        val haFajr = hourAngle(latitude, declDeg, -18.0)
        val fajr = dhuhr - haFajr / 15.0

        val haIsha = hourAngle(latitude, declDeg, -17.0)
        val isha = dhuhr + haIsha / 15.0

        val asrAlt = Math.toDegrees(atan(1.0 / (1.0 + tan(abs(Math.toRadians(latitude) - delta)))))
        val haAsr = hourAngle(latitude, declDeg, asrAlt)
        val asr = dhuhr + haAsr / 15.0

        val maghrib = sunset

        return PrayerTimes(
            fajr = hoursToLocalTime(fajr),
            dhuhr = hoursToLocalTime(dhuhr),
            asr = hoursToLocalTime(asr),
            maghrib = hoursToLocalTime(maghrib),
            isha = hoursToLocalTime(isha),
        )
    }

    private fun hourAngle(latDeg: Double, declDeg: Double, altDeg: Double): Double {
        val lat = Math.toRadians(latDeg)
        val decl = Math.toRadians(declDeg)
        val alt = Math.toRadians(altDeg)
        val cosH = (sin(alt) - sin(lat) * sin(decl)) / (cos(lat) * cos(decl))
        val clamped = cosH.coerceIn(-1.0, 1.0)
        return Math.toDegrees(acos(clamped))
    }

    private fun hoursToLocalTime(hours: Double): LocalTime {
        var h = hours
        while (h < 0.0) h += 24.0
        while (h >= 24.0) h -= 24.0
        val totalMinutes = (h * 60.0).toInt() // truncate; acceptable minute precision
        val hh = (totalMinutes / 60) % 24
        val mm = totalMinutes % 60
        return LocalTime.of(hh, mm)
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
