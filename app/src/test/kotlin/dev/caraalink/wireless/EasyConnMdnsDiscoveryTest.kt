package dev.caraalink.wireless

import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import dev.caraalink.diagnostics.DiagnosticLogger
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.net.InetAddress

class EasyConnMdnsDiscoveryTest {

    @Test
    fun serviceTypeIsEasyConnTcp() {
        assertEquals("_EasyConn._tcp.", EasyConnMdnsDiscovery.SERVICE_TYPE)
    }

    @Test
    fun resolvesServiceAndReportsHostAndPort() {
        val nsd = mock(NsdManager::class.java)
        val logger = mock(DiagnosticLogger::class.java)
        var reportedHost: String? = null
        var reportedPort: Int? = null
        val listener = EasyConnMdnsDiscovery.createListener(nsd, logger, "mDNS") { host, port ->
            reportedHost = host
            reportedPort = port
        }

        val inet = InetAddress.getByName("192.168.43.1")
        val found = mock(NsdServiceInfo::class.java)
        val resolved = mock(NsdServiceInfo::class.java)
        `when`(resolved.host).thenReturn(inet)
        `when`(resolved.port).thenReturn(5277)

        doAnswer { invocation ->
            val resolveListener = invocation.getArgument<NsdManager.ResolveListener>(1)
            resolveListener.onServiceResolved(resolved)
            null
        }.`when`(nsd).resolveService(
            org.mockito.ArgumentMatchers.any(NsdServiceInfo::class.java),
            org.mockito.ArgumentMatchers.any(NsdManager.ResolveListener::class.java),
        )

        listener.onServiceFound(found)

        assertEquals("192.168.43.1", reportedHost)
        assertEquals(5277, reportedPort)
    }
}
