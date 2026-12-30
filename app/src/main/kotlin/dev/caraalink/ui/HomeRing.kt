package dev.caraalink.ui

import dev.caraalink.settings.NetworkSettings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import android.content.res.Configuration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.aditixl7.R
import dev.caraalink.ui.theme.Dash
import kotlinx.coroutines.flow.StateFlow

private const val SEARCH_TICK_MS = 1_000L

private const val SEARCH_STAGE_EARLY_END_SEC = 15L
private const val SEARCH_STAGE_MID_END_SEC = 45L
private const val SECONDS_PER_MINUTE = 60L


internal fun formatElapsed(sec: Long): String =
    "%d:%02d".format(java.util.Locale.ROOT, sec / SECONDS_PER_MINUTE, sec % SECONDS_PER_MINUTE)

/** All possible search-stage instruction resources, in stage order. */
private val SEARCH_STAGE_RES = listOf(
    R.string.home_search_car_hint,
    R.string.home_search_stage_mid,
    R.string.home_search_stage_late,
)

/** Staged instruction shown while searching/connecting, by elapsed seconds. */
internal fun searchStageRes(elapsedSec: Long): Int = when {
    elapsedSec < SEARCH_STAGE_EARLY_END_SEC -> SEARCH_STAGE_RES[0]
    elapsedSec < SEARCH_STAGE_MID_END_SEC -> SEARCH_STAGE_RES[1]
    else -> SEARCH_STAGE_RES[2]
}


private data class StateRingSpec(
    val mode: RingMode,
    val icon: Painter,
    val labelRes: Int,
    val clickable: Boolean,
)

/** The start/stop ring for [state]; tapping it reports through [onTap] (handled once by the parent). */
@Composable
private fun StateRing(
    state: HomeState,
    ready: Boolean,
    onTap: (HomeState) -> Unit,
    ringSize: Dp,
    speedKmhFlow: StateFlow<Float>? = null,
) {
    val car = painterResource(R.drawable.ic_start_stop)
    val spec = when (state) {
        HomeState.READY -> StateRingSpec(
            RingMode.IDLE, car,
            if (ready) R.string.ring_ready else R.string.ring_ready_setup,
            clickable = true,
        )
        HomeState.SEARCHING -> StateRingSpec(RingMode.SEARCHING, car, R.string.ring_searching, clickable = true)
        HomeState.CONNECTING -> StateRingSpec(RingMode.CONNECTING, car, R.string.ring_connecting, clickable = true)
        HomeState.CONNECTED -> StateRingSpec(RingMode.FULL, car, R.string.ring_connected, clickable = true)
        HomeState.NOT_FOUND -> StateRingSpec(
            RingMode.ALERT,
            rememberVectorPainter(Icons.Rounded.Refresh),
            R.string.ring_not_found,
            clickable = true,
        )
        HomeState.WIFI_OFF -> StateRingSpec(
            RingMode.ALERT,
            rememberVectorPainter(Icons.Rounded.Warning),
            R.string.ring_wifi_off,
            clickable = false,
        )
    }

    if (state == HomeState.CONNECTED && speedKmhFlow != null) {
        SpeedometerRingDots(
            speedKmhFlow = speedKmhFlow,
            modifier = Modifier
                .size(ringSize)
                .testTag(UiTags.HOME_RING),
            size = ringSize,
            onClick = { onTap(state) },
        )
    } else {
        StatusRing(
            spec.mode,
            spec.icon,
            stringResource(spec.labelRes),
            modifier = Modifier.testTag(UiTags.HOME_RING),
            onClick = if (spec.clickable) ({ onTap(state) }) else null,
        )
    }
}


/**
 * Elapsed seconds since the current SEARCHING/CONNECTING run began,
 * ticking once a second; resets when the state leaves searching.
 */
