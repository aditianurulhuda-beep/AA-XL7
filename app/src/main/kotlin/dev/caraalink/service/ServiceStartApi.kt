package dev.caraalink.service

/**
 * Picks the start API used to hand an action to [UsbLinkForegroundService].
 *
 * [ACTION_STOP] and [ACTION_STANDBY_OFF] tear the service down immediately and
 * never call [android.app.Service.startForeground], so starting them with
 * [android.content.Context.startForegroundService] trips the system watchdog:
 * the caller fails with
 * [android.app.RemoteServiceException.ForegroundServiceDidNotStartInTimeException]
 * (the widget Disconnect crashed the app this way). Every other action either
 * declares a foreground type or must stay alive, so it needs the foreground
 * start.
 */
object ServiceStartApi {
    fun requiresForeground(action: String): Boolean =
        action != UsbLinkForegroundService.ACTION_STOP &&
            action != UsbLinkForegroundService.ACTION_STANDBY_OFF
}
