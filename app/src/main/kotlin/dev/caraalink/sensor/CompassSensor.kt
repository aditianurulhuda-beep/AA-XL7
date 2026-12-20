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
 * Membaca rotation vector (sensor terfusi, seperti Google Maps) dan menyediakan
 * heading kompas (0..360, 0° = Utara). Rotation vector menggabungkan
 * accelerometer, gyroscope dan magnetometer, sehingga heading lebih halus dan
 * stabil dibanding membaca magnetometer + accelerometer mentah, dan tetap
 * benar saat ponsel dimiringkan.
 *
 * Pemanggil memegang start/stop (sama seperti SpeedProvider dan GyroSensor).
 */
class CompassSensor(private val context: Context) {

    private val _heading = MutableStateFlow(0f)
    val heading: StateFlow<Float> = _heading.asStateFlow()
    private val filter = CompassFilter()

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
        val sensor = rotationVectorSensor ?: return
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
                applyOrientation(event.values, displayRotation(context))
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        sensorEventListener = listener
        registered = sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        if (!registered) sensorEventListener = null
    }

    /**
     * Hitung heading dari rotation vector (quaternion) pada orientasi layar
     * [rotation], lalu perbarui StateFlow. Nilai yang tidak usable (sumbu X
     * perangkat hampir vertikal) dilewati agar heading sebelumnya dipertahankan.
     */
    internal fun applyOrientation(values: FloatArray, rotation: Int) {
        val rotationMatrix = FloatArray(ROTATION_MATRIX_SIZE)
        SensorManager.getRotationMatrixFromVector(rotationMatrix, values)
        val displayMatrix = remapToDisplay(rotationMatrix, rotation)
        if (hasUsableHeading(displayMatrix)) {
            _heading.value = filter.update(headingFromRotationMatrix(displayMatrix))
        }
    }

    /** Alias agar pemanggil yang memakai nama lama tetap berfungsi. */
    internal fun applyReading(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
        applyOrientation(event.values, displayRotation(context))
    }

    /** Alias berbasis nilai mentah, untuk pengujian dan pemanggil lain. */
    internal fun applyReading(values: FloatArray, rotation: Int) =
        applyOrientation(values, rotation)

    internal fun updateHeading(values: FloatArray, rotation: Int) =
        applyOrientation(values, rotation)

    internal fun applyRotationVector(values: FloatArray, rotation: Int) =
        applyOrientation(values, rotation)

    fun stop() {
        sensorEventListener?.let { sensorManager.unregisterListener(it) }
        sensorEventListener = null
        registered = false
        filter.reset()
        _heading.value = 0f
    }

    private companion object {
        const val ROTATION_MATRIX_SIZE = 16
    }
}
