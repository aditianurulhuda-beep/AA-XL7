package dev.caraalink.diagnostics

import dev.caraalink.aa.ProbeFailure
import dev.caraalink.aa.RecoveryAction
import dev.caraalink.connection.ConnectionPhase
import dev.caraalink.connection.WirelessPhase
import dev.caraalink.wireless.LanNetworkMode

/**
 * Pure self-diagnosis for the link and the Android Auto session.
 *
 * Takes a snapshot of facts (prerequisites, link phase, AA probe state) and
 * returns a list of checks plus one primary action the driver should take.
 * No Android I/O, no clocks beyond the supplied [DiagnosisInputs.secondsSinceConnect],
 * so it can be unit-tested on the JVM.
 */
data class DiagnosisInputs(
    val serverRunning: Boolean,
    val aaPackageInstalled: Boolean,
    val usbMode: Boolean,
    val wireless: Boolean,
    val detectedMode: LanNetworkMode,
    val bluetoothEnabled: Boolean,
    val wifiEnabled: Boolean,
    val linkPhase: ConnectionPhase,
    val wirelessPhase: WirelessPhase,
    val aaSessionActive: Boolean,
    val aaHasReceivedVideo: Boolean,
    val aaFailure: ProbeFailure,
    val recoveryAction: RecoveryAction?,
    val secondsSinceConnect: Int,
)

enum class DiagnosisStatus { OK, WARN, FAIL }

enum class DiagnosisCheckId {
    AA_PACKAGE,
    AA_SERVER,
    NETWORK_MODE,
    BLUETOOTH,
    WIFI,
    LINK,
    AA_SESSION,
    VIDEO,
}

data class DiagnosisCheck(val id: DiagnosisCheckId, val status: DiagnosisStatus)

enum class DiagnosisAction {
    OPEN_AA_SETTINGS,
    OPEN_WIFI_SETTINGS,
    OPEN_BLUETOOTH_SETTINGS,
    RETRY_CONNECT,
    RESTART_AA_SERVER,
    SEND_LOGS,
    WAIT,
    NONE,
}

data class DiagnosisResult(
    val checks: List<DiagnosisCheck>,
    val primaryAction: DiagnosisAction,
    val stalled: Boolean,
)

object ConnectionDoctor {

    const val VIDEO_STALL_SECONDS = 15

    fun diagnose(input: DiagnosisInputs): DiagnosisResult {
        val stalled = isStalled(input)
        val checks = buildChecks(input, stalled)
        val action = primaryAction(input, stalled)
        return DiagnosisResult(checks, action, stalled)
    }

    private fun isStalled(input: DiagnosisInputs): Boolean =
        (input.aaSessionActive && !input.aaHasReceivedVideo &&
            input.secondsSinceConnect >= VIDEO_STALL_SECONDS) ||
            input.recoveryAction is RecoveryAction.NotifyUser

    private fun buildChecks(input: DiagnosisInputs, stalled: Boolean): List<DiagnosisCheck> {
        val checks = mutableListOf<DiagnosisCheck>()
        checks += DiagnosisCheck(
            DiagnosisCheckId.AA_PACKAGE,
            if (input.aaPackageInstalled) DiagnosisStatus.OK else DiagnosisStatus.FAIL,
        )
        checks += DiagnosisCheck(
            DiagnosisCheckId.AA_SERVER,
            if (input.serverRunning) DiagnosisStatus.OK else DiagnosisStatus.FAIL,
        )
        if (input.wireless && !input.usbMode) {
            checks += wirelessChecks(input)
        }
        checks += DiagnosisCheck(DiagnosisCheckId.LINK, linkStatus(input))
        checks += DiagnosisCheck(DiagnosisCheckId.AA_SESSION, sessionStatus(input))
        checks += DiagnosisCheck(DiagnosisCheckId.VIDEO, videoStatus(input, stalled))
        return checks
    }

