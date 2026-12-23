package dev.caraalink.sensor

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerTimesCalculatorTest {

    @Test
    fun jakartaFixedDate() {
        val times = PrayerTimesCalculator.calculate(
            latitude = -6.2088,
            longitude = 106.8456,
            date = LocalDate.of(2026, 12, 23),
            zoneId = ZoneId.of("Asia/Jakarta"),
        )
        assertEquals(LocalTime.of(5, 37), times.sunrise)
        assertEquals(LocalTime.of(4, 12), times.fajr)
        assertEquals(LocalTime.of(11, 51), times.dhuhr)
        assertEquals(LocalTime.of(15, 19), times.asr)
        assertEquals(LocalTime.of(18, 6), times.maghrib)
        assertEquals(LocalTime.of(19, 22), times.isha)
    }

    @Test
    fun southernHemisphereCity() {
        val times = PrayerTimesCalculator.calculate(
            latitude = -33.8688,
            longitude = 151.2093,
            date = LocalDate.of(2026, 12, 23),
            zoneId = ZoneId.of("Australia/Sydney"),
        )
        assertEquals(LocalTime.of(5, 42), times.sunrise)
        assertEquals(LocalTime.of(3, 43), times.fajr)
        assertEquals(LocalTime.of(12, 54), times.dhuhr)
        assertEquals(LocalTime.of(16, 39), times.asr)
        assertEquals(LocalTime.of(20, 6), times.maghrib)
        assertEquals(LocalTime.of(21, 51), times.isha)
    }

    @Test
    fun dstZone() {
        val times = PrayerTimesCalculator.calculate(
            latitude = 40.7128,
            longitude = -74.006,
            date = LocalDate.of(2026, 7, 1),
            zoneId = ZoneId.of("America/New_York"),
        )
        assertEquals(LocalTime.of(5, 28), times.sunrise)
        assertEquals(LocalTime.of(3, 3), times.fajr)
        assertEquals(LocalTime.of(13, 0), times.dhuhr)
        assertEquals(LocalTime.of(17, 0), times.asr)
        assertEquals(LocalTime.of(20, 31), times.maghrib)
        assertEquals(LocalTime.of(22, 36), times.isha)
    }

    @Test
    fun highLatitudeReturnsNulls() {
        val times = PrayerTimesCalculator.calculate(
            latitude = 64.15,
            longitude = -21.94,
            date = LocalDate.of(2026, 6, 21),
            zoneId = ZoneId.of("Atlantic/Reykjavik"),
        )
        assertNotNull(times.dhuhr)
        assertEquals(null, times.fajr)
        assertEquals(null, times.isha)
        assertNotNull(times.maghrib)
    }

    @Test
    fun orderingInvariantAcrossYear() {
        val zone = ZoneId.of("Asia/Jakarta")
        var date = LocalDate.of(2026, 1, 1)
        val end = LocalDate.of(2026, 12, 31)
        while (!date.isAfter(end)) {
            val times = PrayerTimesCalculator.calculate(-6.2088, 106.8456, date, zone)
            assertNotNull(times.fajr)
            assertNotNull(times.asr)
            assertNotNull(times.maghrib)
            assertNotNull(times.isha)
            assertTrue(times.fajr!! < times.dhuhr)
            assertTrue(times.dhuhr < times.asr!!)
            assertTrue(times.asr!! < times.maghrib!!)
            assertTrue(times.maghrib!! < times.isha!!)
            date = date.plusDays(1)
        }
    }

    @Test
    fun orderingInvariantMidLatitudeAcrossYear() {
        val zone = ZoneId.of("Europe/Istanbul")
        var date = LocalDate.of(2026, 1, 1)
        val end = LocalDate.of(2026, 12, 31)
        while (!date.isAfter(end)) {
            val times = PrayerTimesCalculator.calculate(41.0082, 28.9784, date, zone)
            assertNotNull(times.fajr)
            assertNotNull(times.asr)
            assertNotNull(times.maghrib)
            assertNotNull(times.isha)
            assertTrue(times.fajr!! < times.dhuhr)
            assertTrue(times.dhuhr < times.asr!!)
            assertTrue(times.asr!! < times.maghrib!!)
            assertTrue(times.maghrib!! < times.isha!!)
            date = date.plusDays(1)
        }
    }

    private fun jakartaTimes() = PrayerTimesCalculator.calculate(
        latitude = -6.2088,
        longitude = 106.8456,
        date = LocalDate.of(2026, 12, 23),
        zoneId = ZoneId.of("Asia/Jakarta"),
    )

    @Test
    fun activePrayerExactBoundaries() {
        val t = jakartaTimes()
        assertEquals(PrayerSlot.FAJR, t.activePrayer(LocalTime.of(4, 12)))
        assertEquals(PrayerSlot.DHUHR, t.activePrayer(LocalTime.of(11, 51)))
        assertEquals(PrayerSlot.ASR, t.activePrayer(LocalTime.of(15, 19)))
        assertEquals(PrayerSlot.MAGHRIB, t.activePrayer(LocalTime.of(18, 6)))
        assertEquals(PrayerSlot.ISHA, t.activePrayer(LocalTime.of(19, 22)))
    }

    @Test
    fun activePrayerOneMinuteBeforeEach() {
        val t = jakartaTimes()
        assertEquals(PrayerSlot.ISHA, t.activePrayer(LocalTime.of(4, 11)))
        assertEquals(null, t.activePrayer(LocalTime.of(11, 50)))
        assertEquals(PrayerSlot.DHUHR, t.activePrayer(LocalTime.of(15, 18)))
        assertEquals(PrayerSlot.ASR, t.activePrayer(LocalTime.of(18, 5)))
        assertEquals(PrayerSlot.MAGHRIB, t.activePrayer(LocalTime.of(19, 21)))
    }

    @Test
    fun activePrayerAfterMidnightBeforeFajr() {
        val t = jakartaTimes()
        assertEquals(PrayerSlot.ISHA, t.activePrayer(LocalTime.of(2, 0)))
    }

    @Test
    fun activePrayerBetweenSunriseAndDhuhrIsNull() {
        val t = jakartaTimes()
        assertEquals(null, t.activePrayer(LocalTime.of(7, 0)))
    }

    @Test
    fun activePrayerHighLatitudeIsNull() {
        val t = PrayerTimesCalculator.calculate(
            latitude = 70.0,
            longitude = -21.94,
            date = LocalDate.of(2026, 6, 21),
            zoneId = ZoneId.of("Atlantic/Reykjavik"),
        )
        assertEquals(null, t.activePrayer(LocalTime.of(10, 0)))
    }
}
