package dev.caraalink.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CircleShape
import dev.aditixl7.R
import dev.caraalink.ui.UiTags
import dev.caraalink.ui.theme.Dash
import dev.caraalink.ui.theme.DashColors
import kotlin.math.abs
import kotlin.math.round

private const val MAX_TILT_DEGREES = 45f

/** Roll horizon in degrees; any finite left-right tilt is shown without a deadband. */
internal fun clinoHorizonRollDegrees(tiltLr: Float): Float =
    if (tiltLr.isFinite()) tiltLr.coerceIn(-MAX_TILT_DEGREES, MAX_TILT_DEGREES) else 0f
private const val PITCH_SCALE_FACTOR = 0.025f

// Warna indikator clino
private const val SKY_COLOR = 0xFF3891E0
private const val GROUND_COLOR = 0xFF8C5F36
private const val AIRCRAFT_YELLOW = 0xFFFFD54F
private const val BEZEL_COLOR = 0xFF2A2A2A

// Rasio geometri (nilai dipertahankan agar tidak ada regresi tampilan)
private const val BEZEL_STROKE_RATIO = 0.06f

// Derajat garis tangga pitch
private const val LADDER_DEG_5 = 5
private const val LADDER_DEG_10 = 10
private const val LADDER_DEG_15 = 15
private const val LADDER_DEG_20 = 20
private const val PITCH_OFFSET_RATIO = 0.4f
private const val LADDER_LONG_LEN_RATIO = 0.18f
private const val LADDER_SHORT_LEN_RATIO = 0.09f
private const val LINE_STROKE_WIDTH = 2f
private const val AIRCRAFT_WING_HALF_RATIO = 0.42f
private const val AIRCRAFT_VERTICAL_LEN_RATIO = 0.07f
private const val AIRCRAFT_CENTER_RADIUS_RATIO = 0.02f
private const val AIRCRAFT_CENTER_STROKE_WIDTH = 1.5f
private const val SLIP_SKID_WIDTH_RATIO = 0.45f
private const val SLIP_SKID_HEIGHT_RATIO = 0.06f
private const val SLIP_SKID_TOP_RATIO = 0.78f
private const val SLIP_SKID_BALL_RADIUS_RATIO = 0.45f
private const val SLIP_SKID_BALL_TRAVEL_RATIO = 0.4f
// Roll kecil sudah menggeser bola jauh; batas penuh tercapai di ~15 derajat.
private const val SLIP_SKID_FULL_SCALE_DEGREES = 15f
private const val SLIP_SKID_TICK_TOP_RATIO = 0.2f
private const val SLIP_SKID_TICK_BOTTOM_RATIO = 0.8f

// Ambang zona peringatan clino sesuai patokan batas aman Suzuki XL7 (issue #154).
// Roll: 0-15 hijau, 15-22 kuning, >22 merah. Pitch: 0-15 hijau, 15-25 kuning, >25 merah.
private const val CLINO_NORMAL_MAX_DEG = 15f
private const val CLINO_ROLL_WARN_MAX_DEG = 22f
private const val CLINO_PITCH_WARN_MAX_DEG = 25f
// Ketebalan ring zona warna yang digambar di sekitar cakram clino.
private const val SCALE_REFERENCE_DP = 200f
private const val CLINO_READOUT_FONT_BASE_SP = 14f
private const val CLINO_READOUT_CORNER_BASE_DP = 8f
private const val CLINO_READOUT_PADDING_H_BASE_DP = 8f
private const val CLINO_READOUT_PADDING_V_BASE_DP = 2f
private const val CLINO_READOUT_SPACING_BASE_DP = 12f
private const val CLINO_ZONE_STROKE_BASE_DP = 6
private const val CLINO_RING_STROKE_NORMAL_NUMERATOR = 2f
private const val CLINO_RING_STROKE_RATIO_DENOMINATOR = 3f
private const val CLINO_RING_STROKE_DANGER_NUMERATOR = 4f
private const val CLINO_READOUT_SCRIM_ARGB = 0x99000000
private val CLINO_READOUT_SCRIM = Color(CLINO_READOUT_SCRIM_ARGB)

internal enum class ClinoZone { NORMAL, WARNING, DANGER }

internal fun rollZone(degrees: Float): ClinoZone {
    val a = abs(degrees)
    return when {
        a <= CLINO_NORMAL_MAX_DEG -> ClinoZone.NORMAL
        a <= CLINO_ROLL_WARN_MAX_DEG -> ClinoZone.WARNING
        else -> ClinoZone.DANGER
    }
}

internal fun pitchZone(degrees: Float): ClinoZone {
    val a = abs(degrees)
    return when {
        a <= CLINO_NORMAL_MAX_DEG -> ClinoZone.NORMAL
        a <= CLINO_PITCH_WARN_MAX_DEG -> ClinoZone.WARNING
        else -> ClinoZone.DANGER
    }
}

