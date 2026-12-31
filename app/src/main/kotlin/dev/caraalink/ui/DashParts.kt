package dev.caraalink.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import dev.aditixl7.R
import dev.caraalink.ui.theme.Dash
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

/** Grouped connect/disconnect slot for [DashTopBar], keeping its parameter list short. */
data class ConnectDisconnectSlot(
    val onClick: () -> Unit,
    val contentDescription: Int,
    val tag: String? = null,
)

enum class Lamp { ON, OFF, ALERT }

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
@Composable
fun DashTopBar(
    activePage: PrimaryPage,
    modes: TopBarModes,
    onOpenSettings: () -> Unit,
    onSelectPage: (PrimaryPage) -> Unit,
    connectDisconnect: ConnectDisconnectSlot? = null,
) {
    val qiblaEnabled = modes.qiblaEnabled
    val mirrorEnabled = modes.mirrorEnabled
    val targetInfo = modes.targetInfo
    Column(
        Modifier.fillMaxWidth().padding(
            start = 24.dp,
            end = 12.dp,
            top = 8.dp,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth(),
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
                if (connectDisconnect != null) {
                    OutlinedIconButton(
                        onClick = connectDisconnect.onClick,
                        modifier = if (connectDisconnect.tag != null) {
                            Modifier.testTag(connectDisconnect.tag)
                        } else {
                            Modifier
                        },
                        border = BorderStroke(1.dp, Dash.teal),
                        shape = CircleShape,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_start_stop),
                            contentDescription = stringResource(connectDisconnect.contentDescription),
                            tint = Dash.teal,
                        )
                    }
                }
                PrimaryModeSwitcher(
                    activePage = activePage,
                    qiblaEnabled = qiblaEnabled,
                    mirrorEnabled = mirrorEnabled,
                    onSelectPage = onSelectPage,
                )
                OutlinedIconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag(UiTags.HOME_SETTINGS),
                    border = BorderStroke(1.dp, Dash.teal),
                    shape = CircleShape,
                ) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.settings),
                        tint = Dash.teal,
                    )
                }
            }
        }
        if (targetInfo != null) {
            Row(
                Modifier.fillMaxWidth().padding(top = TARGET_INFO_TOP_PADDING),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${targetInfo.name} · ${targetInfo.distance} · ${targetInfo.deviation}",
                    modifier = Modifier
                        .weight(1f)
                        .testTag(UiTags.HOME_TARGET_INFO),
                    color = Dash.text,
                    fontSize = TARGET_INFO_FONT_SIZE_SP,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(
                    onClick = targetInfo.onClear,
                    modifier = Modifier.size(TARGET_CLEAR_BUTTON_SIZE).testTag(UiTags.HOME_TARGET_CLEAR),
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.target_clear),
                        tint = Dash.muted,
                        modifier = Modifier.size(TARGET_CLEAR_ICON_SIZE),
                    )
                }
            }
        }
    }
}

private val TARGET_INFO_TOP_PADDING = 2.dp
private val TARGET_INFO_FONT_SIZE_SP = 11.sp
private val TARGET_CLEAR_BUTTON_SIZE = 28.dp
private val TARGET_CLEAR_ICON_SIZE = 16.dp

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
