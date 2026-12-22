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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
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
@Suppress("MagicNumber")
private val COMPASS_POINTS_FULL = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    .mapIndexed { index, name -> CompassPoint(name, index * 45f) }

/** 4 mata angin; derajat dihitung dari indeks (90° per penjuru). */
@Suppress("MagicNumber")
private val COMPASS_POINTS_SIMPLE = listOf("N", "E", "S", "W")
    .mapIndexed { index, name -> CompassPoint(name, index * 90f) }

private data class CompassPoint(val label: String, val degrees: Float)

/** Kompas: bezel lingkaran, lingkaran (tick + label) berputar sesuai heading, logo app statis di tengah. */
@Suppress("MagicNumber", "LongParameterList")
@Composable
fun CompassIndicator(
    headingDegrees: Float,
    modifier: Modifier = Modifier,
    size: Dp = 200.dp,
    qiblaBearingDegrees: Float? = null,
    tag: String = UiTags.HOME_COMPASS,
    simpleCompass: Boolean = false,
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
            CompassLabels(
                size = size,
                headingDegrees = headingDegrees,
                qiblaBearingDegrees = qiblaBearingDegrees,
                simpleCompass = simpleCompass,
            )
            if (qiblaBearingDegrees != null && qiblaBearingDegrees.isFinite()) {
                val pointer = qiblaPointerDegrees(headingDegrees, qiblaBearingDegrees)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .rotate(pointer),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_kabah),
                        contentDescription = stringResource(R.string.qibla_marker),
                        tint = if (qiblaBearingDegrees != null && qiblaBearingDegrees.isFinite() &&
                            isQiblaAligned(headingDegrees, qiblaBearingDegrees)
                        ) Dash.success else Color(0xFFFFD54F),
                        modifier = Modifier
                            .offset(y = -(size.value * 0.08f).dp)
                            .size((size.value * 0.16f).dp)
                            .testTag(UiTags.QIBLA_MARKER),
                    )
                }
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

/** Label 8 mata angin berputar mengikuti lingkaran. */
@Suppress("MagicNumber")
@Composable
private fun CompassLabels(
    size: Dp,
    headingDegrees: Float,
    qiblaBearingDegrees: Float? = null,
    simpleCompass: Boolean = false,
) {
    val scale = size.value / SCALE_REFERENCE_DP
    val labelBoxWidth = (LABEL_BOX_WIDTH.value * scale).dp
    val labelBoxHeight = (LABEL_BOX_HEIGHT.value * scale).dp
    val labelShiftX = (LABEL_SHIFT_X.value * scale).dp
    val labelShiftY = (LABEL_SHIFT_Y.value * scale).dp
    val radius = size / 2
    val labelRadius = radius * LABEL_RADIUS_RATIO
    val markerAngle = qiblaBearingDegrees
    val points = if (simpleCompass) COMPASS_POINTS_SIMPLE else COMPASS_POINTS_FULL
    for (point in points) {
        if (markerAngle != null && markerAngle.isFinite()) {
            val diff = kotlin.math.abs(((point.degrees - markerAngle + 180f) % 360f) - 180f)
            if (diff < 45f) continue
        }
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
private const val NORTH_OFFSET_DEGREES = 90f
private const val LABEL_RADIUS_RATIO = 0.82f
private val LABEL_BOX_WIDTH = 32.dp
private val LABEL_BOX_HEIGHT = 18.dp
private val LABEL_SHIFT_X = 16.dp
private val LABEL_SHIFT_Y = 9.dp

private const val LOGO_SIZE_RATIO = 0.38f
private const val COMPASS_BACKDROP_SIZE_RATIO = 0.65f

