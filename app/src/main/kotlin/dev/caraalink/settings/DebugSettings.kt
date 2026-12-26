package dev.caraalink.settings

import dev.caraalink.diagnostics.logSwallowedFailure
import android.content.Context

/** Debug flags and device-classification helpers. */
object DebugSettings {

    private const val LOW_RAM_GB = 4.0
    private const val LOW_CPU_CORES = 4
    private const val DEFAULT_RAM_GB = 4.0
    private const val BYTES_PER_GB = 1024.0 * 1024 * 1024

    fun verboseLogging(context: Context): Boolean =
        prefs(context).getBoolean(PreferenceKeys.DEBUG_VERBOSE_LOGGING, false)
    fun setVerboseLogging(context: Context, value: Boolean) =
        prefs(context).edit { putBoolean(PreferenceKeys.DEBUG_VERBOSE_LOGGING, value) }

    fun debugOverlay(context: Context): Boolean =
        prefs(context).getBoolean(PreferenceKeys.DEBUG_OVERLAY, false)
    fun setDebugOverlay(context: Context, value: Boolean) =
        prefs(context).edit { putBoolean(PreferenceKeys.DEBUG_OVERLAY, value) }

    fun autoSaveCrashLog(context: Context): Boolean =
        prefs(context).getBoolean(PreferenceKeys.AUTO_SAVE_CRASH_LOG, true)
    fun setAutoSaveCrashLog(context: Context, value: Boolean) =
        prefs(context).edit { putBoolean(PreferenceKeys.AUTO_SAVE_CRASH_LOG, value) }

    /**
     * Debug-only mock mode: simulate the head-unit link so Home's connect
     * flow can be exercised without a real head unit. Only the link itself
     * is faked; prerequisites, tiles, hints and gating stay real.
     */
    fun mockMode(context: Context): Boolean =
        dev.aditixl7.BuildConfig.DEBUG && prefs(context).getBoolean(PreferenceKeys.MOCK_MODE, false)
    fun setMockMode(context: Context, on: Boolean) =
        prefs(context).edit { putBoolean(PreferenceKeys.MOCK_MODE, on) }

    /** Heuristic: low-end device (<=4GB RAM or <=4 cores). */
    fun isLowEndDevice(context: Context): Boolean {
        val cores = Runtime.getRuntime().availableProcessors()
        val ramGb = readTotalRamGb(context)
        return ramGb < LOW_RAM_GB || cores <= LOW_CPU_CORES
    }

    /** Reads total device RAM in GB, defaulting to 4.0 on failure. */
    private fun readTotalRamGb(context: Context): Double =
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            val info = android.app.ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            info.totalMem / BYTES_PER_GB
        }.logSwallowedFailure(context, "app-settings")
        .getOrNull() ?: DEFAULT_RAM_GB
}
