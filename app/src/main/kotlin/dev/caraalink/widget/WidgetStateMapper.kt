package dev.caraalink.widget

import dev.caraalink.connection.ConnectionPhase
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.connection.WirelessPhase
import dev.caraalink.service.UsbLinkForegroundService

/**
 * Hasil pemetaan logis [ConnectionSnapshot] ke tampilan widget Connect.
 * Tanpa dependensi Android/resource sehingga dapat diuji secara terisolasi.
 */
data class WidgetState(
    /** Fase tombol kanan widget. */
    val connectPhase: ConnectPhase,
    /** Apakah tombol kanan dapat ditekan (false = server belum aktif atau BT off untuk aksi LAN). */
    val connectEnabled: Boolean,
    /** Aksi yang akan dikirim saat tombol kanan ditekan (null jika disabled). */
    val connectAction: String?,
)

/** Fase tombol kanan widget. */
enum class ConnectPhase {
    /** Link aktif (STREAMING) — tampilkan "Disconnect", bg primary. */
    CONNECTED,
    /** Upaya koneksi sedang berjalan (SEARCHING/CONNECTING/RECONNECTING) — tampilkan "Searching…", bg searching. */
    SEARCHING,
    /** Tidak ada link aktif — tampilkan "Connect", bg secondary. */
    DISCONNECTED,
    /** AA server belum aktif — tombol tidak dapat ditekan, bg disabled. */
    DISABLED,
    /**
     * Koneksi wireless (LAN) butuh Bluetooth, sama seperti prasyarat di main app.
     * Tombol dinonaktifkan saat Bluetooth mati; aksi START_LAN tidak akan dikirim.
     */
    BLUETOOTH_OFF,
}

/**
 * Memetakan [ConnectionSnapshot] ke [WidgetState].
 *
 * Aturan tombol kanan:
 * - Jika AA server belum aktif → DISABLED (aksi null, bg disabled). Tombol
 *   tidak dapat memicu koneksi karena server belum siap.
 * - Jika AA server aktif dan aksi yang dibutuhkan START_LAN (koneksi wireless)
 *   tapi Bluetooth mati → BLUETOOTH_OFF (nonaktif). Ini sejalan prasyarat di
 *   alur utama Home; tombol disconnect/search (aksi STOP) tidak butuh BT dan
 *   tetap aktif.
 * - Jika AA server aktif:
 *   - phase == STREAMING → CONNECTED (aksi STOP)
 *   - wireless ∈ {SEARCHING, CONNECTING, RECONNECTING} → SEARCHING (aksi STOP)
 *   - Selain itu → DISCONNECTED (aksi START_LAN)
 *
 * Tombol kiri (AA Server) selalu sama: teks "AA Server", bg primary, redirect ke pengaturan Android Auto.
 */
object WidgetStateMapper {
    fun from(
        snapshot: ConnectionSnapshot,
        serverRunning: Boolean,
        bluetoothEnabled: Boolean,
    ): WidgetState {
        // Jika AA server belum aktif, tombol connect tidak dapat ditekan.
        if (!serverRunning) {
            return WidgetState(ConnectPhase.DISABLED, false, null)
        }

        val isStreaming = snapshot.phase == ConnectionPhase.STREAMING
        val isSearching =
            snapshot.wireless in
                listOf(WirelessPhase.SEARCHING, WirelessPhase.CONNECTING, WirelessPhase.RECONNECTING)

        val connectPhase = when {
            isStreaming -> ConnectPhase.CONNECTED
            isSearching -> ConnectPhase.SEARCHING
            else -> ConnectPhase.DISCONNECTED
        }

        val connectAction = when (connectPhase) {
            ConnectPhase.CONNECTED, ConnectPhase.SEARCHING -> UsbLinkForegroundService.ACTION_STOP
            ConnectPhase.DISCONNECTED -> UsbLinkForegroundService.ACTION_START_LAN
            ConnectPhase.DISABLED, ConnectPhase.BLUETOOTH_OFF -> null
        }

        // Koneksi wireless (START_LAN) butuh Bluetooth; tombol disable sampai BT hidup.
        // Aksi STOP (disconnect/search) tidak butuh BT dan tetap tersedia.
        val gatedOff = connectAction == UsbLinkForegroundService.ACTION_START_LAN && !bluetoothEnabled
        return WidgetState(
            connectPhase = if (gatedOff) ConnectPhase.BLUETOOTH_OFF else connectPhase,
            connectEnabled = !gatedOff,
            connectAction = if (gatedOff) null else connectAction,
        )
    }
}
