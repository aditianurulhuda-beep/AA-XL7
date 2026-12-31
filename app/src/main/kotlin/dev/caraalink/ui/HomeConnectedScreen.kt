package dev.caraalink.ui

import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aditixl7.R
import dev.caraalink.connection.CarDisplayNames
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.sensor.CompassSensor
import dev.caraalink.sensor.GeoPoint
import dev.caraalink.sensor.GyroSensor
import dev.caraalink.sensor.greatCircleDistanceKm
import dev.caraalink.sensor.initialBearingDegrees
import dev.caraalink.sensor.magneticDeclinationDegrees
import dev.caraalink.sensor.targetDeviationDegrees
import dev.caraalink.sensor.trueHeadingDegrees
import dev.caraalink.settings.AppearanceSettings
import dev.caraalink.settings.DebugSettings
import dev.caraalink.settings.LanguageSettings
import dev.caraalink.settings.PreferenceKeys
import dev.caraalink.settings.TargetDestinationSettings
import dev.caraalink.settings.prefs
import dev.caraalink.target.TargetDestination
import dev.caraalink.ui.theme.Dash
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.StateFlow

/**
 * Standalone connected dashboard page. Owns the GPS speed provider and
 * renders the dashboard under the shared top bar with back/settings.
 */
@Composable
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

    val gyroSensor = remember(context) { GyroSensor(context, smoothingFactor = 0.5f, deadbandDegrees = 1f) }
    val compassSensor = remember(context) { CompassSensor(context) }
    StartSensors(gyroSensor, compassSensor)
    val tiltLr by gyroSensor.tiltLr.collectAsStateWithLifecycle(0f)
    val tiltFb by gyroSensor.tiltFb.collectAsStateWithLifecycle(0f)
    val heading by compassSensor.heading.collectAsStateWithLifecycle(0f)

    val targetState = rememberDashboardTarget(heading)
    val targetInfo = rememberTopBarTargetInfo(targetState.target)

    val mockMode = DebugSettings.mockMode(context)
    val control = rememberConnectDisconnectControl(context, mockMode, connection)
    val connectDisconnectOnClick = control.onClick
    val connectDisconnectContentDescription = control.contentDescriptionRes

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
                targetInfo = targetInfo,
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
            connectDisconnect = if (isLandscape) {
                ConnectDisconnectSlot(
                    onClick = connectDisconnectOnClick,
                    contentDescription = connectDisconnectContentDescription,
                    tag = UiTags.DASHBOARD_CONNECT_DISCONNECT,
                )
            } else null,
        )
        HomeConnectedScreen(
            connection = connection,
            speedKmhFlow = speedProvider.speedKmh,
            readings = DashboardReadings(
                tiltLr = tiltLr,
                tiltFb = tiltFb,
                heading = targetState.compassHeading,
                targetBearingDegrees = targetState.target?.bearingDegrees,
            ),
            onZeroTilt = { gyroSensor.zero() },
            onClearTarget = { TargetDestinationSettings.clear(context) },
        )
    }
}

/**
 * Halaman home saat connected: 3 indikator lingkaran (clinometer, kompas,
 * speedometer) + nama mobil di bawah speedometer. Portrait = atas ke bawah,
 * landscape = kiri ke kanan.
 */
internal data class DashboardReadings(
    val tiltLr: Float = 0f,
    val tiltFb: Float = 0f,
    val heading: Float = 0f,
    val targetBearingDegrees: Float? = null,
)