@Composable
private fun rememberSearchElapsedSec(state: HomeState): Long {
    var startMs by remember { mutableLongStateOf(0L) }
    var elapsedSec by remember { mutableLongStateOf(0L) }
    val searching = state == HomeState.SEARCHING || state == HomeState.CONNECTING
    LaunchedEffect(state) {
        if (!searching) {
            startMs = 0L
            elapsedSec = 0L
        }
    }
    PollingEffect(SEARCH_TICK_MS, active = searching) {
        if (startMs == 0L) startMs = System.currentTimeMillis()
        elapsedSec = (System.currentTimeMillis() - startMs) / SEARCH_TICK_MS
    }
    return elapsedSec
}


/** Running elapsed timer plus the staged instruction while searching/connecting. */
@Composable
private fun SearchHint(state: HomeState, elapsedSec: Long, reserve: Boolean = false) {
    val searching = state == HomeState.SEARCHING || state == HomeState.CONNECTING
    if (!searching && !reserve) return
    val stageRes = if (searching) searchStageRes(elapsedSec) else R.string.home_search_car_hint
    Spacer(Modifier.height(12.dp))
    val elapsedText = if (searching) {
        stringResource(R.string.home_search_elapsed, formatElapsed(elapsedSec))
    } else {
        stringResource(R.string.home_search_elapsed, formatElapsed(0))
    }
    Text(
        elapsedText,
        style = MaterialTheme.typography.bodyMedium,
        color = Dash.text,
        textAlign = TextAlign.Center,
        modifier = if (searching) {
            Modifier
        } else {
            Modifier.alpha(0f).clearAndSetSemantics {}
        },
    )
    Spacer(Modifier.height(4.dp))
    // Reserve space for the tallest stage instruction even when not searching,
    // so the ring above does not shift when the hint appears/disappears.
    Box(contentAlignment = Alignment.Center) {
        SEARCH_STAGE_RES.forEach { res ->
            Text(
                stringResource(res),
                style = MaterialTheme.typography.bodyMedium,
                color = Dash.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.alpha(0f).clearAndSetSemantics {},
            )
        }
        if (searching) {
            Text(
                stringResource(stageRes),
                style = MaterialTheme.typography.bodyMedium,
                color = Dash.muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Ring plus its title/body block, shared by portrait and landscape. */
@Composable
internal fun RingTitleBlock(
    p: HomeLayoutParams,
    hintRes: Int? = p.hintRes,
) {
    val context = LocalContext.current
    val portrait = LocalConfiguration.current.orientation != Configuration.ORIENTATION_LANDSCAPE
    val searchElapsedSec = rememberSearchElapsedSec(p.displayState)
    BoxWithConstraints {
        val preferred = speedometerCircleSize(isLandscape = !portrait)
        // The landscape home puts the ring in a narrow side column; cap the
        // dashboard size so the ring stays circular instead of being clamped
        // into an ellipse by the parent.
        val ringSize = preferred.coerceAtMost(maxWidth).coerceAtMost(maxHeight)
        StateRing(
            p.displayState,
            p.missingText == null,
            p.onRingTap,
            ringSize = ringSize,
            speedKmhFlow = p.speedKmhFlow,
        )
    }
    Spacer(Modifier.height(if (portrait) 22.dp else 8.dp))
    Text(
        p.homeTitle,
        modifier = Modifier.testTag(UiTags.HOME_TITLE),
        style = if (portrait) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
        color = Dash.text,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        stringResource(p.displayState.bodyRes()),
        style = if (portrait) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
        color = Dash.muted,
        textAlign = TextAlign.Center,
    )
    if (p.missingText != null) {
        Spacer(Modifier.height(6.dp))
        Text(
            p.missingText,
            style = MaterialTheme.typography.bodySmall,
            color = Dash.amber,
            textAlign = TextAlign.Center,
        )
    }
    if (hintRes != null) {
        Spacer(Modifier.height(6.dp))
        HomeHintText(hintRes)
    }
    SearchHint(p.displayState, searchElapsedSec, reserve = !portrait)
    if (p.hotspotHint && !NetworkSettings.isLanReady(context)) {
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.home_hotspot_required_body),
            style = MaterialTheme.typography.bodyMedium,
            color = Dash.amber,
            textAlign = TextAlign.Center,
        )
    }
}
