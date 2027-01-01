package dev.caraalink.ui

/**
 * Speedometer scales, thresholds and the debug mock speed curve.
 *
 * Kept free of Android/Compose types so the mapping from a speed reading to
 * what the ring draws can be unit-tested on the JVM; [SpeedProvider] and
 * `SpeedometerRingDots` only feed values in and paint the results.
 */

/**
 * Upper bound of the speedometer scale, km/h. Speeds above this still show their real
 * number in the readout; only the dial saturates.
 */
internal const val SPEEDOMETER_MAX_KMH = 180f

/**
 * Dial geometry: starts at 6 o'clock (90°) and sweeps clockwise through
 * 9, 12 and 3 o'clock to 5 o'clock (60°), leaving a 30° gap as the last
 * 30 degrees before 6 o'clock. 90° + 330° = 420° = 60°.
 */
internal const val SPEEDOMETER_SWEEP_DEGREES = 330f
internal const val SPEEDOMETER_START_ANGLE = 90f

/** Cruise availability threshold (km/h); kept separate from the colour boundary
 *  (43 km/h). The car's speedometer reads 43 km/h when cruise control activates,
 *  but the phone GPS reports ~39 km/h at that moment, so the threshold tracks
 *  the GPS reading instead of the car's speedometer. */
internal const val CRUISE_CONTROL_MIN_SPEED_KMH = 39f
/** Colour bands change at these boundaries: low (purple) below 43, amber 43–100,
 *  red above 100. Kept separate from the cruise threshold (39 km/h). */
internal const val SPEEDOMETER_LOW_BAND_KMH = 43f
internal const val SPEEDOMETER_AMBER_THRESHOLD_KMH = 100f

/** Shared readout backdrop radius (dp). */
internal const val SPEEDOMETER_READOUT_BACKDROP_RADIUS_DP = 70f
/** Shared cruise icon size (dp). */
internal const val SPEEDOMETER_CRUISE_ICON_SIZE_DP = 60f

/** Debug mock cycle: 0 → 180 → 0 km/h over [MOCK_CYCLE_DURATION_MS]. */
internal const val MOCK_MAX_SPEED_KMH = 180f
internal const val MOCK_CYCLE_DURATION_MS = 20_000L

/** Colour band of the dial for a speed reading. */
internal enum class SpeedBand { LOW, AMBER, RED }

/** Band for [speedKmh]; negative readings are treated as stopped. */
internal fun speedBand(speedKmh: Float): SpeedBand = when {
    speedKmh < SPEEDOMETER_LOW_BAND_KMH -> SpeedBand.LOW
    speedKmh < SPEEDOMETER_AMBER_THRESHOLD_KMH -> SpeedBand.AMBER
    else -> SpeedBand.RED
}

/**
 * Fraction (0..1) of the speedometer scale for [speedKmh], clamped at both ends so a
 * stationary or out-of-range reading cannot draw outside the dial.
 */
internal fun speedArcFraction(speedKmh: Float): Float =
    (speedKmh / SPEEDOMETER_MAX_KMH).coerceIn(0f, 1f)

/**
 * Angle in degrees on the dial for [speedKmh], measured clockwise from 3 o'clock
 * (the same convention used when drawing the dial).
 */
internal fun speedArcAngleDeg(speedKmh: Float): Float =
    SPEEDOMETER_START_ANGLE + speedArcFraction(speedKmh) * SPEEDOMETER_SWEEP_DEGREES

/**
 * Mock speed [elapsedMs] into the cycle: triangle wave 0 → [MOCK_MAX_SPEED_KMH]
 * → 0 over [MOCK_CYCLE_DURATION_MS], repeating.
 */
internal fun mockSpeedAt(elapsedMs: Long): Float {
    val cyclePos = (elapsedMs % MOCK_CYCLE_DURATION_MS).toFloat() / MOCK_CYCLE_DURATION_MS
    val triangle = 1f - kotlin.math.abs(cyclePos * 2f - 1f)
    return (triangle * MOCK_MAX_SPEED_KMH).coerceIn(0f, MOCK_MAX_SPEED_KMH)
}
