package dev.caraalink.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import dev.aditixl7.R
import dev.caraalink.ui.theme.Dash
import dev.caraalink.connection.ConnectionPhase
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.connection.CarLink
import androidx.compose.ui.geometry.Size
import dev.aditixl7.BuildConfig

// Dashboard glow constants (keep detekt MagicNumber happy).
private const val GLOW_CENTER_Y_FRACTION = 0.3f

/** The dashboard's soft light behind the ring; a neutral glow that never
 *  tints the background (same on Home and Settings, connected or not). */
@Composable
fun Modifier.dashGlow(): Modifier {
    val bg = Dash.background
    val glow = Dash.glowIdle
    return background(bg).drawBehind {
        drawRect(
            Brush.radialGradient(
                listOf(glow, bg),
                center = Offset(size.width / 2, size.height * GLOW_CENTER_Y_FRACTION),
                radius = size.width * 1.1f,
            ),
        )
    }
}

enum class RingMode { IDLE, SEARCHING, CONNECTING, FULL, ALERT }

enum class Lamp { ON, OFF, ALERT }

/** The main action when things are fine: a teal outline that glows. */
@Composable
fun GlowButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Dash.teal.copy(alpha = 0.07f))
            .border(BorderStroke(1.5.dp, Dash.teal.copy(alpha = 0.85f)), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Dash.teal, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
    }
}

/** The main action when something needs the driver. */
@Composable
fun AmberButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.horizontalGradient(listOf(Dash.amber, Dash.orange)))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = Dash.amberButtonText,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
        )
    }
}

/** The quiet secondary action under the main one. */
@Composable
fun DashLink(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = Dash.teal,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

/** The author's name, under the wordmark and at the foot of Settings. */
@Composable
fun Byline(modifier: Modifier = Modifier) {
    // The build in every screenshot a user sends.
    Text(
        "${stringResource(R.string.made_by)} · v${BuildConfig.VERSION_NAME} " +
            "(${BuildConfig.GIT_SHA})",
        modifier, color = Dash.muted, fontSize = 11.sp,
    )
}

/** "AA BRIDGE" wordmark with a 2- or 3-mode switcher and the settings gear
 *  on the right. Both right-side groups share the same Row so they stay
 *  perfectly aligned vertically. */
@Suppress("LongParameterList")
@Composable
fun DashTopBar(
    activePage: PrimaryPage,
    qiblaEnabled: Boolean,
    mirrorEnabled: Boolean = false,
    onMirrorToggle: ((Boolean) -> Unit)? = null,
    onOpenSettings: () -> Unit,
    onSelectPage: (PrimaryPage) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(
            start = 24.dp,
            end = 12.dp,
            top = 8.dp,
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column {
                Wordmark()
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PrimaryModeSwitcher(
                activePage = activePage,
                qiblaEnabled = qiblaEnabled,
                mirrorEnabled = mirrorEnabled,
                onSelectPage = onSelectPage,
            )
            if (onMirrorToggle != null) {
                OutlinedIconButton(
                    onClick = { onMirrorToggle(!mirrorEnabled) },
                    modifier = Modifier.testTag(UiTags.HOME_MIRROR_TOGGLE),
                    border = BorderStroke(1.dp, Dash.teal),
                ) {
                    Icon(
                        painter = painterResource(
                            if (mirrorEnabled) R.drawable.ic_head_unit else R.drawable.ic_car,
                        ),
                        contentDescription = if (mirrorEnabled) {
                            stringResource(R.string.settings_mirror_mode)
                        } else {
                            stringResource(R.string.home_open_connected)
                        },
                        tint = Dash.teal,
                    )
                }
            }
            OutlinedIconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag(UiTags.HOME_SETTINGS),
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.settings), tint = Dash.teal)
            }
        }
    }
}

/** The app-name wordmark with byline, shared by the top bar and [BrandBar]. */
@Composable
fun Wordmark() {
    Text(
        stringResource(R.string.app_name).uppercase(),
        color = Dash.teal,
        fontSize = 13.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.5.sp,
    )
    Byline()
}

/** Rounded dashboard-card surface shared by [DashGroup] and the setup/help cards. */
@Composable
fun Modifier.dashCard(
    containerColor: Color = Dash.tile,
    border: BorderStroke? = BorderStroke(1.dp, Dash.tileBorder),
): Modifier {
    val shape = RoundedCornerShape(18.dp)
    return clip(shape)
        .background(containerColor)
        .then(if (border != null) Modifier.border(border, shape) else Modifier)
}

/** Page with a back arrow and a title; Settings, Help, About and Changelog share it. */
@Composable
fun SubScreen(
    title: String,
    onBack: () -> Unit,
    tag: String? = null,
    showBack: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(Modifier.fillMaxSize().dashGlow(), color = Color.Transparent, contentColor = Dash.text) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .let { if (tag != null) it.testTag(tag) else it },
        ) {
            if (showBack) {
                Row(
                    Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag(UiTags.BACK)) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = null,
                            tint = Dash.teal,
                        )
                    }
                    Spacer(Modifier.width(2.dp))
                    Text(
                        title.uppercase(),
                        color = Dash.teal,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.5.sp,
                    )
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), content = content)
        }
    }
}

/** A dashboard tile holding a few rows. */
@Composable
fun DashGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .dashCard(),
        content = content,
    )
}

// ==================== Dashboard Ring (shared shell) ====================

/** Outer shell shared by every dashboard ring: metal bezel background,
 * gradient border, circle clip, press-down scale animation, long-press
 * haptic, and click handling. Only the inner [content] differs between
 * the status ring, the speedometer ring, and the dots speedometer.
 */
@Composable
internal fun DashboardRing(
    modifier: Modifier = Modifier,
    size: Dp = RING_BEZEL_DIAMETER,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        if (pressed) RING_PRESS_SCALE else RING_REST_SCALE,
        animationSpec = tween(RING_PRESS_MS),
        label = "press",
    )
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .size(size)
            .background(
                Brush.radialGradient(listOf(Dash.ringBezel1, Dash.ringBezel2)),
                CircleShape,
            )
            .border(
                BorderStroke(
                    RING_BEZEL_BORDER_WIDTH,
                    Brush.linearGradient(listOf(Dash.ringBorder1, Dash.ringBorder2, Dash.ringBorder1)),
                ),
                CircleShape,
            )
            .clip(CircleShape)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onClick.invoke()
                        },
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** Diameter of every dashboard ring (status, speedometer, dots). */
internal val RING_BEZEL_DIAMETER = 216.dp

/** Border width of every dashboard ring. */
internal val RING_BEZEL_BORDER_WIDTH = 2.dp

/** Press-down scale when the ring is tapped. */
internal const val RING_PRESS_SCALE = 0.96f

/** Resting scale of the ring. */
internal const val RING_REST_SCALE = 1f

/** Press animation duration in ms. */
internal const val RING_PRESS_MS = 90
