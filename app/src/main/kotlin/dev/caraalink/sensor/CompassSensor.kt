package dev.caraalink.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.WindowManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Membaca magnetometer + accelerometer dan menyediakan heading kompas (0..360, 0° = Utara).
 * Pemanggil memegang start/stop (sama seperti SpeedProvider).
 */
class CompassSensor(private val context: Context) {

    private val _heading = MutableStateFlow(0f)
    val heading: StateFlow<Float> = _heading.asStateFlow()
    private val filter = CompassFilter()

    private val sensorManager: SensorManager by lazy {
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }

    private val windowManager: WindowManager by lazy {
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    private val accelerometer: Sensor? by lazy {
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }
    private val magnetometer: Sensor? by lazy {
        sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    }

    private var sensorEventListener: SensorEventListener? = null
    private var registered = false
    private var lastAccelerometer: FloatArray? = null
    private var lastMagnetometer: FloatArray? = null

    fun start() {
        if (registered) return
        val accSensor = accelerometer
        val magSensor = magnetometer
        if (accSensor == null || magSensor == null) return
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) = applyReading(event)
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        sensorEventListener = listener
        val accOk = sensorManager.registerListener(listener, accSensor, SensorManager.SENSOR_DELAY_NORMAL)
        val magOk = sensorManager.registerListener(listener, magSensor, SensorManager.SENSOR_DELAY_NORMAL)
        registered = accOk && magOk
        if (!registered) {
            if (accOk) sensorManager.unregisterListener(listener, accSensor)
            if (magOk) sensorManager.unregisterListener(listener, magSensor)
            sensorEventListener = null
            lastAccelerometer = null
            lastMagnetometer = null
        }
    }

    /** Simpan pembacaan sensor lalu hitung azimuth hanya jika kedua nilai tersedia. */
    private fun applyReading(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> lastAccelerometer = event.values.clone()
            Sensor.TYPE_MAGNETIC_FIELD -> lastMagnetometer = event.values.clone()
            else -> return
        }
        updateHeading()
    }

    private fun updateHeading() {
        val acc = lastAccelerometer
        val mag = lastMagnetometer
        if (acc == null || mag == null) return
        val rotationMatrix = FloatArray(ROTATION_MATRIX_SIZE)
        if (SensorManager.getRotationMatrix(rotationMatrix, null, acc, mag)) {
            // Heading absolut (0° = Utara) relatif terhadap atas layar UI saat ini.
            // Rotation matrix sensor memakai sumbu perangkat (natural portrait),
            // jadi remap sumbu ke orientasi layar (display rotation) agar atas
            // layar di portrait maupun landscape menunjuk arah fisik yang sama.
            val adjustedMatrix = remapToDisplay(rotationMatrix)
            _heading.value = filter.update(headingFromRotationMatrix(adjustedMatrix))
        }
    }

    private fun remapToDisplay(rotationMatrix: FloatArray): FloatArray {
        val remapped = FloatArray(ROTATION_MATRIX_SIZE)
        val rotation = windowManager.defaultDisplay.rotation
        val ok = when (rotation) {
            Surface.ROTATION_90 ->
                SensorManager.remapCoordinateSystem(
                    rotationMatrix, SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X, remapped,
                )
            Surface.ROTATION_180 ->
                SensorManager.remapCoordinateSystem(
                    rotationMatrix, SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y, remapped,
                )
            Surface.ROTATION_270 ->
                SensorManager.remapCoordinateSystem(
                    rotationMatrix, SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X, remapped,
                )
            else -> return rotationMatrix
        }
        return if (ok) remapped else rotationMatrix
    }

    fun stop() {
        sensorEventListener?.let { listener ->
            sensorManager.unregisterListener(listener, accelerometer)
            sensorManager.unregisterListener(listener, magnetometer)
        }
        sensorEventListener = null
        registered = false
        lastAccelerometer = null
        lastMagnetometer = null
        filter.reset()
        _heading.value = 0f
    }

    private companion object {
        const val ROTATION_MATRIX_SIZE = 16
    }
}
