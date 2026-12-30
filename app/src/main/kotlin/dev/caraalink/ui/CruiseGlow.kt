package dev.caraalink.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset

private const val CRUISE_GLOW_ALPHA = 0.45f
private const val CRUISE_GLOW_CENTER_DOWNWARD_SHIFT = 0.18f
private const val CRUISE_GLOW_RADIUS_FRACTION = 0.4f

/**
 * Radial glow drawn behind the cruise-control icon. Shared by both speedometer
 * variants so the glow parameters stay in one place.
 */
fun Modifier.cruiseGlow(accent: Color): Modifier = drawBehind {
    drawCircle(
        brush = Brush.radialGradient(listOf(accent.copy(alpha = CRUISE_GLOW_ALPHA), Color.Transparent)),
        center = Offset(
            size.width / 2f,
            size.height / 2f + size.height * CRUISE_GLOW_CENTER_DOWNWARD_SHIFT,
        ),
        radius = size.minDimension * CRUISE_GLOW_RADIUS_FRACTION,
    )
}
