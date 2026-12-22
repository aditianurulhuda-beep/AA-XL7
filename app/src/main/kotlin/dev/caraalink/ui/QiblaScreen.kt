package dev.caraalink.ui

import android.Manifest
import android.content.Context
import android.content.res.Configuration
import android.hardware.SensorManager
import android.location.Geocoder
import java.util.Locale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aditixl7.R
import dev.caraalink.sensor.CompassSensor
import dev.caraalink.sensor.GeoPoint
import dev.caraalink.sensor.isQiblaAligned
import dev.caraalink.sensor.magneticDeclinationDegrees
import dev.caraalink.sensor.qiblaBearingDegrees
import dev.caraalink.sensor.qiblaDistanceKm
import dev.caraalink.sensor.trueHeadingDegrees
import dev.caraalink.ui.theme.Dash
import java.text.NumberFormat
import kotlin.math.round
import kotlin.math.roundToInt

private const val DECLINATION_KEY_SCALE = 10.0
private const val PORTRAIT_COMPASS_SIZE_DP = 260
private const val LANDSCAPE_COMPASS_SIZE_DP = 280

private data class QiblaViewState(
    val trueHeadingDegrees: Float,
    val bearingDegrees: Float?,
    val distanceKm: Double?,
    val aligned: Boolean,
    val lowAccuracy: Boolean,
    val isLiveLocation: Boolean,
    val hasLocationPermission: Boolean,
    val cityName: String?,
)

@Composable
private fun rememberCityName(location: GeoPoint?, context: Context): String? {
    var cityName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(location) {
        val point = location
        cityName = if (point == null) {
            null
        } else {
            runCatching {
                if (!Geocoder.isPresent()) null else {
                    Geocoder(context, Locale.getDefault())
                        .getFromLocation(point.latitude, point.longitude, 1)
                        ?.firstOrNull()
                        ?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
                }
            }.getOrNull()
        }
    }
    return cityName
}

/**
 * Halaman opsional (diaktifkan dari Settings) untuk panduan arah kiblat.
 * Bearing dihitung dari lokasi pengguna ke Ka'bah, dikoreksi dengan deklinasi
 * magnetik agar sejajar dengan Utara sejati. Jadwal sholat akan menyusul di
 * halaman yang sama memakai koordinat lokasi ini.
 */
@Composable
fun QiblaScreen(
    onSelectPage: (PrimaryPage) -> Unit,
    onOpenSettings: () -> Unit,
    qiblaEnabled: Boolean = true,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val compassSensor = remember(context) { CompassSensor(context) }
    val locationProvider = remember(context) { GeoLocationProvider(context) }
    var hasLocationPermission by remember { mutableStateOf(GeoLocationProvider.hasLocationPermission(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        hasLocationPermission = GeoLocationProvider.hasLocationPermission(context)
        if (hasLocationPermission) locationProvider.start()
    }

    QiblaSensorsEffect(
        compassSensor = compassSensor,
        locationProvider = locationProvider,
        context = context,
        lifecycle = lifecycle,
        onPermissionChanged = { hasLocationPermission = it },
    )

    val magneticHeading by compassSensor.heading.collectAsStateWithLifecycle(0f)
    val currentAccuracy by compassSensor.accuracy.collectAsStateWithLifecycle(null)
    val location by locationProvider.location.collectAsStateWithLifecycle(null)
    val isLiveLocation by locationProvider.hasLiveFix.collectAsStateWithLifecycle(false)
    val cityName = rememberCityName(location, context)

    // Deklinasi berubah sangat lambat; hitung ulang hanya bila lokasi berpindah
    // ~11 km, bukan setiap kali GPS memberi fix.
    val declinationKey = location?.let {
        round(it.latitude * DECLINATION_KEY_SCALE) to round(it.longitude * DECLINATION_KEY_SCALE)
    }
    val declination = remember(declinationKey) {
        location?.let { magneticDeclinationDegrees(it.latitude, it.longitude) } ?: 0f
    }
    val trueHeading = if (location != null) {
        trueHeadingDegrees(magneticHeading, declination)
    } else {
        magneticHeading
    }
    val bearing = location?.let { qiblaBearingDegrees(it.latitude, it.longitude) }
    val accuracy = currentAccuracy
    val state = QiblaViewState(
        trueHeadingDegrees = trueHeading,
        bearingDegrees = bearing,
        distanceKm = location?.let { qiblaDistanceKm(it.latitude, it.longitude) },
        aligned = bearing != null && isQiblaAligned(trueHeading, bearing),
        lowAccuracy = accuracy != null && accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW,
        isLiveLocation = isLiveLocation,
        hasLocationPermission = hasLocationPermission,
        cityName = cityName,
    )

    PrimaryPageScaffold(
        activePage = PrimaryPage.QIBLA,
        qiblaEnabled = qiblaEnabled,
        onOpenSettings = onOpenSettings,
        onSelectPage = onSelectPage,
    ) {
        QiblaContent(
            state = state,
            onGrantPermission = {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ),
                )
            },
        )
    }
}

