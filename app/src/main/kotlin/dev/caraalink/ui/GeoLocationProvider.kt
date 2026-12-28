package dev.caraalink.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import dev.caraalink.sensor.GeoPoint
import dev.caraalink.settings.QiblaSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Location source for the Qibla page. Starts from the cached last fix so a
 * bearing is available before GPS locks, then refreshes from fused location
 * while the page is visible. Caller owns [start]/[stop].
 */
class GeoLocationProvider(private val context: Context) {

    private val _location = MutableStateFlow(
        QiblaSettings.lastKnownLocation(context) ?: QiblaSettings.lastKnownLocationStale(context),
    )
    val location: StateFlow<GeoPoint?> = _location.asStateFlow()

    private val _hasLiveFix = MutableStateFlow(false)
    /** True once a fresh location arrived in this session (not just the cache). */
    val hasLiveFix: StateFlow<Boolean> = _hasLiveFix.asStateFlow()

    private val fusedClient: FusedLocationProviderClient? by lazy {
        runCatching { LocationServices.getFusedLocationProviderClient(context) }
            .onFailure { Log.w(TAG, "FusedLocationProviderClient unavailable", it) }
            .getOrNull()
    }

    private var callback: LocationCallback? = null
    private var registered = false
    private var lastSaved: GeoPoint? = null

    fun start() {
        if (registered) return

        // Inline permission check so Android Lint (MissingPermission) can
        // track that ACCESS_FINE_LOCATION / ACCESS_COARSE_LOCATION is granted
        // before lastLocation / requestLocationUpdates is called.
        val hasFineLocation =
            context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        val hasCoarseLocation =
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        if (!hasFineLocation && !hasCoarseLocation) {
            Log.i(TAG, "location permission not granted; location stays cached")
            return
        }

        val client = fusedClient
        if (client != null) {
            val request = LocationRequest.Builder(
                Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                LOCATION_UPDATE_INTERVAL_MS,
            )
                .setMinUpdateIntervalMillis(LOCATION_MIN_UPDATE_INTERVAL_MS)
                .setMaxUpdateDelayMillis(LOCATION_MAX_UPDATE_DELAY_MS)
                .build()
            val locationCallback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    result.lastLocation?.let { onFix(it.latitude, it.longitude) }
                }
            }
            callback = locationCallback
            registered = true
            runCatching {
                client.lastLocation.addOnSuccessListener { loc ->
                    if (loc != null && registered) onFix(loc.latitude, loc.longitude)
                }
                client.requestLocationUpdates(request, context.mainExecutor, locationCallback)
                    .addOnFailureListener { error ->
                        Log.w(TAG, "requestLocationUpdates failed", error)
                        registered = false
                        callback = null
                        _hasLiveFix.value = false
                    }
            }.onFailure { error ->
                Log.w(TAG, "location request failed", error)
                registered = false
                callback = null
                _hasLiveFix.value = false
            }
        }
    }

    fun stop() {
        registered = false
        callback?.let { cb ->
            runCatching { fusedClient?.removeLocationUpdates(cb) }
                .onFailure { Log.w(TAG, "removeLocationUpdates failed", it) }
        }
        callback = null
        _hasLiveFix.value = false
    }

    private fun onFix(latitude: Double, longitude: Double) {
        if (!registered) return
        val point = GeoPoint(latitude, longitude)
        _location.value = point
        _hasLiveFix.value = true
        persistIfMoved(point)
    }

    private fun persistIfMoved(point: GeoPoint) {
        val previous = lastSaved
        if (previous != null &&
            abs(previous.latitude - point.latitude) < PERSIST_DELTA_DEGREES &&
            abs(previous.longitude - point.longitude) < PERSIST_DELTA_DEGREES
        ) {
            return
        }
        lastSaved = point
        QiblaSettings.setLastKnownLocation(context, point)
    }

    companion object {
        private const val TAG = "GeoLocationProvider"
        private const val LOCATION_UPDATE_INTERVAL_MS = 5_000L
        private const val LOCATION_MIN_UPDATE_INTERVAL_MS = 2_000L
        private const val LOCATION_MAX_UPDATE_DELAY_MS = 10_000L
        private const val PERSIST_DELTA_DEGREES = 0.0005

        fun hasLocationPermission(context: Context): Boolean =
            context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
    }
}
