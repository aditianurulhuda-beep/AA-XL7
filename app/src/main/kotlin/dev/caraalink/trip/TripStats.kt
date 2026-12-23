package dev.caraalink.trip

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.aditixl7.R

object TripStats {
    private const val PREFS = "trip_stats"
    private const val KEY_DAILY_DATE = "daily_date"
    private const val KEY_DAILY_MS = "daily_ms"
    private const val KEY_TRIP_START = "trip_start_ms"
    private const val CHANNEL_ID = "trip_stats"
    private const val NOTIF_ID = 4242
    const val TWO_HOURS_MS = 2L * 60 * 60 * 1000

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
        if (prefs.getLong(KEY_TRIP_START, 0L) == 0L) {
            prefs.edit().putLong(KEY_TRIP_START, System.currentTimeMillis()).apply()
        }
    }

    fun endTrip(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val start = prefs.getLong(KEY_TRIP_START, 0L)
        if (start == 0L) return
        val dur = System.currentTimeMillis() - start
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val storedDate = prefs.getString(KEY_DAILY_DATE, null)
        val base = if (storedDate == today) prefs.getLong(KEY_DAILY_MS, 0L) else 0L
        prefs.edit()
            .putString(KEY_DAILY_DATE, today)
            .putLong(KEY_DAILY_MS, base + dur)
            .putLong(KEY_TRIP_START, 0L)
            .apply()
    }

    fun dailyMs(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return if (prefs.getString(KEY_DAILY_DATE, null) == today) prefs.getLong(KEY_DAILY_MS, 0L) else 0L
    }

    fun notifyTwoHours(context: Context) {
        ensureChannel(context)
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_app)
            .setContentTitle("Driving time")
            .setContentText("You have been driving for 2 hours. Consider a break.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        val nm = NotificationManagerCompat.from(context)
        if (nm.areNotificationsEnabled()) {
            try { nm.notify(NOTIF_ID, n) } catch (_: SecurityException) { }
        }
    }
}