@Composable
private fun QiblaSensorsEffect(
    compassSensor: CompassSensor,
    locationProvider: GeoLocationProvider,
    context: Context,
    lifecycle: Lifecycle,
    onPermissionChanged: (Boolean) -> Unit,
) {
    DisposableEffect(compassSensor, locationProvider, lifecycle) {
        val start = {
            onPermissionChanged(GeoLocationProvider.hasLocationPermission(context))
            compassSensor.start()
            locationProvider.start()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> start()
                Lifecycle.Event.ON_STOP -> {
                    compassSensor.stop()
                    locationProvider.stop()
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) start()
        onDispose {
            lifecycle.removeObserver(observer)
            compassSensor.stop()
            locationProvider.stop()
        }
    }
}

@Composable
private fun QiblaContent(state: QiblaViewState, onGrantPermission: () -> Unit) {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val compassSize = (if (isLandscape) LANDSCAPE_COMPASS_SIZE_DP else PORTRAIT_COMPASS_SIZE_DP).dp
    if (isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DashGroup {
                    QiblaReadout(state, onGrantPermission)
                }
                if (state.lowAccuracy) {
                    Spacer(Modifier.height(8.dp))
                    DashGroup {
                        Text(
                            text = stringResource(R.string.qibla_calibrate),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Dash.amber,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                SectionHeader(stringResource(R.string.qibla_prayer_times_title))
                DashGroup {
                    Text(
                        text = stringResource(R.string.qibla_prayer_times_soon),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Dash.muted,
                        modifier = Modifier.padding(16.dp).testTag(UiTags.QIBLA_PRAYER_TIMES_WIP),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CompassIndicator(
                    headingDegrees = state.trueHeadingDegrees,
                    size = compassSize,
                    qiblaBearingDegrees = state.bearingDegrees,
                    tag = UiTags.QIBLA_COMPASS,
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(16.dp))
            CompassIndicator(
                headingDegrees = state.trueHeadingDegrees,
                size = compassSize,
                qiblaBearingDegrees = state.bearingDegrees,
                tag = UiTags.QIBLA_COMPASS,
            )
            Spacer(Modifier.height(16.dp))
            DashGroup {
                QiblaReadout(state, onGrantPermission)
            }
            if (state.lowAccuracy) {
                Spacer(Modifier.height(8.dp))
                DashGroup {
                    Text(
                        text = stringResource(R.string.qibla_calibrate),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Dash.amber,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            SectionHeader(stringResource(R.string.qibla_prayer_times_title))
            DashGroup {
                Text(
                    text = stringResource(R.string.qibla_prayer_times_soon),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Dash.muted,
                    modifier = Modifier.padding(16.dp).testTag(UiTags.QIBLA_PRAYER_TIMES_WIP),
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun QiblaReadout(state: QiblaViewState, onGrantPermission: () -> Unit) {
    Column(
        modifier = Modifier.padding(16.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val bearing = state.bearingDegrees
        val distanceKm = state.distanceKm
        if (state.cityName != null) {
            Text(
                text = state.cityName,
                style = MaterialTheme.typography.titleMedium,
                color = Dash.text,
                textAlign = TextAlign.Center,
            )
        }
        if (bearing != null && distanceKm != null) {
            Text(
                text = stringResource(
                    R.string.qibla_summary,
                    bearing.toInt(),
                    NumberFormat.getIntegerInstance().format(distanceKm.roundToInt()),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = Dash.muted,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(if (state.aligned) R.string.qibla_aligned else R.string.qibla_align_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = if (state.aligned) Dash.success else Dash.muted,
                textAlign = TextAlign.Center,
            )
            if (!state.isLiveLocation) {
                Text(
                    text = stringResource(R.string.qibla_cached_location),
                    style = MaterialTheme.typography.bodySmall,
                    color = Dash.muted,
                    textAlign = TextAlign.Center,
                )
            }
        } else if (state.hasLocationPermission) {
            Text(
                text = stringResource(R.string.qibla_location_waiting),
                style = MaterialTheme.typography.bodyMedium,
                color = Dash.muted,
                textAlign = TextAlign.Center,
            )
        } else {
            Text(
                text = stringResource(R.string.qibla_location_permission),
                style = MaterialTheme.typography.bodyMedium,
                color = Dash.muted,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onGrantPermission) {
                Text(stringResource(R.string.qibla_location_grant))
            }
        }
    }
}
