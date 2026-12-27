package dev.caraalink.service

import android.content.Context
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.wireless.LanLink
import dev.caraalink.wireless.WirelessLink

/**
 * Discovery side of the wireless session: (re)starting Wi-Fi Direct / LAN
 * scans. Extracted from [WirelessSessionController], which keeps ownership of
 * the shared state (link instances) and delegates scan (re)start here.
 */

/** The LAN half of [WirelessDiscovery]'s collaborators. */
internal class LanDeps(
    val context: Context,
    val wirelessLog: DiagnosticLogger,
    val lanLinkProvider: () -> LanLink?,
    val setLanLink: (LanLink?) -> Unit,
    val lanListenerFactory: () -> LanLink.Listener,
)

/** The Wi-Fi Direct half of [WirelessDiscovery]'s collaborators. */
internal class WirelessDeps(
    val wirelessLinkProvider: () -> WirelessLink?,
    val setWirelessLink: (WirelessLink?) -> Unit,
    val wirelessListenerFactory: () -> WirelessLink.Listener,
)

internal class WirelessDiscovery(
    private val lan: LanDeps,
    private val wireless: WirelessDeps,
) {
    fun restartLanScan() {
        lan.lanLinkProvider()?.close()
        lan.setLanLink(LanLink(lan.context, lan.wirelessLog, lan.lanListenerFactory()).also { it.scan() })
    }

    fun restartWirelessScan() {
        wireless.wirelessLinkProvider()?.close()
        wireless.setWirelessLink(
            WirelessLink(lan.context, lan.wirelessLog, wireless.wirelessListenerFactory()).also { it.scan() },
        )
    }
}

