package dev.caraalink.sensor

import java.time.LocalTime

/** Returns the first prayer time strictly after [now], or null if none remains today. */
fun nextPrayerTime(prayerTimes: PrayerTimes, now: LocalTime): LocalTime? {
    val candidates = listOfNotNull(
        prayerTimes.fajr,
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
@Suppress("MagicNumber")
fun formatPrayerCountdown(
    now: LocalTime,
    next: LocalTime,
    hourSuffix: String = "h",
    minuteSuffix: String = "m",
    lessThanMinute: String = "<1m",
): String {
    var diffSeconds = next.toSecondOfDay() - now.toSecondOfDay()
    if (diffSeconds < 0) diffSeconds += 24 * 3600
    val hours = diffSeconds / 3600
    val minutes = (diffSeconds % 3600) / 60
    return if (diffSeconds < 60) {
        lessThanMinute
    } else if (hours > 0) {
        "${hours}${hourSuffix} ${minutes}${minuteSuffix}"
    } else {
        "${minutes}${minuteSuffix}"
    }
}
