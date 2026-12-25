package dev.caraalink.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Membaca rotation vector (sensor terfusi, seperti Google Maps) dan menyediakan
 * heading kompas (0..360, 0° = Utara). Rotation vector menggabungkan
 * accelerometer, gyroscope dan magnetometer, sehingga heading lebih halus dan
 * stabil dibanding membaca magnetometer + accelerometer mentah.
 *
 * Heading dihitung dari orientasi terfusi, sehingga stabil saat ponsel
 * dimiringkan (pitch). Saat sumbu X perangkat hampir vertikal (ponsel di
 * sisinya) arah maju di bidang Y-Z ~0; sampel seperti itu dilewati agar
 * needle tidak snap ke Utara, dan heading sebelumnya dipertahankan.
 *
 * Pemanggil memegang start/stop (sama seperti SpeedProvider dan GyroSensor).
 */
/**
 * @param smoothingFactor low-pass factor in 0..1 (1 = no smoothing); default 0.3.
 * @param deadbandDegrees deadband in degrees; the displayed heading is held until
 *   the smoothed change exceeds this threshold, so small magnetometer jitter does
 *   not move the needle. default 1.0.
 */
class CompassSensor(
    private val context: Context,
    smoothingFactor: Float = CompassFilter.DEFAULT_SMOOTHING_FACTOR,
    deadbandDegrees: Float = CompassFilter.DEFAULT_DEADBAND_DEGREES,
) {

    private val _heading = MutableStateFlow(0f)
    val heading: StateFlow<Float> = _heading.asStateFlow()
    private val _accuracy = MutableStateFlow<Int?>(null)
    /** Status akurasi sensor (konstanta `SensorManager.SENSOR_STATUS_*`), null sebelum dilaporkan. */
    val accuracy: StateFlow<Int?> = _accuracy.asStateFlow()
    private val filter = CompassFilter(smoothingFactor, deadbandDegrees)

    private val sensorManager: SensorManager by lazy {
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }

    private val rotationVectorSensor: Sensor? by lazy {
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    }

    private var sensorEventListener: SensorEventListener? = null
    private var registered = false

    fun start() {
        if (registered) return
        val sensor = rotationVectorSensor
        if (sensor == null) {
            Log.w(TAG, "TYPE_ROTATION_VECTOR sensor not available; compass disabled")
            return
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
                applyOrientation(event.values, displayRotation(context))
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
                if (sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    _accuracy.value = accuracy
                }
            }
        }
        sensorEventListener = listener
        registered = sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        if (!registered) {
            sensorEventListener = null
            Log.w(TAG, "Failed to register TYPE_ROTATION_VECTOR listener; compass disabled")
        }
    }

    /**
     * Hitung heading dari rotation vector (quaternion) pada orientasi layar
     * [rotation], lalu perbarui StateFlow. Sampel dengan sumbu X perangkat
     * hampir vertikal dilewati agar heading sebelumnya dipertahankan.
     */
    internal fun applyOrientation(values: FloatArray, rotation: Int) {
        val rotationMatrix = FloatArray(ROTATION_MATRIX_SIZE)
        SensorManager.getRotationMatrixFromVector(rotationMatrix, values)
        val displayMatrix = remapToDisplay(rotationMatrix, rotation)
        // Sumbu X perangkat hampir vertikal (ponsel di sisinya): arah maju di
        // bidang Y-Z ~0, jadi pertahankan heading sebelumnya agar tidak snap ke Utara.
        if (hasUsableHeading(displayMatrix)) {
            _heading.value = filter.update(headingFromRotationMatrix(displayMatrix))
        }
    }

    fun stop() {
        sensorEventListener?.let { sensorManager.unregisterListener(it) }
        sensorEventListener = null
        registered = false
        filter.reset()
        _heading.value = 0f
        _accuracy.value = null
    }

    private companion object {
        const val TAG = "CompassSensor"
        const val ROTATION_MATRIX_SIZE = 16
    }
}