internal fun worseZone(a: ClinoZone, b: ClinoZone): ClinoZone = when {
    a == ClinoZone.DANGER || b == ClinoZone.DANGER -> ClinoZone.DANGER
    a == ClinoZone.WARNING || b == ClinoZone.WARNING -> ClinoZone.WARNING
    else -> ClinoZone.NORMAL
}

private fun zoneColor(dash: DashColors, zone: ClinoZone): Color = when (zone) {
    ClinoZone.NORMAL -> dash.success
    ClinoZone.WARNING -> dash.amber
    ClinoZone.DANGER -> dash.alert
}

/** Cakram clino + ring zona peringatan di sekelilingnya. */
@Composable
private fun ClinoCanvas(
    safeTiltLr: Float,
    safeTiltFb: Float,
    ringColor: Color,
    zone: ClinoZone,
    scale: Float = 1f,
) {
    val zoneStroke = (CLINO_ZONE_STROKE_BASE_DP * scale).dp
    val ringStroke = when (zone) {
        ClinoZone.NORMAL -> zoneStroke * CLINO_RING_STROKE_NORMAL_NUMERATOR / CLINO_RING_STROKE_RATIO_DENOMINATOR
        ClinoZone.WARNING -> zoneStroke
        ClinoZone.DANGER -> zoneStroke * CLINO_RING_STROKE_DANGER_NUMERATOR / CLINO_RING_STROKE_RATIO_DENOMINATOR
    }
    Box(
        modifier = Modifier.fillMaxSize(),
    ) {
        // Cakram clino.
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape),
        ) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val pitchScale = w * PITCH_SCALE_FACTOR
            val rollForHorizon = safeTiltLr

            val skyColor = Color(SKY_COLOR)
            val groundColor = Color(GROUND_COLOR)
            val white = Color.White
            val yellow = Color(AIRCRAFT_YELLOW)
            val black = Color.Black
            val bezel = Color(BEZEL_COLOR)

            val pitchOffset = (safeTiltFb / MAX_TILT_DEGREES) * (h * PITCH_OFFSET_RATIO)

            // Sky / ground + pitch ladder, rotated by roll
            rotate(degrees = -rollForHorizon, pivot = Offset(cx, cy)) {
                val horizonY = (cy + pitchOffset).coerceIn(0f, h)
                // Sky
                drawRect(color = skyColor, topLeft = Offset(0f, 0f), size = Size(w, horizonY))
                // Ground
                drawRect(color = groundColor, topLeft = Offset(0f, horizonY), size = Size(w, h - horizonY))
                // Horizon line
                drawLine(
                    color = white,
                    start = Offset(0f, horizonY),
                    end = Offset(w, horizonY),
                    strokeWidth = LINE_STROKE_WIDTH,
                    cap = StrokeCap.Round,
                )

                for (deg in listOf(LADDER_DEG_5, LADDER_DEG_10, LADDER_DEG_15, LADDER_DEG_20)) {
                    val long = deg % LADDER_DEG_10 == 0
                    val len = if (long) w * LADDER_LONG_LEN_RATIO else w * LADDER_SHORT_LEN_RATIO
                    val yUp = horizonY - deg * pitchScale
                    val yDown = horizonY + deg * pitchScale
                    drawLine(
                        color = white,
                        start = Offset(cx - len, yUp),
                        end = Offset(cx + len, yUp),
                        strokeWidth = LINE_STROKE_WIDTH,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = white,
                        start = Offset(cx - len, yDown),
                        end = Offset(cx + len, yDown),
                        strokeWidth = LINE_STROKE_WIDTH,
                        cap = StrokeCap.Round,
                    )
                    // No text labels to keep drawing light.
                }
            }

            // Bezel ring (drawn after sky/ground so it stays visible).
            drawCircle(color = bezel, style = Stroke(width = w * BEZEL_STROKE_RATIO))

            // Aircraft symbol (fixed, thin and elongated, yellow)
            val wingHalf = w * AIRCRAFT_WING_HALF_RATIO
            drawLine(
                color = yellow,
                start = Offset(cx - wingHalf, cy),
                end = Offset(cx + wingHalf, cy),
                strokeWidth = LINE_STROKE_WIDTH,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = yellow,
                start = Offset(cx, cy - w * AIRCRAFT_VERTICAL_LEN_RATIO),
                end = Offset(cx, cy),
                strokeWidth = LINE_STROKE_WIDTH,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = yellow,
                radius = w * AIRCRAFT_CENTER_RADIUS_RATIO,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = black,
                radius = w * AIRCRAFT_CENTER_RADIUS_RATIO,
                center = Offset(cx, cy),
                style = Stroke(width = AIRCRAFT_CENTER_STROKE_WIDTH),
            )

            // Slip-skid indicator
            val pillW = w * SLIP_SKID_WIDTH_RATIO
            val pillH = w * SLIP_SKID_HEIGHT_RATIO
            val pillLeft = cx - pillW / 2f
            val pillTop = h * SLIP_SKID_TOP_RATIO
            drawRoundRect(
                color = black,
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
            )
            drawRoundRect(
                color = white,
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
                style = Stroke(width = LINE_STROKE_WIDTH),
            )
            // Garis referensi kiri-tengah-kanan agar pergeseran kecil tetap terbaca.
            for (tick in listOf(-1f, 0f, 1f)) {
                val tickX = cx + tick * (pillW * SLIP_SKID_BALL_TRAVEL_RATIO)
                drawLine(
                    color = white,
                    start = Offset(tickX, pillTop + pillH * SLIP_SKID_TICK_TOP_RATIO),
                    end = Offset(tickX, pillTop + pillH * SLIP_SKID_TICK_BOTTOM_RATIO),
                    strokeWidth = 1f,
                    cap = StrokeCap.Round,
                )
            }
            val normalizedRoll = (safeTiltLr / SLIP_SKID_FULL_SCALE_DEGREES).coerceIn(-1f, 1f)
            val ballX = cx + normalizedRoll * (pillW * SLIP_SKID_BALL_TRAVEL_RATIO)
            drawCircle(
                color = white,
                radius = pillH * SLIP_SKID_BALL_RADIUS_RATIO,
                center = Offset(ballX, pillTop + pillH / 2f),
            )
        }
        // Ring zona peringatan (overlay di atas cakram, agar tetap terlihat).
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = ringStroke.toPx()
            drawCircle(
                color = ringColor,
                center = Offset(this.size.width / 2f, this.size.height / 2f),
                radius = this.size.width / 2f - strokePx / 2f,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
    }
}