@Composable
internal fun HomeConnectedScreen(
    connection: ConnectionSnapshot,
    speedKmhFlow: StateFlow<Float>,
    readings: DashboardReadings = DashboardReadings(),
    onZeroTilt: () -> Unit = {},
    onClearTarget: () -> Unit = {},
) {
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val mockMode = DebugSettings.mockMode(context)
    val control = rememberConnectDisconnectControl(context, mockMode, connection)
    val connectDisconnectOnClick = control.onClick
    val connectDisconnectContentDescription = control.contentDescriptionRes

    val carName = CarDisplayNames.resolve(AppearanceSettings.carDisplayName(context), connection.carName)
    val circleSize: Dp = speedometerCircleSize(isLandscape)

    val indicators = ConnectedIndicators(
        tiltLr = readings.tiltLr,
        tiltFb = readings.tiltFb,
        heading = readings.heading,
        targetBearingDegrees = readings.targetBearingDegrees,
        onClearTarget = onClearTarget,
        speedKmhFlow = speedKmhFlow,
        carName = carName,
        circleSize = circleSize,
    )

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
                    OutlinedIconButton(
                        onClick = connectDisconnectOnClick,
                        modifier = Modifier
                            .padding(top = 4.dp, bottom = 4.dp)
                            .testTag(UiTags.HOME_CONNECTED_DISCONNECT),
                        border = BorderStroke(1.dp, Dash.teal),
                        shape = CircleShape,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_start_stop),
                            contentDescription = stringResource(connectDisconnectContentDescription),
                            tint = Dash.teal,
                        )
                    }
                }
                OutlinedIconButton(
                    onClick = onZeroTilt,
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

private data class TargetCompassState(
    val destination: TargetDestination,
    val bearingDegrees: Float,
    val distanceKm: Double,
    val deviationDegrees: Float,
)

private data class DashboardTargetState(
    val compassHeading: Float,
    val target: TargetCompassState?,
)

@Composable
private fun rememberDashboardTarget(heading: Float): DashboardTargetState {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val destination = rememberTargetDestination()
    val locationProvider = remember(context) { GeoLocationProvider(context) }
    TargetLocationEffect(active = destination != null, locationProvider, lifecycle)
    val location by locationProvider.location.collectAsStateWithLifecycle(null)
    val declinationKey = location?.let {
        round(it.latitude * DECLINATION_KEY_SCALE) to round(it.longitude * DECLINATION_KEY_SCALE)
    }
    val declination = remember(declinationKey) {
        location?.let { magneticDeclinationDegrees(it.latitude, it.longitude) } ?: 0f
    }
    val trueHeading = if (location != null) {
        trueHeadingDegrees(heading, declination)
    } else {
        heading
    }
    val target = remember(destination, location, trueHeading) {
        targetCompassState(destination, location, trueHeading)
    }
    return DashboardTargetState(
        compassHeading = if (target != null) trueHeading else heading,
        target = target,
    )
}

private fun targetCompassState(
    destination: TargetDestination?,
    location: GeoPoint?,
    heading: Float,
): TargetCompassState? {
    if (destination == null || location == null) return null
    val bearing = initialBearingDegrees(
        location.latitude,
        location.longitude,
        destination.latitude,
        destination.longitude,
    )
    return TargetCompassState(
        destination = destination,
        bearingDegrees = bearing,
        distanceKm = greatCircleDistanceKm(
            location.latitude,
            location.longitude,
            destination.latitude,
            destination.longitude,
        ),
        deviationDegrees = targetDeviationDegrees(heading, bearing),
    )
}

@Composable
private fun rememberTopBarTargetInfo(target: TargetCompassState?): TopBarTargetInfo? {
    if (target == null) return null
    val context = LocalContext.current
    val distance = formatTargetDistance(context, target.distanceKm)
    val deviation = formatTargetDeviation(context, target.deviationDegrees)
    return TopBarTargetInfo(
        name = target.destination.name,
        distance = distance,
        deviation = deviation,
    )
}

private fun formatTargetDistance(context: android.content.Context, distanceKm: Double): String {
    val locale = targetLocale(context)
    return if (distanceKm < METERS_THRESHOLD_KM) {
        val meters = (distanceKm * METERS_PER_KM).roundToInt()
        context.getString(
            R.string.target_distance_m,
            NumberFormat.getIntegerInstance(locale).format(meters),
        )
    } else {
        val format = NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 1
        }
        context.getString(R.string.target_distance_km, format.format(distanceKm))
    }
}

private fun formatTargetDeviation(context: android.content.Context, deviationDegrees: Float): String {
    val rounded = abs(deviationDegrees).roundToInt()
    return when {
        rounded == 0 -> context.getString(R.string.target_deviation_zero)
        deviationDegrees > 0f -> context.getString(R.string.target_deviation_right, rounded)
        else -> context.getString(R.string.target_deviation_left, rounded)
    }
}

private fun targetLocale(context: android.content.Context): Locale {
    val lang = LanguageSettings.effectiveLanguage(context)
    return if (lang.isBlank()) {
        Locale.getDefault()
    } else {
        Locale.forLanguageTag(if (lang == "in") "id" else lang)
    }
}

@Composable
private fun rememberTargetDestination(): TargetDestination? {
    val context = LocalContext.current
    var destination by remember(context) { mutableStateOf(TargetDestinationSettings.load(context)) }
    DisposableEffect(context) {
        val sharedPrefs = prefs(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key in TARGET_PREF_KEYS) {
                destination = TargetDestinationSettings.load(context)
            }
        }
        sharedPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            sharedPrefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }
    return destination
}

@Composable
private fun TargetLocationEffect(
    active: Boolean,
    locationProvider: GeoLocationProvider,
    lifecycle: Lifecycle,
) {
    DisposableEffect(active, locationProvider, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (active) locationProvider.start()
                Lifecycle.Event.ON_STOP -> locationProvider.stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (active && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            locationProvider.start()
        }
        onDispose {
            lifecycle.removeObserver(observer)
            locationProvider.stop()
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
    val targetBearingDegrees: Float?,
    val onClearTarget: () -> Unit,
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
        CompassIndicator(
            headingDegrees = i.heading,
            options = CompassIndicatorOptions(
                size = i.circleSize,
                targetBearingDegrees = i.targetBearingDegrees,
                onTargetLongPress = i.onClearTarget,
            ),
        )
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
        CompassIndicator(
            headingDegrees = i.heading,
            options = CompassIndicatorOptions(
                size = i.circleSize,
                targetBearingDegrees = i.targetBearingDegrees,
                onTargetLongPress = i.onClearTarget,
            ),
        )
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

private val INDICATOR_GAP = 24.dp
private const val DECLINATION_KEY_SCALE = 10.0
private const val METERS_THRESHOLD_KM = 1.0
private const val METERS_PER_KM = 1000.0
private val TARGET_PREF_KEYS = setOf(
    PreferenceKeys.TARGET_DESTINATION_NAME,
    PreferenceKeys.TARGET_DESTINATION_LAT,
    PreferenceKeys.TARGET_DESTINATION_LON,
)
