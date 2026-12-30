package dev.caraalink.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aditixl7.R
import dev.caraalink.ui.theme.Dash
import kotlinx.coroutines.flow.StateFlow

/** Speedometer direvamp: tick setiap [TICK_STEP_KMH] km/h + titik menyala alih-alih garis zona. */
@Composable
fun SpeedometerRingDots(
    speedKmhFlow: StateFlow<Float>,
    modifier: Modifier = Modifier,
    size: Dp = 200.dp,
    onClick: (() -> Unit)? = null,
) {
    val speedKmh by speedKmhFlow.collectAsStateWithLifecycle(0f)
    val displaySpeed = speedKmh.coerceAtLeast(0f)
    val speedDescription = stringResource(R.string.speedometer_content_description, displaySpeed.toInt())
    val cruiseAvailable = displaySpeed >= CRUISE_CONTROL_MIN_SPEED_KMH
    val ringDescription = if (cruiseAvailable) {
        stringResource(R.string.speedometer_content_description_cruise, displaySpeed.toInt())
    } else {
        speedDescription
    }

    DashboardRing(
        modifier = modifier
            .semantics { contentDescription = ringDescription },
        size = size,
        onClick = onClick,
    ) {
        SpeedometerDotsCanvas(displaySpeed = displaySpeed, size = size)
        SpeedometerDotsLabel(displaySpeed, size = size)
    }
}

@Composable
private fun SpeedometerDotsCanvas(displaySpeed: Float, size: Dp = 200.dp) {
    val palette = speedometerPalette()
    Canvas(modifier = Modifier.fillMaxSize()) {
        val geometry = speedometerGeometry()
        drawCircle(palette.discBrush, center = geometry.center, radius = geometry.discRadius)
        val backdropRadius = (SPEEDOMETER_READOUT_BACKDROP_RADIUS_DP * size.value / SCALE_REFERENCE_DP).dp.toPx()
        drawCircle(Color.Black.copy(alpha = 0.6f), center = geometry.center, radius = backdropRadius)
        drawTrack(geometry, palette, displaySpeed)
        drawTickDots(geometry, palette, displaySpeed)
    }
}

@Composable
private fun speedometerPalette(): SpeedometerColors = SpeedometerColors(
    discBrush = Brush.radialGradient(listOf(COMPASS_BLUE_LIGHT, COMPASS_BLUE_DARK)),
    trackColor = Dash.track.copy(alpha = TRACK_ALPHA),
    purple = Dash.purple,
    amber = Dash.amber,
    red = Dash.alert,
)

private data class SpeedometerColors(
    val discBrush: Brush,
    val trackColor: Color,
    val purple: Color,
    val amber: Color,
    val red: Color,
)

private data class SpeedometerGeometry(
    val center: Offset,
    val topLeft: Offset,
    val arcSize: Size,
    val diameter: Float,
    val trackWidth: Float,
    val strokeWidth: Float,
    val discRadius: Float,
)

private fun DrawScope.speedometerGeometry(): SpeedometerGeometry {
    val scale = size.minDimension / (SCALE_REFERENCE_DP * density)
    val inset = SPEEDOMETER_INSET * scale
    val diameter = size.minDimension - inset * 2f
    return SpeedometerGeometry(
        center = Offset(size.width / 2f, size.height / 2f),
        topLeft = Offset((size.width - diameter) / 2f, inset),
        arcSize = Size(diameter, diameter),
        diameter = diameter,
        trackWidth = TRACK_WIDTH * scale,
        strokeWidth = ARC_STROKE_WIDTH * scale,
        discRadius = diameter / 2f + (ARC_STROKE_WIDTH * scale) / 2f,
    )
}

/** Draw dimmed track + progress arc. */
private fun DrawScope.drawTrack(g: SpeedometerGeometry, p: SpeedometerColors, speed: Float) {
    drawArc(
        p.trackColor,
        SPEEDOMETER_START_ANGLE,
        SPEEDOMETER_SWEEP_DEGREES,
        false,
        g.topLeft,
        g.arcSize,
        style = Stroke(g.trackWidth, cap = StrokeCap.Round),
    )
    val sweep = speedArcFraction(speed) * SPEEDOMETER_SWEEP_DEGREES
    val color = when (speedBand(speed)) {
        SpeedBand.LOW -> p.purple
        SpeedBand.AMBER -> p.amber
        SpeedBand.RED -> p.red
    }
    if (sweep > MIN_SWEEP_ANGLE) {
        drawArc(
            Color.Black.copy(alpha = 0.5f),
            SPEEDOMETER_START_ANGLE,
            sweep,
            false,
            g.topLeft,
            g.arcSize,
            style = Stroke(g.strokeWidth + ARC_OUTLINE_EXTRA_WIDTH, cap = StrokeCap.Round),
        )
        drawArc(
            color,
            SPEEDOMETER_START_ANGLE,
            sweep,
            false,
            g.topLeft,
            g.arcSize,
            style = Stroke(g.strokeWidth, cap = StrokeCap.Round),
        )
    }
}

