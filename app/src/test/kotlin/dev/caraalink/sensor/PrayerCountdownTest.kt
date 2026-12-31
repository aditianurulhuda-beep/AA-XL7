package dev.caraalink.sensor

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class PrayerCountdownTest {

    private fun times(
        fajr: String? = "04:30",
        sunrise: String? = null,
        dhuhr: String = "12:00",
        asr: String? = "15:00",
        maghrib: String? = "18:00",
        isha: String? = "19:30",
    ): PrayerTimes = PrayerTimes(
        fajr = fajr?.let { LocalTime.parse(it) },
        sunrise = sunrise?.let { LocalTime.parse(it) },
        dhuhr = LocalTime.parse(dhuhr),
        asr = asr?.let { LocalTime.parse(it) },
        maghrib = maghrib?.let { LocalTime.parse(it) },
        isha = isha?.let { LocalTime.parse(it) },
    )

    @Test
    fun nextPrayerTimePicksFirstAfterNow() {
        val pt = times()
        assertEquals(LocalTime.parse("12:00"), nextPrayerTime(pt, LocalTime.parse("10:00")))
        assertEquals(LocalTime.parse("15:00"), nextPrayerTime(pt, LocalTime.parse("12:30")))
        assertEquals(null, nextPrayerTime(pt, LocalTime.parse("23:00")))
    }

    @Test
    fun countdownDuringFajrPointsAtSunrise() {
        val pt = times(sunrise = "05:55")
        assertEquals(LocalTime.parse("05:55"), nextPrayerTime(pt, LocalTime.parse("05:00")))
        assertEquals(LocalTime.parse("04:30"), nextPrayerTime(pt, LocalTime.parse("04:00")))
    }

    @Test
    fun formatPrayerCountdownFormatsHoursAndMinutes() {
        val now = LocalTime.parse("10:00")
        val next = LocalTime.parse("11:23")
        assertEquals("1h 23m", formatPrayerCountdown(now, next))
    }

    @Test
    fun formatPrayerCountdownFormatsMinutesOnly() {
        val now = LocalTime.parse("10:00")
        val next = LocalTime.parse("10:45")
        assertEquals("45m", formatPrayerCountdown(now, next))
    }

    @Test
    fun formatPrayerCountdownLessThanMinute() {
        val now = LocalTime.parse("10:00")
        val next = LocalTime.parse("10:00:30")
        assertEquals("<1m", formatPrayerCountdown(now, next))
    }
}
