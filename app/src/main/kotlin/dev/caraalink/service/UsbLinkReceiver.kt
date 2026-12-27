package dev.caraalink.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.Handler
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat

/**
 * The service's passive [BroadcastReceiver]s:
 *
 * - USB accessory detach: stop after a 30s grace window unless the cable is
 *   re-attached first ([cancelDetachStop] is called by the starter on a fresh
 *   connect request).
 * - Screen/lock events: diagnostics logging only; the decoded feed keeps
 *   running while the phone is locked.
 * - Media-button/AVRCP keys: passive research capture for steering-wheel
 *   next/prev behaviour.
 *
 * Extracted from [UsbLinkForegroundService] so the service stays focused on
 * lifecycle/session orchestration.
 */
internal class UsbLinkReceiver(
    private val context: Context,
    private val handler: Handler,
    private val log: (String) -> Unit,
    private val phoneLog: (String) -> Unit,
    private val mediaLog: (String) -> Unit,
    private val onDetachExpired: () -> Unit,
) {
    private var detachStopRunnable: Runnable? = null

    fun register() {
        context.registerReceiver(
            screenReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
        )
        // Passive capture for research; priority 0 so we don't steal keys from
        // the active media session.
        val mediaFilter = IntentFilter(Intent.ACTION_MEDIA_BUTTON)
        ContextCompat.registerReceiver(
            context,
            mediaButtonReceiver,
            mediaFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        ContextCompat.registerReceiver(
            context,
            detachReceiver,
            IntentFilter(UsbManager.ACTION_USB_ACCESSORY_DETACHED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    fun unregister() {
        runCatching { context.unregisterReceiver(detachReceiver) }
        runCatching { context.unregisterReceiver(screenReceiver) }
        runCatching { context.unregisterReceiver(mediaButtonReceiver) }
        cancelDetachStop()
    }

    /** Cancels a pending detach grace timer (e.g. the cable was re-attached). */
    fun cancelDetachStop() {
        detachStopRunnable?.let { handler.removeCallbacks(it) }
        detachStopRunnable = null
    }

    private val detachReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            log("USB_ACCESSORY_DETACHED -- stopping in 30s unless reattached")
            cancelDetachStop()
            val runnable = Runnable {
                log("detachStopRunnable: still unplugged after 30s, stopping")
                onDetachExpired()
            }
            detachStopRunnable = runnable
            handler.postDelayed(runnable, DETACH_STOP_DELAY_MS)
        }
    }

    // Testers report car blackouts on screen lock; this puts the lock next to
    // them in the log. The decoded feed stays live and the private car display
    // keeps the keyguard off the car screen; do not freeze or restart the
    // decoder here, or maps would stop updating while the phone is locked.
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // Screen/lock events are logged for diagnostics only.
            phoneLog(intent.action.orEmpty().substringAfterLast('.'))
        }
    }

    // Passive research capture: log Bluetooth AVRCP / media-button key events so
    // steering-wheel next/prev behaviour can be analysed from tester logs.
    private val mediaButtonReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_MEDIA_BUTTON) return
            val event = IntentCompat.getParcelableExtra(
                intent,
                Intent.EXTRA_KEY_EVENT,
                KeyEvent::class.java,
            ) ?: return
            val codeName = when (event.keyCode) {
                KeyEvent.KEYCODE_MEDIA_NEXT -> "MEDIA_NEXT"
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "MEDIA_PREVIOUS"
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                KeyEvent.KEYCODE_MEDIA_PLAY,
                KeyEvent.KEYCODE_MEDIA_PAUSE,
                -> "MEDIA_PLAY_PAUSE"
                KeyEvent.KEYCODE_MEDIA_STOP -> "MEDIA_STOP"
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> "MEDIA_FF"
                KeyEvent.KEYCODE_MEDIA_REWIND -> "MEDIA_REWIND"
                else -> "KEY_${event.keyCode}"
            }
            mediaLog(
                "avrcp $codeName action=${event.action} repeat=${event.repeatCount} " +
                    "downTime=${event.downTime}",
            )
        }
    }

    private companion object {
        const val DETACH_STOP_DELAY_MS = 30_000L
    }
}
