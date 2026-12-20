package dev.caraalink.ui

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.aditixl7.R
import dev.caraalink.ui.theme.Dash
import kotlin.math.cos
import kotlin.math.sin

private val CRUISE_ICON_SIZE = 28.dp

/**
 * Distance from the ring centre, in dp, at which the cruise-control marker is
 * drawn. It sits outside the 216dp bezel so the icon no longer overlaps the
 * speedometer disc; only the angle (43 km/h point on the arc) is retained.
 */
private const val CRUISE_ICON_RADIUS_DP = 128f

/**
 * Cruise-control marker shown at the point on the arc that corresponds to
 * [CRUISE_CONTROL_MIN_SPEED_KMH] (about 8 o'clock, just above the left edge).
 * It only appears once the reading reaches that threshold.
 */
@Composable
fun CruiseControlMarker(speedKmh: Float) {
    if (speedKmh < CRUISE_CONTROL_MIN_SPEED_KMH) return

    val angleRad = Math.toRadians(speedArcAngleDeg(CRUISE_CONTROL_MIN_SPEED_KMH).toDouble())
    Icon(
        painter = painterResource(R.drawable.ic_cruise_control),
        contentDescription = null,
        tint = Dash.successBright,
        modifier = Modifier
            .size(CRUISE_ICON_SIZE)
            .offset(
                x = (CRUISE_ICON_RADIUS_DP * cos(angleRad)).dp,
                y = (CRUISE_ICON_RADIUS_DP * sin(angleRad)).dp,
            ),
    )
}
