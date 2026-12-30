package dev.caraalink.diagnostics

import dev.caraalink.aa.ProbeFailure
import dev.caraalink.aa.ProbeStage
import dev.caraalink.connection.ConnectionPhase
import dev.caraalink.connection.WirelessPhase
import dev.caraalink.wireless.LanNetworkMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionDoctorTest {

    private fun base() = DiagnosisInputs(
        serverRunning = true,
        aaPackageInstalled = true,
        usbMode = false,
        wireless = true,
        detectedMode = LanNetworkMode.HOTSPOT,
        bluetoothEnabled = true,
        wifiEnabled = true,
        linkPhase = ConnectionPhase.STREAMING,
        wirelessPhase = WirelessPhase.IDLE,
        aaSessionActive = true,
        aaHasReceivedVideo = true,
        aaStage = ProbeStage.OBSERVE,
        aaFailure = ProbeFailure.NONE,
        recoveryAction = null,
        secondsSinceConnect = 30,
        lastError = null,
    )

    @Test
    fun `healthy session reports ok`() {
        val result = ConnectionDoctor.diagnose(base())
        assertTrue(result.checks.none { it.status == DiagnosisStatus.FAIL })
        assertEquals(DiagnosisAction.NONE, result.primaryAction)
    }

    @Test
    fun `missing AA server points to AA settings`() {
        val result = ConnectionDoctor.diagnose(base().copy(serverRunning = false))
        val server = result.checks.first { it.id == DiagnosisCheckId.AA_SERVER }
        assertEquals(DiagnosisStatus.FAIL, server.status)
        assertEquals(DiagnosisAction.OPEN_AA_SETTINGS, result.primaryAction)
    }

    @Test
    fun `wireless not found points to retry`() {
        val result = ConnectionDoctor.diagnose(
            base().copy(
                linkPhase = ConnectionPhase.DISCONNECTED,
                wirelessPhase = WirelessPhase.NOT_FOUND,
                aaSessionActive = false,
                aaHasReceivedVideo = false,
            ),
        )
        assertEquals(DiagnosisAction.RETRY_CONNECT, result.primaryAction)
    }

    @Test
    fun `stalled video points to restart AA server`() {
        val result = ConnectionDoctor.diagnose(
            base().copy(
                aaSessionActive = true,
                aaHasReceivedVideo = false,
                secondsSinceConnect = 20,
            ),
        )
        val video = result.checks.first { it.id == DiagnosisCheckId.VIDEO }
        assertEquals(DiagnosisStatus.FAIL, video.status)
        assertTrue(result.stalled)
        assertEquals(DiagnosisAction.RESTART_AA_SERVER, result.primaryAction)
    }

    @Test
    fun `missing hotspot points to wifi settings`() {
        val result = ConnectionDoctor.diagnose(
            base().copy(detectedMode = LanNetworkMode.NONE, wifiEnabled = false),
        )
        assertEquals(DiagnosisAction.OPEN_WIFI_SETTINGS, result.primaryAction)
    }
}
