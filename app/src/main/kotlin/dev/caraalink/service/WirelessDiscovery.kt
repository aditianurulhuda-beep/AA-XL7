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
@Suppress("LongParameterList")
internal class WirelessDiscovery(
    private val context: Context,
    private val wirelessLog: DiagnosticLogger,
    private val lanLinkProvider: () -> LanLink?,
    private val setLanLink: (LanLink?) -> Unit,
    private val wirelessLinkProvider: () -> WirelessLink?,
    private val setWirelessLink: (WirelessLink?) -> Unit,
    private val lanListenerFactory: () -> LanLink.Listener,
    private val wirelessListenerFactory: () -> WirelessLink.Listener,
) {
    fun restartLanScan() {
        lanLinkProvider()?.close()
        setLanLink(LanLink(context, wirelessLog, lanListenerFactory()).also { it.scan() })
    }

    fun restartWirelessScan() {
        wirelessLinkProvider()?.close()
        setWirelessLink(WirelessLink(context, wirelessLog, wirelessListenerFactory()).also { it.scan() })
    }
}
