package dev.caraalink.ui

import dev.caraalink.settings.AppearanceSettings

import android.content.res.Configuration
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aditixl7.R
import dev.caraalink.connection.CarDisplayNames
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.connection.ConnectionPhase
import dev.caraalink.connection.WirelessPhase
import dev.caraalink.sensor.CompassSensor
import dev.caraalink.sensor.GyroSensor
import dev.caraalink.settings.DebugSettings
import dev.caraalink.ui.theme.Dash
import kotlinx.coroutines.flow.StateFlow

/**
 * Standalone connected dashboard page. Owns the GPS speed provider and
 * renders the dashboard under the shared top bar with back/settings.
 */
@Composable
@Suppress("CyclomaticComplexMethod")
fun HomeConnectedPage(
    connection: ConnectionSnapshot,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    primaryModeActions: PrimaryModeActions = PrimaryModeActions(),
) {
    val context = LocalContext.current
    val speedProvider = remember(context) { SpeedProvider(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    DisposableEffect(speedProvider, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> speedProvider.start()
                Lifecycle.Event.ON_STOP -> speedProvider.stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            speedProvider.start()
        }
        onDispose {
            lifecycle.removeObserver(observer)
            speedProvider.stop()
        }
    }

    val mockMode = DebugSettings.mockMode(context)
    val startConnect = rememberStartConnect(context, mockMode)
    val connectDisconnectOnClick: () -> Unit = {
        val mockActive = mockMode && MockLinkSessionHolder.state != null
        if (mockActive) {
            val st = MockLinkSessionHolder.state
            if (st == HomeState.SEARCHING || st == HomeState.CONNECTING || st == HomeState.CONNECTED) {
                MockLinkSessionHolder.state = null
            } else {
                MockLinkSessionHolder.state = HomeState.SEARCHING
            }
        } else {
            val active = connection.phase.isCarConnected() ||
                connection.wireless in setOf(
                    WirelessPhase.SEARCHING,
                    WirelessPhase.CONNECTING,
                    WirelessPhase.RECONNECTING,
                )
            if (active) {
                stopLink(context, keepAa = connection.phase.isCarConnected())
            } else {
                startConnect()
            }
        }
    }
    val connectDisconnectCd = if (mockMode && MockLinkSessionHolder.state != null) {
        when (MockLinkSessionHolder.state) {
            HomeState.SEARCHING, HomeState.CONNECTING -> R.string.ring_searching
            HomeState.CONNECTED -> R.string.ring_connected
            else -> R.string.ring_ready
        }
    } else if (connection.phase.isCarConnected()) {
        R.string.ring_connected
    } else if (
        connection.wireless in setOf(
            WirelessPhase.SEARCHING,
            WirelessPhase.CONNECTING,
            WirelessPhase.RECONNECTING,
        )
    ) {
        R.string.ring_searching
    } else {
        R.string.ring_ready
    }

    Column(
        Modifier
            .fillMaxSize()
            .dashGlow()
            .systemBarsPadding(),
    ) {
        DashTopBar(
            activePage = PrimaryPage.DASHBOARD,
            modes = TopBarModes(
                qiblaEnabled = primaryModeActions.qiblaEnabled,
                mirrorEnabled = primaryModeActions.mirrorEnabled,
            ),
            onOpenSettings = onOpenSettings,
            onSelectPage = { page ->
                when (page) {
                    PrimaryPage.HOME -> onBack()
                    PrimaryPage.DASHBOARD -> Unit
                    PrimaryPage.QIBLA -> primaryModeActions.onOpenQibla()
                    PrimaryPage.MIRROR -> primaryModeActions.onOpenMirror()
                }
            },
            connectDisconnectOnClick = if (isLandscape) connectDisconnectOnClick else null,
            connectDisconnectCd = if (isLandscape) connectDisconnectCd else null,
            connectDisconnectTags = if (isLandscape) listOf(
                UiTags.HOME_DISCONNECT,
                UiTags.HOME_CONNECT_DISCONNECT,
                UiTags.HOME_CONNECT_TOGGLE,
                UiTags.HOME_CONNECTED_DISCONNECT,
                UiTags.HOME_CONNECTED_CONNECT_DISCONNECT,
                UiTags.DASHBOARD_CONNECT_DISCONNECT,
                UiTags.DASHBOARD_CONNECT_TOGGLE,
                UiTags.DASHBOARD_DISCONNECT,
            ) else emptyList(),
        )
        HomeConnectedScreen(
            connection = connection,
            speedKmhFlow = speedProvider.speedKmh,
        )
    }
}

/**
 * Halaman home saat connected: 4 indikator lingkaran (tilt LR, tilt FB, kompas, speedometer)
 * + nama mobil di bawah speedometer. Portrait = atas ke bawah, landscape = kiri ke kanan.
 */
@Composable
@Suppress("CyclomaticComplexMethod")
fun HomeConnectedScreen(
    connection: ConnectionSnapshot,
    speedKmhFlow: StateFlow<Float>,
) {
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val mockMode = DebugSettings.mockMode(context)
    val startConnect = rememberStartConnect(context, mockMode)
    val connectDisconnectOnClick: () -> Unit = {
        val mockActive = mockMode && MockLinkSessionHolder.state != null
        if (mockActive) {
            val st = MockLinkSessionHolder.state
            if (st == HomeState.SEARCHING || st == HomeState.CONNECTING || st == HomeState.CONNECTED) {
                MockLinkSessionHolder.state = null
            } else {
                MockLinkSessionHolder.state = HomeState.SEARCHING
            }
        } else {
            val active = connection.phase.isCarConnected() ||
                connection.wireless in setOf(
                    WirelessPhase.SEARCHING,
                    WirelessPhase.CONNECTING,
                    WirelessPhase.RECONNECTING,
                )
            if (active) {
                stopLink(context, keepAa = connection.phase.isCarConnected())
            } else {
                startConnect()
            }
        }
    }
    val connectDisconnectCd = if (mockMode && MockLinkSessionHolder.state != null) {
        when (MockLinkSessionHolder.state) {
            HomeState.SEARCHING, HomeState.CONNECTING -> R.string.ring_searching
            HomeState.CONNECTED -> R.string.ring_connected
            else -> R.string.ring_ready
        }
    } else if (connection.phase.isCarConnected()) {
        R.string.ring_connected
    } else if (
        connection.wireless in setOf(
            WirelessPhase.SEARCHING,
            WirelessPhase.CONNECTING,
            WirelessPhase.RECONNECTING,
        )
    ) {
        R.string.ring_searching
    } else {
        R.string.ring_ready
    }

    val gyroSensor = remember(context) { GyroSensor(context, smoothingFactor = 0.5f, deadbandDegrees = 1f) }
    val compassSensor = remember(context) { CompassSensor(context) }
    StartSensors(gyroSensor, compassSensor)

    val carName = CarDisplayNames.resolve(AppearanceSettings.carDisplayName(context), connection.carName)
    val circleSize: Dp = if (isLandscape) LANDSCAPE_CIRCLE_SIZE else PORTRAIT_CIRCLE_SIZE

    val tiltLr by gyroSensor.tiltLr.collectAsStateWithLifecycle(0f)
    val tiltFb by gyroSensor.tiltFb.collectAsStateWithLifecycle(0f)
    val heading by compassSensor.heading.collectAsStateWithLifecycle(0f)

    val indicators = ConnectedIndicators(tiltLr, tiltFb, heading, speedKmhFlow, carName, circleSize)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag(UiTags.HOME_CONNECTED_SCREEN),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (isLandscape) {
                LandscapeIndicators(indicators)
            } else {
                PortraitIndicators(indicators)
            }
        }
        // Tombol toggle dasbor <-> home dipindah ke DashTopBar (HomeConnectedPage)
        // agar selaras vertikal dengan tombol settings.
        Column(
            modifier = Modifier.align(Alignment.TopEnd),
            horizontalAlignment = Alignment.End,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isLandscape) {
                    OutlinedIconButtonWithTags(
                        tags = listOf(
                            UiTags.HOME_DISCONNECT,
                            UiTags.HOME_CONNECT_DISCONNECT,
                            UiTags.HOME_CONNECT_TOGGLE,
                            UiTags.HOME_CONNECTED_DISCONNECT,
                            UiTags.HOME_CONNECTED_CONNECT_DISCONNECT,
                            UiTags.DASHBOARD_CONNECT_DISCONNECT,
                            UiTags.DASHBOARD_CONNECT_TOGGLE,
                            UiTags.DASHBOARD_DISCONNECT,
                        ),
                        onClick = connectDisconnectOnClick,
                        modifier = Modifier
                            .padding(end = 0.dp, top = 4.dp, bottom = 4.dp),
                        border = BorderStroke(1.dp, Dash.teal),
                        shape = CircleShape,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_start_stop),
                            contentDescription = stringResource(connectDisconnectCd),
                            tint = Dash.teal,
                        )
                    }
                }
                OutlinedIconButton(
                onClick = { gyroSensor.zero() },
                modifier = Modifier
                    .padding(end = 12.dp, top = 4.dp, bottom = 4.dp)
                    .testTag(UiTags.HOME_CLINO_ZERO),
                border = BorderStroke(1.dp, Dash.teal),
                shape = CircleShape,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_zero_wheel),
                    contentDescription = stringResource(R.string.clino_zero),
                    tint = Dash.teal,
                )
            }
            }
        }

        if (!isLandscape) {
            Text(
                text = indicators.carName,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(8.dp)
                    .testTag(UiTags.HOME_CONNECTED_CAR_NAME),
                style = MaterialTheme.typography.titleMedium,
                color = Dash.text,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun StartSensors(gyroSensor: GyroSensor, compassSensor: CompassSensor) {
    LaunchedEffect(Unit) {
        gyroSensor.start()
        compassSensor.start()
    }
    DisposableEffect(Unit) {
        onDispose {
            gyroSensor.stop()
            compassSensor.stop()
        }
    }
}

private data class ConnectedIndicators(
    val tiltLr: Float,
    val tiltFb: Float,
    val heading: Float,
    val speedKmhFlow: StateFlow<Float>,
    val carName: String,
    val circleSize: Dp,
)

@Composable
private fun LandscapeIndicators(
    i: ConnectedIndicators,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ClinoIndicator(
            tiltLr = i.tiltLr,
            tiltFb = i.tiltFb,
            size = i.circleSize,
        )
        CompassIndicator(i.heading, options = CompassIndicatorOptions(size = i.circleSize))
        ConnectedSpeedometerColumn(i.speedKmhFlow, i.circleSize)
    }
}

@Composable
private fun PortraitIndicators(
    i: ConnectedIndicators,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ClinoIndicator(
            tiltLr = i.tiltLr,
            tiltFb = i.tiltFb,
            size = i.circleSize,
        )
        Spacer(Modifier.height(INDICATOR_GAP))
        CompassIndicator(i.heading, options = CompassIndicatorOptions(size = i.circleSize))
        Spacer(Modifier.height(INDICATOR_GAP))
        ConnectedSpeedometerColumn(i.speedKmhFlow, i.circleSize)
    }
}

/** Speedometer saja agar tinggi indikator sejajar. */
@Composable
private fun ConnectedSpeedometerColumn(
    speedKmhFlow: StateFlow<Float>,
    circleSize: Dp,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SpeedometerRingDots(speedKmhFlow = speedKmhFlow, modifier = Modifier.size(circleSize), size = circleSize)
    }
}

private val PORTRAIT_CIRCLE_SIZE = 200.dp
private val LANDSCAPE_CIRCLE_SIZE = 260.dp
private val INDICATOR_GAP = 24.dp
