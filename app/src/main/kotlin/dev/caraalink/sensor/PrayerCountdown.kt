package dev.caraalink.sensor

import java.time.LocalTime

private const val SECONDS_PER_MINUTE = 60
private const val SECONDS_PER_HOUR = 3600
private const val HOURS_PER_DAY = 24

/**
 * Returns the first prayer or sunrise time strictly after [now], or null if none
 * remains today. Sunrise is included because the Fajr window ends at sunrise
 * (see [dev.caraalink.sensor.PrayerTimes.activePrayer]); during Fajr the
 * countdown therefore points at sunrise rather than at Dhuhr.
 */
fun nextPrayerTime(prayerTimes: PrayerTimes, now: LocalTime): LocalTime? {
    val candidates = listOfNotNull(
        prayerTimes.fajr,
        prayerTimes.sunrise,
        prayerTimes.dhuhr,
        prayerTimes.asr,
        prayerTimes.maghrib,
        prayerTimes.isha,
    ).sorted()
    return candidates.firstOrNull { it.isAfter(now) }
}

/**
 * Formats the remaining time between [now] and [next] as a short string.
 * Suffixes are parameters so callers can pass translated units from resources.
 */
fun formatPrayerCountdown(
    now: LocalTime,
    next: LocalTime,
    hourSuffix: String = "h",
    minuteSuffix: String = "m",
    lessThanMinute: String = "<1m",
): String {
    var diffSeconds = next.toSecondOfDay() - now.toSecondOfDay()
    if (diffSeconds < 0) diffSeconds += HOURS_PER_DAY * SECONDS_PER_HOUR
    val hours = diffSeconds / SECONDS_PER_HOUR
    val minutes = (diffSeconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
    return if (diffSeconds < SECONDS_PER_MINUTE) {
        lessThanMinute
    } else if (hours > 0) {
        "${hours}${hourSuffix} ${minutes}${minuteSuffix}"
    } else {
        "${minutes}${minuteSuffix}"
    }
}
