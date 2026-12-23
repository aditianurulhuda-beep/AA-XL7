package dev.caraalink.trip

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class TripReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        TripStats.showNotification(context)
    }
}
