package dev.caraalink.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.aditixl7.R
import dev.caraalink.sensor.isQiblaAligned
import dev.caraalink.sensor.qiblaPointerDegrees
import dev.caraalink.ui.theme.Dash
import kotlin.math.cos
import kotlin.math.sin

/** 8 mata angin; derajat dihitung dari indeks (45° per penjuru). */
private val COMPASS_POINTS = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    .mapIndexed { index, name -> CompassPoint(name, index * POINT_STEP_DEGREES) }

private data class CompassPoint(val label: String, val degrees: Float)

/** Kompas: bezel lingkaran, lingkaran (tick + label) berputar sesuai heading, logo app statis di tengah. */
@Composable
fun CompassIndicator(
    headingDegrees: Float,
    modifier: Modifier = Modifier,
    size: Dp = 200.dp,
    qiblaBearingDegrees: Float? = null,
    tag: String = UiTags.HOME_COMPASS,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .background(Brush.radialGradient(listOf(COMPASS_BLUE_LIGHT, COMPASS_BLUE_DARK)), CircleShape)
                .border(
                    BorderStroke(
                        2.dp,
                        Brush.linearGradient(listOf(COMPASS_BLUE_BORDER, COMPASS_BLUE_DARK)),
                    ),
                    CircleShape,
                )
                .clip(CircleShape)
                .testTag(tag),
            contentAlignment = Alignment.Center,
        ) {
            CompassLabels(size = size, headingDegrees = headingDegrees)
            if (qiblaBearingDegrees != null && qiblaBearingDegrees.isFinite()) {
                QiblaMarker(
                    headingDegrees = headingDegrees,
                    qiblaBearingDegrees = qiblaBearingDegrees,
                )
            }
            val backdropSizeDp = size.value * COMPASS_BACKDROP_SIZE_RATIO
            val logoSizeDp = size.value * LOGO_SIZE_RATIO
            Box(
                modifier = Modifier
                    .size(backdropSizeDp.dp)
                    .drawBehind {
                        drawCircle(
                            Color.Black.copy(alpha = 0.35f),
                            radius = (backdropSizeDp / 2f).dp.toPx(),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_qs_logo),
                    contentDescription = null,
                    modifier = Modifier.size(logoSizeDp.dp),
                )
            }
            Text(
                text = "${headingDegrees.toInt()}°",
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = (size.value * LOGO_SIZE_RATIO / 2).dp + (8f * size.value / SCALE_REFERENCE_DP).dp),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Penanda kiblat di tepi ring; emas saat biasa, hijau saat sudah menghadap kiblat. */
@Composable
private fun QiblaMarker(headingDegrees: Float, qiblaBearingDegrees: Float) {
    val markerDescription = stringResource(R.string.qibla_marker)
    val aligned = isQiblaAligned(headingDegrees, qiblaBearingDegrees)
    val markerColor = if (aligned) Dash.success else QIBLA_MARKER_GOLD
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag(UiTags.QIBLA_MARKER)
            .semantics { contentDescription = markerDescription },
    ) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        val pointer = qiblaPointerDegrees(headingDegrees, qiblaBearingDegrees)
        val markerRadius = radius * QIBLA_MARKER_RADIUS_RATIO
        val halfHeight = radius * QIBLA_MARKER_SIZE_RATIO
        val halfWidth = halfHeight * QIBLA_MARKER_WIDTH_RATIO
        rotate(degrees = pointer, pivot = center) {
            val markerCenterY = center.y - markerRadius
            val path = Path().apply {
                moveTo(center.x, markerCenterY - halfHeight)
                lineTo(center.x + halfWidth, markerCenterY)
                lineTo(center.x, markerCenterY + halfHeight)
                lineTo(center.x - halfWidth, markerCenterY)
                close()
            }
            drawPath(path, color = markerColor)
            drawPath(
                path,
                color = QIBLA_MARKER_OUTLINE,
                style = Stroke(width = radius * QIBLA_MARKER_STROKE_RATIO),
            )
        }
    }
}

/** Label 8 mata angin berputar mengikuti lingkaran. */
@Composable
private fun CompassLabels(size: Dp, headingDegrees: Float) {
    val scale = size.value / SCALE_REFERENCE_DP
    val labelBoxWidth = (LABEL_BOX_WIDTH.value * scale).dp
    val labelBoxHeight = (LABEL_BOX_HEIGHT.value * scale).dp
    val labelShiftX = (LABEL_SHIFT_X.value * scale).dp
    val labelShiftY = (LABEL_SHIFT_Y.value * scale).dp
    val radius = size / 2
    val labelRadius = radius * LABEL_RADIUS_RATIO
    for (point in COMPASS_POINTS) {
        val radians = Math.toRadians((point.degrees - NORTH_OFFSET_DEGREES - headingDegrees).toDouble())
        val x = labelRadius * cos(radians).toFloat() + labelShiftX
        val y = labelRadius * sin(radians).toFloat() + labelShiftY
        Text(
            text = point.label,
            modifier = Modifier
                .width(labelBoxWidth)
                .height(labelBoxHeight)
                .offset(x = x - labelBoxWidth / 2, y = y - labelBoxHeight / 2),
            style = MaterialTheme.typography.titleMedium.copy(fontSize = (COMPASS_LABEL_FONT_BASE_SP * scale).sp),
            color = Color.White,
            textAlign = TextAlign.Center,
        )
    }
}

private const val SCALE_REFERENCE_DP = 200f
// Mirrors MaterialTheme.typography.titleMedium font size.
private const val COMPASS_LABEL_FONT_BASE_SP = 14f
private const val POINT_STEP_DEGREES = 45f
private const val NORTH_OFFSET_DEGREES = 90f
private const val LABEL_RADIUS_RATIO = 0.82f
private val LABEL_BOX_WIDTH = 32.dp
private val LABEL_BOX_HEIGHT = 18.dp
private val LABEL_SHIFT_X = 16.dp
private val LABEL_SHIFT_Y = 9.dp

private const val LOGO_SIZE_RATIO = 0.38f
private const val COMPASS_BACKDROP_SIZE_RATIO = 0.65f

private const val QIBLA_MARKER_GOLD_ARGB = 0xFFFFD54F
private const val QIBLA_MARKER_OUTLINE_ARGB = 0xCC1A1A1A
private val QIBLA_MARKER_GOLD = Color(QIBLA_MARKER_GOLD_ARGB)
private val QIBLA_MARKER_OUTLINE = Color(QIBLA_MARKER_OUTLINE_ARGB)
private const val QIBLA_MARKER_RADIUS_RATIO = 0.90f
private const val QIBLA_MARKER_SIZE_RATIO = 0.075f
private const val QIBLA_MARKER_WIDTH_RATIO = 0.72f
private const val QIBLA_MARKER_STROKE_RATIO = 0.015f
