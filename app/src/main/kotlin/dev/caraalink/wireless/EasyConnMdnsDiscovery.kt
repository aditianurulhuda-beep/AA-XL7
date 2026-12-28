package dev.caraalink.wireless

import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import dev.caraalink.diagnostics.DiagnosticLogger

/**
 * Shared mDNS discovery for the CarbitLink `_EasyConn._tcp.` service used by
 * both [LanLink] (LAN/hotspot) and [WirelessLink] (Wi-Fi Direct). The two
 * callers never run discovery at the same time (`lanMode` picks one path per
 * attempt), so this is purely a code-deduplication helper: it owns the
 * `NsdManager.DiscoveryListener` boilerplate and the `resolveService` call,
 * while the caller keeps its own `reported` guard and reachability action.
 */
object EasyConnMdnsDiscovery {
    const val SERVICE_TYPE = "_EasyConn._tcp."

    fun createListener(
        nsd: NsdManager,
        logger: DiagnosticLogger,
        logPrefix: String,
        onServiceResolved: (host: String, port: Int) -> Unit,
    ): NsdManager.DiscoveryListener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(type: String) = logger.log("$logPrefix: looking for $type")
        override fun onDiscoveryStopped(type: String) = Unit
        override fun onStartDiscoveryFailed(type: String, code: Int) =
            logger.log("$logPrefix: start failed $code")

        override fun onStopDiscoveryFailed(type: String, code: Int) = Unit
        override fun onServiceLost(s: NsdServiceInfo) = Unit
        override fun onServiceFound(s: NsdServiceInfo) {
            nsd.resolveService(s, object : NsdManager.ResolveListener {
                override fun onResolveFailed(s: NsdServiceInfo, code: Int) =
                    logger.log("$logPrefix: resolve failed $code")

                override fun onServiceResolved(s: NsdServiceInfo) {
                    val host = s.host?.hostAddress ?: return
                    logger.log("$logPrefix: '${s.serviceName}' at $host:${s.port}")
                    onServiceResolved(host, s.port)
                }
            })
        }
    }
}