/** Draw one lit/dim thin tick line per step (0..180 km/h). */
private fun DrawScope.drawTickDots(g: SpeedometerGeometry, p: SpeedometerColors, speed: Float) {
    val scale = size.minDimension / (SCALE_REFERENCE_DP * density)
    val dotOffset = DOT_OFFSET_PX * scale
    val tickLong = TICK_LINE_LENGTH_LONG_PX * scale
    val tickShort = TICK_LINE_LENGTH_PX * scale
    val tickStroke = TICK_LINE_STROKE_PX * scale
    val radius = g.diameter / 2f - g.trackWidth / 2f - dotOffset
    for (i in 0..DOT_COUNT) {
        val tickKmh = (i * TICK_STEP_KMH).coerceAtMost(SPEEDOMETER_MAX_KMH)
        val angle = speedArcAngleDeg(tickKmh)
        val radians = Math.toRadians(angle.toDouble())
        val cosR = Math.cos(radians).toFloat()
        val sinR = Math.sin(radians).toFloat()
        val lineLength = if (tickKmh % MAJOR_TICK_STEP_KMH == 0f) tickLong else tickShort
        val outerX = g.center.x + radius * cosR
        val outerY = g.center.y + radius * sinR
        val innerX = g.center.x + (radius - lineLength) * cosR
        val innerY = g.center.y + (radius - lineLength) * sinR
        val color = when (speedBand(tickKmh)) {
            SpeedBand.LOW -> p.purple
            SpeedBand.AMBER -> p.amber
            SpeedBand.RED -> p.red
        }
        val alpha = if (speed >= tickKmh) LIT_ALPHA else DIM_ALPHA
        drawLine(
            color = color.copy(alpha = alpha),
            start = Offset(innerX, innerY),
            end = Offset(outerX, outerY),
            strokeWidth = tickStroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun SpeedometerDotsLabel(speedKmh: Float, size: Dp = 200.dp) {
    val readoutColor = Dash.ringReadout
    val cruiseAccent = Dash.cruiseAccent
    val scale = size.value / SCALE_REFERENCE_DP
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (speedKmh >= CRUISE_CONTROL_MIN_SPEED_KMH) {
            Icon(
                painter = painterResource(R.drawable.ic_cruise_control),
                contentDescription = null,
                tint = cruiseAccent,
                modifier = Modifier.size((SPEEDOMETER_CRUISE_ICON_SIZE_DP * scale).dp).cruiseGlow(cruiseAccent),
            )
        } else {
            // Placeholder keeps the readout position stable.
            Spacer(Modifier.size((SPEEDOMETER_CRUISE_ICON_SIZE_DP * scale).dp))
        }
        Spacer(Modifier.height((2f * scale).dp))
        Text(
            text = speedKmh.toInt().toString(),
            fontSize = (56f * scale).sp,
            fontWeight = FontWeight.ExtraBold,
            color = readoutColor,
            letterSpacing = (-1.5).sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height((2f * scale).dp))
        Text(
            text = stringResource(R.string.speedometer_unit),
            fontSize = (14f * scale).sp,
            fontWeight = FontWeight.Medium,
            color = readoutColor.copy(alpha = 0.7f),
            letterSpacing = 1.sp,
            textAlign = TextAlign.Center,
        )
    }
}

private const val SCALE_REFERENCE_DP = 200f
private const val TRACK_ALPHA = 0.15f
private const val MIN_SWEEP_ANGLE = 0.5f
private const val LIT_ALPHA = 1f
private const val DIM_ALPHA = 0.15f
private const val MAJOR_TICK_STEP_KMH = 10f
private const val TICK_STEP_KMH = 2f
private const val DOT_COUNT = 90 // = SPEEDOMETER_MAX_KMH / TICK_STEP_KMH

/** Ring diameter used by the dashboard speedometer (and the home ring when connected). */
internal val SPEEDOMETER_CIRCLE_PORTRAIT = 200.dp
internal val SPEEDOMETER_CIRCLE_LANDSCAPE = 260.dp

/** Ring diameter for the current orientation; keeps the home ring in sync with the dashboard. */
internal fun speedometerCircleSize(isLandscape: Boolean): Dp =
    if (isLandscape) SPEEDOMETER_CIRCLE_LANDSCAPE else SPEEDOMETER_CIRCLE_PORTRAIT

private const val SPEEDOMETER_INSET = 20f
private const val TRACK_WIDTH = 12f
private const val ARC_STROKE_WIDTH = 20f
private const val ARC_OUTLINE_EXTRA_WIDTH = 4f
private const val DOT_OFFSET_PX = 4f
private const val TICK_LINE_LENGTH_PX = 16f
private const val TICK_LINE_LENGTH_LONG_PX = 24f
private const val TICK_LINE_STROKE_PX = 3.5f
