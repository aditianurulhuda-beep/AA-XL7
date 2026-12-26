package dev.caraalink.service

import dev.caraalink.settings.StandbySettings

import android.content.Context

import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.connection.ConnectionStateHolder

/**
 * Arms and disarms standby mode for the foreground service.
 *
 * Extracted from [UsbLinkForegroundService] so the preference writes, foreground
 * policy, watcher registration and Quick Settings tile sync stay in one small
 * place instead of being inlined in the service's command handler.
 */
internal class StandbyArming(
    private val context: Context,
    private val setStandbyMode: (Boolean) -> Unit,
    private val isStandbyMode: () -> Boolean,
    private val foregroundPolicy: ForegroundTypePolicy,
    private val standbyWatcher: StandbyWatcher,
    private val statusNotifier: FgsStatusNotifier,
) {
    fun enable() {
        setStandbyMode(true)
        StandbySettings.setStandbyEnabled(context, true)
        // Arming standby is an explicit user decision (tile tap): refill the
        // per-network attempt budget for every entry path, including the
        // ACTION_STOP exit which never passes through disable().
        StandbySettings.setStandbyFailures(context, 0)
        foregroundPolicy.startSession(wireless = true)
        standbyWatcher.register()
        if (isStandbyMode()) standbyWatcher.maybeTrigger()
        // No snapshot change may follow (trigger waits), so sync the tile explicitly.
        statusNotifier.resetQsTileKey()
        statusNotifier.syncQsTile(ConnectionStateHolder.snapshot)
    }

    fun disable() {
        setStandbyMode(false)
        StandbySettings.setStandbyEnabled(context, false)
        // Explicitly leaving standby resets the per-network attempt budget:
        // re-arming is a fresh user decision.
        StandbySettings.setStandbyFailures(context, 0)
        standbyWatcher.unregister()
        statusNotifier.resetQsTileKey()
        statusNotifier.syncQsTile(ConnectionStateHolder.snapshot)
    }
}
