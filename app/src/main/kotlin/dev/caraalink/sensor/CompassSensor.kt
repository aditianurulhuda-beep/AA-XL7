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
    private var lastAcceptedAccelerometer: FloatArray? = null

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
        // Hold saat diam: jika orientasi perangkat hampir tidak berubah sejak
        // sampel terakhir yang diterima, anggap ponsel diam dan lewati update
        // (magnetometer noise/interferensi tidak menggeser jarum).
        val lastAccepted = lastAcceptedAccelerometer
        val isStationary = lastAccepted != null &&
            Companion.orientationDeltaDegrees(lastAccepted, acc) < STATIONARY_THRESHOLD_DEGREES
        if (isStationary) {
            return
        }
        lastAcceptedAccelerometer = acc.clone()
        val rotationMatrix = FloatArray(ROTATION_MATRIX_SIZE)
        if (SensorManager.getRotationMatrix(rotationMatrix, null, acc, mag)) {
            // Heading absolut (0° = Utara) relatif terhadap atas layar UI saat ini.
            // Rotation matrix sensor memakai sumbu perangkat (natural portrait),
            // jadi remap sumbu ke orientasi layar (display rotation) agar atas
            // layar di portrait maupun landscape menunjuk arah fisik yang sama.
            val adjustedMatrix = remapToDisplay(rotationMatrix, displayRotation(context))
            // Sumbu X perangkat hampir vertikal (ponsel dijepit menyamping): arah
            // maju di bidang Y-Z ~0, jadi pertahankan heading sebelumnya.
            if (hasUsableHeading(adjustedMatrix)) {
                _heading.value = filter.update(headingFromRotationMatrix(adjustedMatrix))
            }
        }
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
        lastAcceptedAccelerometer = null
        filter.reset()
        _heading.value = 0f
    }

    private companion object {
        const val ROTATION_MATRIX_SIZE = 16
        const val STATIONARY_THRESHOLD_DEGREES = 1.5f

        fun orientationDeltaDegrees(a: FloatArray, b: FloatArray): Float {
            val dot = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
            val ma = kotlin.math.sqrt((a[0] * a[0] + a[1] * a[1] + a[2] * a[2]).toDouble())
            val mb = kotlin.math.sqrt((b[0] * b[0] + b[1] * b[1] + b[2] * b[2]).toDouble())
            if (ma == 0.0 || mb == 0.0) return 0f
            val cos = (dot / (ma * mb)).coerceIn(-1.0, 1.0)
            return Math.toDegrees(kotlin.math.acos(cos)).toFloat()
        }
    }
}