/** Readout angka derajat roll dan pitch, masing-masing berwarna sesuai zonanya. */
private data class ClinoReadoutValues(
    val tiltLr: Float,
    val tiltFb: Float,
    val rollColor: Color,
    val pitchColor: Color,
    val scale: Float = 1f,
)

@Composable
private fun ClinoReadout(
    values: ClinoReadoutValues,
    modifier: Modifier = Modifier,
) {
    val tiltLr = values.tiltLr
    val tiltFb = values.tiltFb
    val rollColor = values.rollColor
    val pitchColor = values.pitchColor
    val scale = values.scale
    Row(
        modifier = modifier
            .background(CLINO_READOUT_SCRIM, RoundedCornerShape((CLINO_READOUT_CORNER_BASE_DP * scale).dp))
            .padding(
                horizontal = (CLINO_READOUT_PADDING_H_BASE_DP * scale).dp,
                vertical = (CLINO_READOUT_PADDING_V_BASE_DP * scale).dp,
            ),
        horizontalArrangement = Arrangement.spacedBy((CLINO_READOUT_SPACING_BASE_DP * scale).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${stringResource(R.string.clino_roll_label)} " +
                "${round(tiltLr).toInt()}${stringResource(R.string.clino_unit)}",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = (CLINO_READOUT_FONT_BASE_SP * scale).sp,
            ),
            color = rollColor,
        )
        Text(
            text = "${stringResource(R.string.clino_pitch_label)} " +
                "${round(tiltFb).toInt()}${stringResource(R.string.clino_unit)}",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = (CLINO_READOUT_FONT_BASE_SP * scale).sp,
            ),
            color = pitchColor,
        )
    }
}

@Composable
fun ClinoIndicator(
    tiltLr: Float = 0f,
    tiltFb: Float = 0f,
    modifier: Modifier = Modifier,
    size: Dp = 200.dp,
) {
    val safeTiltLr = clinoHorizonRollDegrees(tiltLr)
    val safeTiltFb = if (tiltFb.isFinite()) tiltFb.coerceIn(-MAX_TILT_DEGREES, MAX_TILT_DEGREES) else 0f

    val rollZone = rollZone(safeTiltLr)
    val pitchZone = pitchZone(safeTiltFb)
    val zone = worseZone(rollZone, pitchZone)

    val dash = Dash
    val ringColor = zoneColor(dash, zone)
    val rollZoneColor = zoneColor(dash, rollZone)
    val pitchZoneColor = zoneColor(dash, pitchZone)
    val dangerMarkerDescription = stringResource(R.string.clino_danger_marker)

    val scale = size.value / SCALE_REFERENCE_DP
    Box(
        modifier = modifier.size(size).testTag(UiTags.HOME_CLINO),
        contentAlignment = Alignment.Center,
    ) {
        ClinoCanvas(
            safeTiltLr = safeTiltLr,
            safeTiltFb = safeTiltFb,
            ringColor = ringColor,
            zone = zone,
            scale = scale,
        )
        if (zone == ClinoZone.DANGER) {
            Text(
                text = "!",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = ringColor,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = (4f * scale).dp)
                    .semantics { contentDescription = dangerMarkerDescription },
            )
        }
        ClinoReadout(
            values = ClinoReadoutValues(
                tiltLr = safeTiltLr,
                tiltFb = safeTiltFb,
                rollColor = rollZoneColor,
                pitchColor = pitchZoneColor,
                scale = scale,
            ),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = (2f * scale).dp),
        )
    }
}
