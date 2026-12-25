package dev.caraalink.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Membaca rotation vector telepon dan menyediakan tilt layar dalam derajat:
 * - [tiltLr]: tilt kiri-kanan (roll). Negatif = kiri, positif = kanan.
 * - [tiltFb]: tilt depan-belakang (pitch). Negatif = depan, positif = belakang.
 *
 * Sumbu sensor di-remap ke orientasi layar lebih dulu sehingga perilaku tilt
 * sama di portrait maupun landscape.
 *
 * Pemanggil memegang start/stop (sama seperti SpeedProvider).
 * [zero] menyimpan orientasi saat ini sebagai baseline; setelahnya tilt
 * dihitung relatif terhadap baseline agar bekerja di orientasi pemasangan
 * apa pun (mis. holder dashboard).
 */
/**
 * Reads the phone rotation vector and exposes screen tilt in degrees.
 *
 * @param smoothingFactor low-pass factor in 0..1 (1 = no smoothing).
 * @param deadbandDegrees per-axis deadband in degrees; the displayed tilt is held
 *   until the change in either roll or pitch exceeds this threshold, so small
 *   jitter does not move the indicator. 0 = no deadband (every sample updates).
 */
class GyroSensor(
    private val context: Context,
    private val smoothingFactor: Float = 1f,
    private val deadbandDegrees: Float = 0f,
) {
    init {
        require(smoothingFactor in 0f..1f) { "smoothingFactor must be in 0..1" }
        require(deadbandDegrees >= 0f) { "deadbandDegrees must be >= 0" }
    }

    private val _tiltLr = MutableStateFlow(0f)
    private val _tiltFb = MutableStateFlow(0f)

    val tiltLr: StateFlow<Float> = _tiltLr.asStateFlow()
    val tiltFb: StateFlow<Float> = _tiltFb.asStateFlow()

    private val sensorManager: SensorManager by lazy {
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }

    private val rotationVectorSensor: Sensor? by lazy {
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    }

    private var sensorEventListener: SensorEventListener? = null
    private var registered = false

    @Volatile
    private var baselineTilt: Tilt? = null

    @Volatile
    private var smoothedTilt: Tilt? = null

    /** Nilai tampilan terakhir setelah diterapkan deadband; null sebelum ada sampel. */
    @Volatile
    private var displayedTilt: Tilt? = null

    fun start() {
        if (registered) return
        val sensor = rotationVectorSensor ?: return
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
                applyOrientation(event.values, displayRotation(context))
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        sensorEventListener = listener
        registered = sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        if (!registered) sensorEventListener = null
    }

    /** Simpan orientasi saat ini sebagai titik nol. */
    fun zero() {
        // Baseline akan diisi pada pembacaan sensor berikutnya.
        pendingZero = true
        displayedTilt = null
    }

    @Volatile
    private var pendingZero = false

    /** Hitung orientasi dari rotation vector dan perbarui kedua tilt. */
    internal fun applyOrientation(values: FloatArray, rotation: Int) {
        val rotationMatrix = FloatArray(ROTATION_MATRIX_SIZE)
        SensorManager.getRotationMatrixFromVector(rotationMatrix, values)
        val displayMatrix = remapToDisplay(rotationMatrix, rotation)

        val current = gravityTilt(displayMatrix)
        if (pendingZero) {
            pendingZero = false
            baselineTilt = current
            smoothedTilt = null
            displayedTilt = null
        }

        val base = baselineTilt
        if (base == null) {
            // Sebelum zero: tampilkan tilt absolut berbasis gravitasi.
            updateTilt(current)
            return
        }

        // Relatif terhadap baseline: selisih sudut roll/pitch gravitasi.
        // Heading/yaw tidak memengaruhi gravitasi di koordinat perangkat, jadi
        // condong maju-mundur murni tidak menghasilkan roll tambahan.
        updateTilt(
            Tilt(
                roll = wrapDegrees(current.roll - base.roll),
                pitch = wrapDegrees(current.pitch - base.pitch),
            ),
        )
    }

    private fun gravityTilt(rotationMatrix: FloatArray): Tilt {
        val gx = rotationMatrix[INDEX_GRAVITY_X]
        val gy = rotationMatrix[INDEX_GRAVITY_Y]
        val gz = rotationMatrix[INDEX_GRAVITY_Z]
        // Roll diukur di bidang layar (sumbu X vs bidang Y-Z) agar bebas dari pitch
        // untuk semua kemiringan holder; miring ke kanan = roll positif.
        val screenPlane = kotlin.math.hypot(gy.toDouble(), gz.toDouble())
        val roll = -Math.toDegrees(kotlin.math.atan2(gx.toDouble(), screenPlane)).toFloat()
        // Layar makin menghadap ke atas (condong depan / mobil turunan) = pitch negatif
        // agar horizon bergerak ke ground (cokelat), bukan ke sky (biru).
        val safeGy = if (kotlin.math.abs(gy) < MIN_GZ) (if (gy >= 0f) MIN_GZ else -MIN_GZ) else gy
        val pitch = -Math.toDegrees(kotlin.math.atan2(gz.toDouble(), safeGy.toDouble())).toFloat()
        return Tilt(roll, pitch)
    }

    private fun updateTilt(tilt: Tilt) {
        if (!tilt.pitch.isFinite() || !tilt.roll.isFinite()) return
        val previous = smoothedTilt
        val filtered = if (previous == null || smoothingFactor >= 1f) {
            tilt
        } else {
            // Low-pass filter: pergerakan kecil dihaluskan agar tidak gojek.
            Tilt(
                roll = previous.roll + (tilt.roll - previous.roll) * smoothingFactor,
                pitch = previous.pitch + (tilt.pitch - previous.pitch) * smoothingFactor,
            )
        }
        smoothedTilt = filtered

        // Deadband: tahan nilai tampilan sampai perubahan melampaui ambang,
        // sehingga jitter kecil tidak menggerakkan indikator.
        val prevDisplayed = displayedTilt
        val exceedsDeadband = prevDisplayed == null || deadbandDegrees <= 0f ||
            kotlin.math.abs(filtered.roll - prevDisplayed.roll) >= deadbandDegrees ||
            kotlin.math.abs(filtered.pitch - prevDisplayed.pitch) >= deadbandDegrees
        if (exceedsDeadband) {
            displayedTilt = filtered
            _tiltLr.value = filtered.roll.coerceIn(-MAX_TILT, MAX_TILT)
            _tiltFb.value = filtered.pitch.coerceIn(-MAX_TILT, MAX_TILT)
        }
    }

    private fun wrapDegrees(degrees: Float): Float {
        val wrapped = degrees % FULL_CIRCLE
        return when {
            wrapped > HALF_CIRCLE -> wrapped - FULL_CIRCLE
            wrapped < -HALF_CIRCLE -> wrapped + FULL_CIRCLE
            else -> wrapped
        }
    }

    private data class Tilt(val roll: Float, val pitch: Float)

    fun stop() {
        sensorEventListener?.let { sensorManager.unregisterListener(it) }
        sensorEventListener = null
        registered = false
        pendingZero = false
        smoothedTilt = null
        displayedTilt = null
        _tiltLr.value = 0f
        _tiltFb.value = 0f
    }

    private companion object {
        const val ROTATION_MATRIX_SIZE = 9
        const val INDEX_GRAVITY_X = 6
        const val INDEX_GRAVITY_Y = 7
        const val INDEX_GRAVITY_Z = 8
        const val MIN_GZ = 0.1f
        const val MAX_TILT = 90f
        const val FULL_CIRCLE = 360f
        const val HALF_CIRCLE = 180f
    }
}
