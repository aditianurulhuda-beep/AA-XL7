package dev.caraalink.trip

import android.app.AlarmManager
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TripStatsTest {

    private val context = RuntimeEnvironment.getApplication()
    private val prefs get() = context.getSharedPreferences("trip_stats", Context.MODE_PRIVATE)

    @Before
    fun setUp() {
        prefs.edit().clear().apply()
        ShadowAlarmManager.reset()
    }

    @Test
    fun freshStartStoresNowAndBootAndSchedulesTwoHours() {
        TripStats.startTrip(context, nowElapsed = 1_000L, bootCount = 7)

        assertEquals(1_000L, prefs.getLong("trip_start_elapsed", 0L))
        assertEquals(7, prefs.getInt("trip_boot_count", -1))
        val alarm = Shadows.shadowOf(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
            .nextScheduledAlarm
        assertEquals(AlarmManager.ELAPSED_REALTIME_WAKEUP, alarm.type)
        assertEquals(1_000L + TripStats.TWO_HOURS_MS, alarm.triggerAtTime)
    }

    @Test
    fun resumedTripKeepsExistingStartAndReschedulesFromIt() {
        prefs.edit()
            .putLong("trip_start_elapsed", 1_000L)
            .putInt("trip_boot_count", 7)
            .apply()

        TripStats.startTrip(context, nowElapsed = 5_000L, bootCount = 7)

        assertEquals(1_000L, prefs.getLong("trip_start_elapsed", 0L))
        val alarm = Shadows.shadowOf(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
            .nextScheduledAlarm
        assertEquals(1_000L + TripStats.TWO_HOURS_MS, alarm.triggerAtTime)
    }

    @Test
    fun staleTripOlderThanMaxStartsFresh() {
        prefs.edit()
            .putLong("trip_start_elapsed", 1_000L)
            .putInt("trip_boot_count", 7)
            .apply()

        val now = 1_000L + TripStats.MAX_TRIP_MS + 1
        TripStats.startTrip(context, nowElapsed = now, bootCount = 7)

        assertEquals(now, prefs.getLong("trip_start_elapsed", 0L))
        val alarm = Shadows.shadowOf(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
            .nextScheduledAlarm
        assertEquals(now + TripStats.TWO_HOURS_MS, alarm.triggerAtTime)
    }

    @Test
    fun changedBootCountStartsFresh() {
        prefs.edit()
            .putLong("trip_start_elapsed", 1_000L)
            .putInt("trip_boot_count", 7)
            .apply()

        TripStats.startTrip(context, nowElapsed = 2_000L, bootCount = 8)

        assertEquals(2_000L, prefs.getLong("trip_start_elapsed", 0L))
        assertEquals(8, prefs.getInt("trip_boot_count", -1))
    }

    @Test
    fun clockResetStartsFresh() {
        prefs.edit()
            .putLong("trip_start_elapsed", 5_000L)
            .putInt("trip_boot_count", 7)
            .apply()

        TripStats.startTrip(context, nowElapsed = 1_000L, bootCount = 7)

        assertEquals(1_000L, prefs.getLong("trip_start_elapsed", 0L))
    }

    @Test
    fun endTripClearsStartAndCancelsReminder() {
        TripStats.startTrip(context, nowElapsed = 1_000L, bootCount = 7)
        TripStats.endTrip(context)

        assertEquals(0L, prefs.getLong("trip_start_elapsed", 0L))
        assertEquals(-1, prefs.getInt("trip_boot_count", 0))
        val alarms = Shadows.shadowOf(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
            .scheduledAlarms
        assertEquals(0, alarms.size)
    }
}