    private fun wirelessChecks(input: DiagnosisInputs): List<DiagnosisCheck> = listOf(
        DiagnosisCheck(
            DiagnosisCheckId.NETWORK_MODE,
            if (input.detectedMode != LanNetworkMode.NONE) DiagnosisStatus.OK else DiagnosisStatus.FAIL,
        ),
        DiagnosisCheck(
            DiagnosisCheckId.BLUETOOTH,
            if (input.bluetoothEnabled) DiagnosisStatus.OK else DiagnosisStatus.FAIL,
        ),
        DiagnosisCheck(
            DiagnosisCheckId.WIFI,
            // In hotspot mode the phone hosts the network on its own radio;
            // the Wi-Fi "client" toggle reads as off even though the link is
            // up, so that state is normal and must not be flagged as a problem.
            if (input.detectedMode == LanNetworkMode.HOTSPOT || input.wifiEnabled) {
                DiagnosisStatus.OK
            } else {
                DiagnosisStatus.FAIL
            },
        ),
    )

    private fun linkStatus(input: DiagnosisInputs): DiagnosisStatus = when {
        input.wirelessPhase == WirelessPhase.SEARCHING ||
            input.wirelessPhase == WirelessPhase.CONNECTING ||
            input.wirelessPhase == WirelessPhase.RECONNECTING -> DiagnosisStatus.OK
        input.wirelessPhase == WirelessPhase.NOT_FOUND ||
            input.wirelessPhase == WirelessPhase.FAILED ||
            input.wirelessPhase == WirelessPhase.WIFI_OFF -> DiagnosisStatus.FAIL
        input.linkPhase == ConnectionPhase.ATTACHED ||
            input.linkPhase == ConnectionPhase.SNIFFING ||
            input.linkPhase == ConnectionPhase.STREAMING -> DiagnosisStatus.OK
        input.linkPhase == ConnectionPhase.DISCONNECTED ||
            input.linkPhase == ConnectionPhase.ERROR -> DiagnosisStatus.FAIL
        else -> DiagnosisStatus.WARN
    }

    private fun sessionStatus(input: DiagnosisInputs): DiagnosisStatus = when {
        input.aaSessionActive -> DiagnosisStatus.OK
        input.linkPhase == ConnectionPhase.STREAMING -> DiagnosisStatus.WARN
        input.wirelessPhase == WirelessPhase.CONNECTING -> DiagnosisStatus.WARN
        input.wirelessPhase == WirelessPhase.SEARCHING -> DiagnosisStatus.WARN
        else -> DiagnosisStatus.FAIL
    }

    private fun videoStatus(input: DiagnosisInputs, stalled: Boolean): DiagnosisStatus = when {
        !input.aaSessionActive -> DiagnosisStatus.WARN
        input.aaHasReceivedVideo -> DiagnosisStatus.OK
        stalled -> DiagnosisStatus.FAIL
        else -> DiagnosisStatus.WARN
    }

    private fun primaryAction(input: DiagnosisInputs, stalled: Boolean): DiagnosisAction {
        val linkFailed = input.wirelessPhase == WirelessPhase.NOT_FOUND ||
            input.wirelessPhase == WirelessPhase.FAILED ||
            input.linkPhase == ConnectionPhase.DISCONNECTED ||
            input.linkPhase == ConnectionPhase.ERROR
        val wedgeFailure = input.aaFailure != ProbeFailure.NONE && input.aaFailure.isWedge
        val wireless = wirelessAction(input)
        return when {
            !input.aaPackageInstalled -> DiagnosisAction.OPEN_AA_SETTINGS
            !input.serverRunning -> DiagnosisAction.OPEN_AA_SETTINGS
            wireless != null -> wireless
            linkFailed -> DiagnosisAction.RETRY_CONNECT
            stalled -> DiagnosisAction.RESTART_AA_SERVER
            wedgeFailure -> DiagnosisAction.SEND_LOGS
            else -> DiagnosisAction.NONE
        }
    }

    private fun wirelessAction(input: DiagnosisInputs): DiagnosisAction? {
        if (!input.wireless || input.usbMode) return null
        return when {
            input.detectedMode == LanNetworkMode.NONE -> DiagnosisAction.OPEN_WIFI_SETTINGS
            !input.bluetoothEnabled -> DiagnosisAction.OPEN_BLUETOOTH_SETTINGS
            // Only treat a disabled Wi-Fi client as actionable in Wi-Fi client
            // mode; in hotspot mode the client radio is expected to be off.
            (!input.wifiEnabled && input.detectedMode != LanNetworkMode.HOTSPOT) ->
                DiagnosisAction.OPEN_WIFI_SETTINGS
            else -> null
        }
    }
}
