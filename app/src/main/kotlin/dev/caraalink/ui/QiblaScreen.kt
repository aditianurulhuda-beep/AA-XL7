package dev.caraalink.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.SensorManager
import android.location.Address
import android.location.Geocoder
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import dev.aditixl7.R
import dev.caraalink.sensor.CompassSensor
import dev.caraalink.sensor.GeoPoint
import dev.caraalink.sensor.PrayerSlot
import dev.caraalink.sensor.PrayerTimes
import dev.caraalink.sensor.PrayerTimesCalculator
import dev.caraalink.sensor.activePrayer
import dev.caraalink.sensor.formatPrayerCountdown
import dev.caraalink.sensor.nextPrayerTime
import dev.caraalink.settings.LanguageSettings
import dev.caraalink.settings.QiblaSettings
import dev.caraalink.sensor.qiblaAlignmentDeltaDegrees
import dev.caraalink.sensor.magneticDeclinationDegrees
import dev.caraalink.sensor.qiblaBearingDegrees
import dev.caraalink.sensor.qiblaDistanceKm
import dev.caraalink.sensor.trueHeadingDegrees
import dev.caraalink.ui.theme.Dash
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.text.NumberFormat
import kotlin.math.round
import kotlin.math.roundToInt

private const val DECLINATION_KEY_SCALE = 10.0
private const val PRAYER_TIMES_COUNTDOWN_REFRESH_MS = 30_000L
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
private fun rememberCityName(
    location: GeoPoint?,
    context: Context,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
): String? {
    var cityName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(location) {
        val point = location
        cityName = if (point == null) {
            null
        } else {
            withContext(dispatcher) {
                runCatching {
                    if (!Geocoder.isPresent()) null else {
                        val geocoder = Geocoder(context, Locale.getDefault())
                        val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            suspendCancellableCoroutine<List<Address>?> { cont ->
                                geocoder.getFromLocation(point.latitude, point.longitude, 1) { result ->
                                    cont.resume(result)
                                }
                            }
                        } else {
                            @Suppress("DEPRECATION")
                            geocoder.getFromLocation(point.latitude, point.longitude, 1)
                        }
                        addresses?.firstOrNull()
                            ?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
                    }
                }.getOrNull()
            }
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
private const val QIBLA_ALIGN_ENTER_DEGREES = 3f
private const val QIBLA_ALIGN_EXIT_DEGREES = 5f

@Composable
fun QiblaScreen(
    onSelectPage: (PrimaryPage) -> Unit,
    onOpenSettings: () -> Unit,
    qiblaEnabled: Boolean,
    mirrorEnabled: Boolean = false,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val compassSensor = remember(context) { CompassSensor(context) }
    val locationProvider = remember(context) { GeoLocationProvider(context) }
    var hasLocationPermission by remember { mutableStateOf(GeoLocationProvider.hasLocationPermission(context)) }
    var permissionRequested by remember { mutableStateOf(QiblaSettings.locationPermissionRequested(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        permissionRequested = true
        QiblaSettings.setLocationPermissionRequested(context, true)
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
    val prayerTimes = remember(location, LocalDate.now()) {
        location?.let { PrayerTimesCalculator.calculate(it.latitude, it.longitude, LocalDate.now()) }
    }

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
    val alignmentDelta = bearing?.let { qiblaAlignmentDeltaDegrees(trueHeading, it) }
    var alignedState by remember { mutableStateOf(false) }
    LaunchedEffect(alignmentDelta) {
        alignedState = nextAlignedState(alignedState, alignmentDelta)
    }
    val state = QiblaViewState(
        trueHeadingDegrees = trueHeading,
        bearingDegrees = bearing,
        distanceKm = location?.let { qiblaDistanceKm(it.latitude, it.longitude) },
        aligned = alignedState,
        lowAccuracy = accuracy != null && accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW,
        isLiveLocation = isLiveLocation,
        hasLocationPermission = hasLocationPermission,
        cityName = cityName,
    )

    val activity = context as? android.app.Activity
    val permanentlyDenied = isPermanentlyDenied(activity, hasLocationPermission, permissionRequested)
    val onOpenAppSettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    PrimaryPageScaffold(
        topBar = PrimaryPageTopBar(
            activePage = PrimaryPage.QIBLA,
            modes = TopBarModes(qiblaEnabled = qiblaEnabled, mirrorEnabled = mirrorEnabled),
            onOpenSettings = onOpenSettings,
            onSelectPage = onSelectPage,
        ),
    ) {
        QiblaContent(
            state = state,
            prayerTimes = prayerTimes,
            onGrantPermission = {
                permissionRequested = true
                QiblaSettings.setLocationPermissionRequested(context, true)
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ),
                )
            },
            permanentlyDenied = permanentlyDenied,
            onOpenAppSettings = onOpenAppSettings,
        )
    }
}

private fun nextAlignedState(current: Boolean, delta: Float?): Boolean {
    if (delta == null) return false
    return if (current) {
        delta <= QIBLA_ALIGN_EXIT_DEGREES
    } else {
        delta <= QIBLA_ALIGN_ENTER_DEGREES
    }
}

private fun isPermanentlyDenied(
    activity: android.app.Activity?,
    hasLocationPermission: Boolean,
    permissionRequested: Boolean,
): Boolean {
    if (hasLocationPermission || !permissionRequested || activity == null) return false
    return !ActivityCompat.shouldShowRequestPermissionRationale(
        activity,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ) && !ActivityCompat.shouldShowRequestPermissionRationale(
        activity,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )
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
private fun QiblaContent(
    state: QiblaViewState,
    prayerTimes: PrayerTimes? = null,
    onGrantPermission: () -> Unit,
    permanentlyDenied: Boolean = false,
    onOpenAppSettings: () -> Unit = {},
) {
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
                PrayerTimesGroup(prayerTimes, compact = true)
                Spacer(Modifier.height(8.dp))
                DashGroup {
                    QiblaReadout(state, onGrantPermission, permanentlyDenied, onOpenAppSettings)
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CompassIndicator(
                    headingDegrees = state.trueHeadingDegrees,
                    options = CompassIndicatorOptions(
                        size = compassSize,
                        qiblaBearingDegrees = state.bearingDegrees,
                        tag = UiTags.QIBLA_COMPASS,
                        simpleCompass = true,
                        qiblaAligned = state.aligned,
                    ),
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
                options = CompassIndicatorOptions(
                    size = compassSize,
                    qiblaBearingDegrees = state.bearingDegrees,
                    tag = UiTags.QIBLA_COMPASS,
                    simpleCompass = true,
                    qiblaAligned = state.aligned,
                ),
            )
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
            PrayerTimesGroup(prayerTimes)
            Spacer(Modifier.height(12.dp))
            DashGroup {
                QiblaReadout(state, onGrantPermission, permanentlyDenied, onOpenAppSettings)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun QiblaReadout(
    state: QiblaViewState,
    onGrantPermission: () -> Unit,
    permanentlyDenied: Boolean = false,
    onOpenAppSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.padding(16.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val bearing = state.bearingDegrees
        val distanceKm = state.distanceKm
        if (bearing != null && distanceKm != null) {
            val lang = LanguageSettings.effectiveLanguage(context)
            val locale = if (lang.isBlank()) {
                Locale.getDefault()
            } else {
                Locale.forLanguageTag(if (lang == "in") "id" else lang)
            }
            val parts = buildList {
                state.cityName?.let { add(it) }
                add(
                    stringResource(
                        R.string.qibla_summary,
                        bearing.toInt(),
                        NumberFormat.getIntegerInstance(locale).format(distanceKm.roundToInt()),
                    ),
                )
                if (state.aligned) add(stringResource(R.string.qibla_aligned))
                if (!state.isLiveLocation) add(stringResource(R.string.qibla_cached_location))
            }
            Text(
                text = parts.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = Dash.muted,
                textAlign = TextAlign.Center,
            )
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
            if (permanentlyDenied) {
                Button(onClick = onOpenAppSettings) {
                    Text(stringResource(R.string.settings_open_app_settings))
                }
            } else {
                Button(onClick = onGrantPermission) {
                    Text(stringResource(R.string.qibla_location_grant))
                }
            }
        }
    }
}

@Composable
private fun PrayerTimeRow(@StringRes labelRes: Int, time: LocalTime) {
    val configuration = LocalConfiguration.current
    val formatter = remember(configuration) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodyMedium,
            color = Dash.text,
        )
        Text(
            text = time.format(formatter),
            style = MaterialTheme.typography.bodyMedium,
            color = Dash.teal,
        )
    }
}

@get:StringRes
private val PrayerSlot.labelRes: Int
    get() = when (this) {
        PrayerSlot.FAJR -> R.string.prayer_fajr
        PrayerSlot.DHUHR -> R.string.prayer_dhuhr
        PrayerSlot.ASR -> R.string.prayer_asr
        PrayerSlot.MAGHRIB -> R.string.prayer_maghrib
        PrayerSlot.ISHA -> R.string.prayer_isha
    }

@Composable
private fun PrayerTimesGroup(prayerTimes: PrayerTimes?, compact: Boolean = false) {
    DashGroup {
        if (prayerTimes != null) {
            Column(
                Modifier.padding(if (compact) 8.dp else 16.dp).testTag(UiTags.QIBLA_PRAYER_TIMES),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                prayerTimes.fajr?.let { PrayerTimeRow(R.string.prayer_fajr, it) }
                prayerTimes.sunrise?.let { PrayerTimeRow(R.string.prayer_sunrise, it) }
                PrayerTimeRow(R.string.prayer_dhuhr, prayerTimes.dhuhr)
                prayerTimes.asr?.let { PrayerTimeRow(R.string.prayer_asr, it) }
                prayerTimes.maghrib?.let { PrayerTimeRow(R.string.prayer_maghrib, it) }
                prayerTimes.isha?.let { PrayerTimeRow(R.string.prayer_isha, it) }
                var now by remember(prayerTimes) { mutableStateOf(LocalTime.now()) }
                LaunchedEffect(prayerTimes) {
                    while (true) {
                        now = LocalTime.now()
                        delay(PRAYER_TIMES_COUNTDOWN_REFRESH_MS)
                    }
                }
                val current = prayerTimes.activePrayer(now)
                Spacer(Modifier.height(4.dp))
                val currentLabelRes = current?.labelRes
                val nextPrayer = nextPrayerTime(prayerTimes, now)
                val countdown = nextPrayer?.let {
                    formatPrayerCountdown(
                        now,
                        it,
                        hourSuffix = stringResource(R.string.qibla_prayer_countdown_hour_suffix),
                        minuteSuffix = stringResource(R.string.qibla_prayer_countdown_minute_suffix),
                        lessThanMinute = stringResource(R.string.qibla_prayer_countdown_less_than_minute),
                    )
                }
                PrayerTimesNowLabel(currentLabelRes, countdown)
                if (prayerTimes.fajr == null || prayerTimes.isha == null || prayerTimes.maghrib == null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.qibla_prayer_times_unavailable),
                        style = MaterialTheme.typography.labelSmall,
                        color = Dash.muted,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.qibla_prayer_times_method),
                    style = MaterialTheme.typography.labelSmall,
                    color = Dash.muted,
                )
            }
        } else {
            Text(
                text = stringResource(R.string.qibla_prayer_times_soon),
                style = MaterialTheme.typography.bodyMedium,
                color = Dash.muted,
                modifier = Modifier.padding(16.dp).testTag(UiTags.QIBLA_PRAYER_TIMES_WIP),
            )
        }
    }
}

@Composable
private fun PrayerTimesNowLabel(currentLabelRes: Int?, countdown: String?) {
    Text(
        text = if (currentLabelRes != null) {
            val base = stringResource(R.string.qibla_prayer_times_now, stringResource(currentLabelRes))
            if (countdown != null) {
                buildAnnotatedString {
                    append(base)
                    append(" · ")
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            color = Dash.amber,
                        ),
                    ) {
                        append(stringResource(R.string.qibla_prayer_times_remaining, countdown))
                    }
                }
            } else {
                AnnotatedString(base)
            }
        } else if (countdown != null) {
            buildAnnotatedString {
                append(stringResource(R.string.qibla_prayer_times_daytime))
                append(" · ")
                withStyle(
                    SpanStyle(
                        fontWeight = FontWeight.Bold,
                        color = Dash.amber,
                    ),
                ) {
                    append(stringResource(R.string.qibla_prayer_times_remaining, countdown))
                }
            }
        } else {
            AnnotatedString(stringResource(R.string.qibla_prayer_times_daytime))
        },
        style = MaterialTheme.typography.labelSmall,
        color = Dash.teal,
        modifier = Modifier.testTag(UiTags.QIBLA_PRAYER_TIMES_NOW),
    )
}
