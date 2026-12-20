package dev.caraalink.sensor

import dev.caraalink.sensor.CompassFilter.Companion.normalize
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Stabilises compass headings: circular low-pass smoothing. An optional
 * deadband can hold the displayed needle until a change passes a threshold;
 * it defaults to 1°, so sub-degree jitter does not move the needle. All
 * differences use the shortest arc so wrap-around at 0/360 works.
 */
internal class CompassFilter(
    private val smoothingFactor: Float = DEFAULT_SMOOTHING_FACTOR,
    private val deadbandDegrees: Float = DEFAULT_DEADBAND_DEGREES,
) {
    private var smoothedHeading: Float? = null
    private var displayedHeading: Float? = null

    fun update(rawHeadingDegrees: Float): Float {
        if (rawHeadingDegrees.isFinite()) {
            val normalized = normalize(rawHeadingDegrees)
            val previousSmoothed = smoothedHeading
            if (previousSmoothed == null) {
                smoothedHeading = normalized
                displayedHeading = normalized
            } else {
                val delta = shortestDelta(from = previousSmoothed, to = normalized)
                val newSmoothed = normalize(previousSmoothed + delta * smoothingFactor)
                smoothedHeading = newSmoothed

                val previousDisplayed = displayedHeading ?: newSmoothed
                val displayDelta = shortestDelta(from = previousDisplayed, to = newSmoothed)
                if (abs(displayDelta) >= deadbandDegrees) {
                    displayedHeading = newSmoothed
                }
            }
        }
        return displayedHeading ?: 0f
    }

    fun reset() {
        smoothedHeading = null
        displayedHeading = null
    }

    companion object {
        const val DEFAULT_SMOOTHING_FACTOR = 0.3f
        const val DEFAULT_DEADBAND_DEGREES = 1f

        private const val FULL_CIRCLE_DEGREES = 360f
        private const val HALF_CIRCLE_DEGREES = 180f

        fun normalize(degrees: Float): Float {
            val wrapped = degrees % FULL_CIRCLE_DEGREES
            return if (wrapped < 0f) wrapped + FULL_CIRCLE_DEGREES else wrapped
        }

        /** Signed shortest turn from [from] to [to], in (-180, 180]. */
        fun shortestDelta(from: Float, to: Float): Float {
            val delta = normalize(to - from)
            return if (delta > HALF_CIRCLE_DEGREES) delta - FULL_CIRCLE_DEGREES else delta
        }
    }
}

/**
 * Heading absolut (0° = Utara, searah jarum jam) dari rotation matrix 4x4
 * `SensorManager.getRotationMatrix` (baris = sumbu dunia Timur/Utara/Atas
 * dalam koordinat perangkat).
 *
 * Memakai arah "maju" ponsel di bidang Y-Z perangkat, bukan proyeksi sumbu Y
 * saja: saat ponsel rebah (layar menghadap atas) acuannya sumbu Y (atas layar),
 * saat ponsel tegak acuannya -Z (punggung layar). Hasilnya bebas dari kemiringan
 * holder — pitch tidak menggeser derajat dan tidak ada singularitas saat tegak.
 *
 * Arah maju itu panjangnya `sqrt(1 - U_x^2)`, jadi hasilnya tidak berarti saat
 * sumbu X perangkat hampir vertikal (ponsel dimiringkan 90° pada sumbu layar,
 * mis. dijepit menyamping di holder). Pakai [hasUsableHeading] untuk menyaring
 * sampel seperti itu sebelum memanggil fungsi ini.
 */
internal fun headingFromRotationMatrix(rotationMatrix: FloatArray): Float {
    // Indeks elemen rotation matrix 4x4 baris-mayor: baris dunia (Timur/Utara/Atas),
    // kolom sumbu perangkat (X/Y/Z).
    val upY = rotationMatrix[INDEX_UP_Y]
    val upZ = rotationMatrix[INDEX_UP_Z]
    val eastComponent = rotationMatrix[INDEX_EAST_Y] * upZ - rotationMatrix[INDEX_EAST_Z] * upY
    val northComponent = rotationMatrix[INDEX_NORTH_Y] * upZ - rotationMatrix[INDEX_NORTH_Z] * upY
    return normalize(Math.toDegrees(atan2(eastComponent, northComponent).toDouble()).toFloat())
}

/**
 * False saat sumbu X perangkat hampir vertikal: komponen maju di bidang Y-Z
 * menjadi ~0 dan heading jadi noise atau lompat ke Utara. Pemanggil harus
 * melewati sampel itu dan mempertahankan heading sebelumnya.
 */
internal fun hasUsableHeading(rotationMatrix: FloatArray): Boolean =
    abs(rotationMatrix[INDEX_UP_X]) < MAX_UP_X_FOR_HEADING

private const val MAX_UP_X_FOR_HEADING = 0.99f
private const val INDEX_UP_X = 8
private const val INDEX_EAST_Y = 1
private const val INDEX_EAST_Z = 2
private const val INDEX_NORTH_Y = 5
private const val INDEX_NORTH_Z = 6
private const val INDEX_UP_Y = 9
private const val INDEX_UP_Z = 10
