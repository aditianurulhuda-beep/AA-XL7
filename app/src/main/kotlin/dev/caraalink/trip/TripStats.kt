package dev.caraalink.trip

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.aditixl7.R

object TripStats {
    private const val PREFS = "trip_stats"
    private const val KEY_DAILY_DATE = "daily_date"
    private const val KEY_DAILY_MS = "daily_ms"
    private const val KEY_TRIP_START_ELAPSED = "trip_start_elapsed"
    private const val KEY_TRIP_BOOT = "trip_boot_count"
    private const val CHANNEL_ID = "trip_stats"
    private const val NOTIF_ID = 4242
    const val TWO_HOURS_MS = 2L * 60 * 60 * 1000
    private const val MAX_TRIP_MS = 12L * 60 * 60 * 1000

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Trip stats", NotificationManager.IMPORTANCE_DEFAULT)
                )
            }
        }
    }

    fun startTrip(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = SystemClock.elapsedRealtime()
        val existing = prefs.getLong(KEY_TRIP_START_ELAPSED, 0L)
        val boot = android.provider.Settings.Global.getInt(
            context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, 0
        )
        val existingBoot = prefs.getInt(KEY_TRIP_BOOT, -1)
        if (existing != 0L && existingBoot == boot && (now - existing) in 1..MAX_TRIP_MS) {
            return
        }
        prefs.edit().putLong(KEY_TRIP_START_ELAPSED, now).putInt(KEY_TRIP_BOOT, boot).apply()
        scheduleReminder(context, now + TWO_HOURS_MS)
    }

    fun endTrip(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val start = prefs.getLong(KEY_TRIP_START_ELAPSED, 0L)
        if (start == 0L) return
        val now = SystemClock.elapsedRealtime()
        val dur = now - start
        if (dur in 1..MAX_TRIP_MS) {
            val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            val storedDate = prefs.getString(KEY_DAILY_DATE, null)
            val base = if (storedDate == today) prefs.getLong(KEY_DAILY_MS, 0L) else 0L
            prefs.edit()
                .putString(KEY_DAILY_DATE, today)
                .putLong(KEY_DAILY_MS, base + dur)
                .apply()
        }
        prefs.edit().putLong(KEY_TRIP_START_ELAPSED, 0L).apply()
        cancelReminder(context)
    }

    fun dailyMs(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return if (prefs.getString(KEY_DAILY_DATE, null) == today) prefs.getLong(KEY_DAILY_MS, 0L) else 0L
    }

    fun showNotification(context: Context) {
        ensureChannel(context)
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_app)
            .setContentTitle("Driving time")
            .setContentText("You have been driving for 2 hours. Consider a break.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context, 0, context.packageManager.getLaunchIntentForPackage(context.packageName),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()
        val nm = NotificationManagerCompat.from(context)
        if (nm.areNotificationsEnabled()) {
            try { nm.notify(NOTIF_ID, n) } catch (_: SecurityException) { }
        }
    }

    private fun scheduleReminder(context: Context, triggerAt: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = reminderPendingIntent(context)
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
    }

    private fun cancelReminder(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(reminderPendingIntent(context))
    }

    private fun reminderPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, TripReminderReceiver::class.java)
        return PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
