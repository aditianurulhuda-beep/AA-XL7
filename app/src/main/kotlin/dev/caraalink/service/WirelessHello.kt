package dev.caraalink.service

import dev.caraalink.util.Threads

import android.os.Handler
import android.os.SystemClock
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.link.SocketTransport
import dev.caraalink.wireless.CarHello
import java.net.InetAddress

/**
 * Hello handshake side of the wireless session. Extracted from
 * [WirelessSessionController], which keeps ownership of the shared state
 * and delegates the actual sendHello call here.
 */
internal class WirelessHello(
    private val handler: Handler,
    private val wirelessLog: DiagnosticLogger,
    private val carHostProvider: () -> Pair<String, InetAddress?>?,
    private val onAttemptFailed: () -> Unit,
) {
    fun sendHello(
        host: String,
        local: InetAddress?,
        ports: List<Int> = listOf(CarHello.PORT),
    ) {
        Threads.newThread({
            val before = SocketTransport.accepted
            for (port in ports) {
                for (
                    (label, pkg) in listOf(
                        "own" to CarHello.APP_PACKAGE,
                        "carbitlink" to CarHello.CARBITLINK_PACKAGE,
                    )
                ) {
                    val answered = CarHello.send(host, local, pkg, port) { e ->
                        wirelessLog.log("hello to $host:$port failed: ${e.message}")
                    }
                    val until = SystemClock.elapsedRealtime() + HELLO_WAIT_MS
                    while (
                        SocketTransport.accepted == before &&
                        SystemClock.elapsedRealtime() < until
                    ) Thread.sleep(HELLO_POLL_MS)
                    if (SocketTransport.accepted > before) {
                        wirelessLog.log("hello answered: $label on $port (reply=$answered)")
                        return@newThread
                    }
                    wirelessLog.log("hello as $label on $port: no connect-back (reply=$answered)")
                }
            }
            // NOTE: an outbound fallback was tried here, but the head unit only
            // accepts the first session and drops outbound streams after ~3 s.
            // That produced a false "connected / AA on screen" state, so we do
            // NOT open outbound streams: only a real connect-back counts.
            handler.post {
                if (carHostProvider()?.first != host) return@post
                onAttemptFailed()
            }
        }, "car-hello").start()
    }

    private companion object {
        private const val HELLO_WAIT_MS = 3_000L
        private const val HELLO_POLL_MS = 100L
    }
}
