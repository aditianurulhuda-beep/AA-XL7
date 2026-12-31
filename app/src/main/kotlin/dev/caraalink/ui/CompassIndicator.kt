package dev.caraalink.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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

/** 8 compass points; degrees computed from index (45° per point). */
private val COMPASS_POINTS_FULL = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    .mapIndexed { index, name -> CompassPoint(name, index * COMPASS_POINT_STEP_FULL_DEGREES) }

/** 4 compass points; degrees computed from index (90° per point). */
private val COMPASS_POINTS_SIMPLE = listOf("N", "E", "S", "W")
    .mapIndexed { index, name -> CompassPoint(name, index * COMPASS_POINT_STEP_SIMPLE_DEGREES) }

private data class CompassPoint(val label: String, val degrees: Float)

/**
 * Compass: circular bezel, cardinal labels rotate with heading. Normal mode:
 * app logo static in centre with heading degrees text. Destination mode
 * ([CompassIndicatorOptions.targetBearingDegrees] set): app logo rotates
 * to point towards the target, degrees text removed, and red triangle at top rim
 * marks current heading.
 */
@Composable
fun CompassIndicator(
    headingDegrees: Float,
    modifier: Modifier = Modifier,
    options: CompassIndicatorOptions = CompassIndicatorOptions(),
) {
    val size = options.size
    val qiblaBearingDegrees = options.qiblaBearingDegrees
    val tag = options.tag
    val simpleCompass = options.simpleCompass
    val qiblaAligned = options.qiblaAligned
    val qiblaMode = qiblaModeEnabled(qiblaBearingDegrees)
    val targetBearingDegrees = options.targetBearingDegrees?.takeIf { it.isFinite() }
    val logoRotation = targetBearingDegrees?.let { qiblaPointerDegrees(headingDegrees, it) } ?: 0f
    val haptic = LocalHapticFeedback.current
    val currentLongPress = rememberUpdatedState(options.onTargetLongPress)
    val targetLongPressEnabled = targetBearingDegrees != null && options.onTargetLongPress != null
    val longPressModifier = if (targetLongPressEnabled) {
        // Keyed on Unit so a heading update does not restart the detector
        // while the user is still holding the compass.
        Modifier.pointerInput(Unit) {
            detectTapGestures(onLongPress = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                currentLongPress.value?.invoke()
            })
        }
    } else {
        Modifier
    }
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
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
                .then(longPressModifier)
                .testTag(tag),
            contentAlignment = Alignment.Center,
        ) {
            CompassLabels(
                size = size,
                headingDegrees = headingDegrees,
                qiblaBearingDegrees = qiblaBearingDegrees,
                simpleCompass = simpleCompass,
            )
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
                    painter = painterResource(compassCenterPainterRes(qiblaMode)),
                    contentDescription = null,
                    colorFilter = compassCenterColorFilter(qiblaMode),
                    modifier = Modifier
                        .size(logoSizeDp.dp)
                        .rotate(logoRotation),
                )
            }
            if (targetBearingDegrees == null) {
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
            if (targetBearingDegrees != null) {
                CurrentHeadingMarker(
                    size = size,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
        qiblaBearingDegrees?.takeIf { it.isFinite() }?.let { bearing ->
            QiblaBezelMarker(
                size = size,
                headingDegrees = headingDegrees,
                qiblaBearingDegrees = bearing,
                qiblaAligned = qiblaAligned,
            )
        }
    }
}

/** Red triangle at the top rim: marker for the phone's current heading. */
@Composable
private fun CurrentHeadingMarker(
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val width = (size.value * TARGET_MARKER_WIDTH_RATIO).dp
    val height = (size.value * TARGET_MARKER_HEIGHT_RATIO).dp
    Box(
        modifier = modifier
            .padding(top = (size.value * TARGET_MARKER_TOP_RATIO).dp)
            .size(width = width, height = height)
            .testTag(UiTags.HOME_TARGET_HEADING_MARKER)
            .drawBehind {
                val markerWidth = this.size.width
                val markerHeight = this.size.height
                val path = Path().apply {
                    moveTo(markerWidth / 2f, markerHeight)
                    lineTo(0f, 0f)
                    lineTo(markerWidth, 0f)
                    close()
                }
                drawPath(path, TARGET_HEADING_MARKER_COLOR)
            },
    )
}

/** The 8 cardinal direction labels that rotate around the compass circle. */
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
            val diff = kotlin.math.abs(
                ((point.degrees - markerAngle + HALF_TURN_DEGREES) % FULL_TURN_DEGREES) - HALF_TURN_DEGREES,
            )
            if (diff < COMPASS_LABEL_HIDE_NEAR_QIBLA_DEGREES) continue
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

private fun qiblaModeEnabled(qiblaBearingDegrees: Float?): Boolean =
    qiblaBearingDegrees != null && qiblaBearingDegrees.isFinite()

private fun compassCenterPainterRes(qiblaMode: Boolean): Int =
    if (qiblaMode) R.drawable.ic_kabah else R.drawable.ic_qs_logo

private val QIBLA_CENTER_TINT = Color.White

private fun compassCenterColorFilter(qiblaMode: Boolean): ColorFilter? =
    if (qiblaMode) ColorFilter.tint(QIBLA_CENTER_TINT) else null

/**
 * Qibla triangle on the compass bezel. The whole box rotates around the compass
 * centre according to [pointer], so the triangle's position and orientation
 * both point towards Qibla.
 * The triangle is sized [QIBLA_MARKER_SIZE_RATIO] x compass size, with its base
 * flush at the top rim.
 *
 * Colour: [Dash.success] (green) when Qibla is [qiblaAligned], [QIBLA_MARKER_COLOR]
 * (yellow/amber) otherwise. Deliberately distinct from [TARGET_HEADING_MARKER_COLOR]
 * (red) used by [CurrentHeadingMarker] for the phone heading in destination mode,
 * so red only ever means one thing.
 */
@Composable
private fun QiblaBezelMarker(
    size: Dp,
    headingDegrees: Float,
    qiblaBearingDegrees: Float,
    qiblaAligned: Boolean,
) {
    val pointer = qiblaPointerDegrees(headingDegrees, qiblaBearingDegrees)
    val aligned = qiblaAligned || isQiblaAligned(headingDegrees, qiblaBearingDegrees)
    val qiblaMarkerDescription = stringResource(R.string.qibla_marker)
    val markerColor = if (aligned) Dash.success else QIBLA_MARKER_COLOR
    val density = LocalDensity.current
    val markerSizePx = with(density) { (size.value * QIBLA_MARKER_SIZE_RATIO).dp.toPx() }

    Box(
        modifier = Modifier
            .size(size)
            .rotate(pointer)
            .testTag(UiTags.QIBLA_MARKER)
            .semantics { contentDescription = qiblaMarkerDescription }
            .drawBehind {
                val cx = this.size.width / 2f
                val path = Path().apply {
                    moveTo(cx, markerSizePx)
                    lineTo(cx - markerSizePx / 2f, 0f)
                    lineTo(cx + markerSizePx / 2f, 0f)
                    close()
                }
                drawPath(path, markerColor)
            },
    )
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

private const val COMPASS_POINT_STEP_FULL_DEGREES = 45f
private const val COMPASS_POINT_STEP_SIMPLE_DEGREES = 90f
private const val HALF_TURN_DEGREES = 180f
private const val FULL_TURN_DEGREES = 360f
private const val COMPASS_LABEL_HIDE_NEAR_QIBLA_DEGREES = 45f
private const val QIBLA_MARKER_SIZE_RATIO = 0.12f

private const val TARGET_MARKER_WIDTH_RATIO = 0.07f
private const val TARGET_MARKER_HEIGHT_RATIO = 0.045f
private const val TARGET_MARKER_TOP_RATIO = 0.025f
private const val TARGET_HEADING_MARKER_COLOR_VALUE = 0xFFE53935
private val TARGET_HEADING_MARKER_COLOR = Color(TARGET_HEADING_MARKER_COLOR_VALUE)

private const val QIBLA_MARKER_COLOR_VALUE = 0xFFFFD54F
private val QIBLA_MARKER_COLOR = Color(QIBLA_MARKER_COLOR_VALUE)

