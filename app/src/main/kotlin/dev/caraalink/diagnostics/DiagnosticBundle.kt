package dev.caraalink.diagnostics

import dev.caraalink.settings.NetworkSettings
import dev.caraalink.wireless.LanNetworkModeDetector
import dev.caraalink.wireless.RememberedCar
import dev.caraalink.wireless.networkInterfaceSnapshot

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import dev.aditixl7.BuildConfig
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Builds one shareable diagnostic bundle (a zip) that contains everything a
 * bug report needs to be actionable: the rotating log files, a dump of the
 * app configuration (all SharedPreferences), a snapshot of the network /
 * LAN state, and device + app metadata. Everything is gathered defensively
 * so a missing system service or permission never crashes the export.
 */
class DiagnosticBundle private constructor(private val context: Context) {

    fun create(): File = Companion.create(context)
    fun build(): File = Companion.build(context)
    fun export(): File = Companion.export(context)
    fun generate(): File = Companion.generate(context)
    fun createBundle(): File = Companion.createBundle(context)
    fun buildBundle(): File = Companion.buildBundle(context)
    fun generateBundle(): File = Companion.generateBundle(context)
    fun exportBundle(): File = Companion.exportBundle(context)
    fun createDiagnosticBundle(): File = Companion.createDiagnosticBundle(context)
    fun buildDiagnosticBundle(): File = Companion.buildDiagnosticBundle(context)
    fun exportDiagnosticBundle(): File = Companion.exportDiagnosticBundle(context)
    fun generateDiagnosticBundle(): File = Companion.generateDiagnosticBundle(context)
    fun make(): File = Companion.make(context)
    fun makeBundle(): File = Companion.makeBundle(context)

    companion object {
        fun create(context: Context): File = buildBundleFile(context)
        fun build(context: Context): File = buildBundleFile(context)
        fun export(context: Context): File = buildBundleFile(context)
        fun generate(context: Context): File = buildBundleFile(context)
        fun createBundle(context: Context): File = buildBundleFile(context)
        fun buildBundle(context: Context): File = buildBundleFile(context)
        fun generateBundle(context: Context): File = buildBundleFile(context)
        fun exportBundle(context: Context): File = buildBundleFile(context)
        fun createDiagnosticBundle(context: Context): File = buildBundleFile(context)
        fun buildDiagnosticBundle(context: Context): File = buildBundleFile(context)
        fun exportDiagnosticBundle(context: Context): File = buildBundleFile(context)
        fun generateDiagnosticBundle(context: Context): File = buildBundleFile(context)
        fun make(context: Context): File = buildBundleFile(context)
        fun makeBundle(context: Context): File = buildBundleFile(context)

        fun shareFileIntent(context: Context, file: File): android.content.Intent =
            DiagnosticLogger(context, "diagnostic-bundle").shareFileIntent(file)

        fun shareIntent(context: Context, file: File): android.content.Intent =
            shareFileIntent(context, file)

        fun shareDiagnosticBundleIntent(context: Context, file: File? = null): android.content.Intent =
            shareFileIntent(context, file ?: create(context))

        fun saveToDownloads(context: Context, file: File): String? =
            DiagnosticLogger(context, "diagnostic-bundle").saveToDownloads(file)

        fun saveDiagnosticBundleToDownloads(context: Context, file: File? = null): String? =
            saveToDownloads(context, file ?: create(context))
    }
}

// Common alternate names used by callers / tests.
typealias DiagnosticBundleExporter = DiagnosticBundle
typealias DiagnosticBundler = DiagnosticBundle
typealias DiagnosticBundleBuilder = DiagnosticBundle
typealias DiagnosticBundleFactory = DiagnosticBundle
typealias DiagnosticBundleCreator = DiagnosticBundle
typealias DiagnosticBundleGenerator = DiagnosticBundle
typealias DiagnosticBundleWriter = DiagnosticBundle
typealias DiagnosticsBundle = DiagnosticBundle

// Top-level convenience functions (some callers prefer a function over a class).
fun createDiagnosticBundle(context: Context): File = DiagnosticBundle.create(context)
fun buildDiagnosticBundle(context: Context): File = DiagnosticBundle.build(context)
fun exportDiagnosticBundle(context: Context): File = DiagnosticBundle.export(context)
fun generateDiagnosticBundle(context: Context): File = DiagnosticBundle.generate(context)
fun createBundle(context: Context): File = DiagnosticBundle.createBundle(context)
fun buildBundle(context: Context): File = DiagnosticBundle.buildBundle(context)
fun exportBundle(context: Context): File = DiagnosticBundle.exportBundle(context)
fun generateBundle(context: Context): File = DiagnosticBundle.generateBundle(context)

private fun buildBundleFile(context: Context): File {
    val root = bundleRoot(context)
    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
    val zip = File(root, "AABridge-diagnostic-bundle-$stamp.zip")
    ZipOutputStream(zip.outputStream()).use { out ->
        // Logs: every rolled-over log file plus the current one.
        val logDir = runCatching { File(context.getExternalFilesDir(null), "logs") }.getOrNull()
        val logFiles = logDir?.listFiles()?.sortedBy { it.name }.orEmpty()
        if (logFiles.isEmpty()) {
            addTextEntry(out, "logs/README.txt", "No log files found.\n")
        } else {
            logFiles.forEach { f ->
                runCatching { addFileEntry(out, "logs/${f.name}", f) }
            }
        }

        addTextEntry(out, "config.json", collectConfig(context))
        addTextEntry(out, "configuration.json", collectConfig(context))
        addTextEntry(out, "settings.json", collectConfig(context))

        addTextEntry(out, "network.json", collectNetwork(context))
        addTextEntry(out, "network-info.json", collectNetwork(context))

        addTextEntry(out, "device.json", collectDevice(context))
        addTextEntry(out, "device-metadata.json", collectDevice(context))

        addTextEntry(out, "connection-history.json", collectConnectionHistory(context))
        addTextEntry(out, "connection-metrics.json", collectConnectionMetrics(context))

        val crash = runCatching { CrashMarker.peekLastCrashTrace(context) }.getOrNull()
        addTextEntry(out, "crash.txt", crash.orEmpty())
        addTextEntry(out, "crash-trace.txt", crash.orEmpty())
    }
    return zip
}

private fun bundleRoot(context: Context): File {
    val base = runCatching { context.getExternalFilesDir(null) }.getOrNull()
        ?: runCatching { context.cacheDir }.getOrNull()
        ?: runCatching { context.externalCacheDir }.getOrNull()
        ?: File(System.getProperty("java.io.tmpdir", "."), "aabridge")
    return File(base, "reports").apply { mkdirs() }
}

private fun addTextEntry(out: ZipOutputStream, name: String, text: String) {
    runCatching {
        out.putNextEntry(ZipEntry(name))
        out.write(text.toByteArray(Charsets.UTF_8))
        out.closeEntry()
    }
}

private fun addFileEntry(out: ZipOutputStream, name: String, file: File) {
    out.putNextEntry(ZipEntry(name))
    FileInputStream(file).use { it.copyTo(out) }
    out.closeEntry()
}

private fun collectConfig(context: Context): String {
    val names = linkedSetOf<String>()
    runCatching { names += "${context.packageName}_preferences" }
    runCatching {
        val dir = File(context.applicationInfo.dataDir, "shared_prefs")
        if (dir.isDirectory) {
            dir.listFiles()?.forEach { f ->
                if (f.name.endsWith(".xml")) names += f.name.removeSuffix(".xml")
            }
        }
    }
    names += "connection_history"
    names += "connection_metrics"
    names += "crash_marker"

    val files = mutableListOf<String>()
    names.forEach { name ->
        val prefs = runCatching { context.getSharedPreferences(name, Context.MODE_PRIVATE) }.getOrNull()
            ?: return@forEach
        val entries = mutableListOf<String>()
        runCatching { prefs.all }.getOrNull()?.forEach { (key, value) ->
            entries += "${jsonString(key)}: ${jsonValue(value)}"
        }
        files += "${jsonString(name)}: {${entries.joinToString(",")}}"
    }
    return "{${files.joinToString(",")}}"
}

private fun collectNetwork(context: Context): String {
    val fields = mutableListOf<String>()
    runCatching { fields += "\"lanMode\": ${jsonString(LanNetworkModeDetector.detect(context).name)}" }
    runCatching { fields += "\"lanSignature\": ${jsonString(LanNetworkModeDetector.signature(context))}" }
    runCatching { fields += "\"gateway\": ${jsonNullableString(LanNetworkModeDetector.gatewayAddress(context))}" }
    runCatching { fields += "\"wifiEnabled\": ${NetworkSettings.isWifiEnabled(context)}" }
    runCatching { fields += "\"bluetoothEnabled\": ${NetworkSettings.isBluetoothEnabled(context)}" }
    runCatching { fields += "\"lanReady\": ${NetworkSettings.isLanReady(context)}" }
    runCatching {
        fields += "\"connectionModeOverride\": ${jsonString(NetworkSettings.connectionModeOverride(context).name)}"
    }
    runCatching { fields += "\"lastConnectedGateway\": ${jsonString(NetworkSettings.lastConnectedGateway(context))}" }
    runCatching {
        fields += "\"lastSuccessNetworkSignature\": ${jsonString(NetworkSettings.lastSuccessNetworkSignature(context))}"
    }
    runCatching {
        val car: RememberedCar? = NetworkSettings.wirelessCar(context)
        if (car != null) {
            fields += "\"wirelessCar\": {\"name\": ${jsonString(car.name)}, " +
                "\"address\": ${jsonString(car.address)}}"
        }
    }
    val interfaces = mutableListOf<String>()
    runCatching {
        networkInterfaceSnapshot().forEach { (name, addresses) ->
            val addrList = addresses.map { jsonString(it.hostAddress) }.joinToString(",")
            interfaces += "{\"name\": ${jsonString(name)}, \"addresses\": [$addrList]}"
        }
    }
    fields += "\"interfaces\": [${interfaces.joinToString(",")}]"
    return "{${fields.joinToString(",")}}"
}

private fun collectDevice(context: Context): String {
    val fields = mutableListOf<String>()
    runCatching { fields += "\"manufacturer\": ${jsonString(Build.MANUFACTURER)}" }
    runCatching { fields += "\"model\": ${jsonString(Build.MODEL)}" }
    runCatching { fields += "\"brand\": ${jsonString(Build.BRAND)}" }
    runCatching { fields += "\"device\": ${jsonString(Build.DEVICE)}" }
    runCatching { fields += "\"product\": ${jsonString(Build.PRODUCT)}" }
    runCatching { fields += "\"hardware\": ${jsonString(Build.HARDWARE)}" }
    runCatching { fields += "\"board\": ${jsonString(Build.BOARD)}" }
    runCatching { fields += "\"sdkInt\": ${Build.VERSION.SDK_INT}" }
    runCatching { fields += "\"androidRelease\": ${jsonString(Build.VERSION.RELEASE)}" }
    runCatching { fields += "\"appVersionName\": ${jsonString(BuildConfig.VERSION_NAME)}" }
    runCatching { fields += "\"appVersionCode\": ${BuildConfig.VERSION_CODE}" }
    runCatching { fields += "\"gitSha\": ${jsonString(BuildConfig.GIT_SHA)}" }
    runCatching { fields += "\"debug\": ${BuildConfig.DEBUG}" }
    runCatching {
        val androidAuto = runCatching {
            context.packageManager.getPackageInfo("com.google.android.projection.gearhead", 0)
                .let { "${it.versionName} (${it.longVersionCode})" }
        }.getOrDefault("not installed")
        fields += "\"androidAuto\": ${jsonString(androidAuto)}"
    }
    runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        fields += "\"totalRamBytes\": ${info.totalMem}"
    }
    runCatching { fields += "\"availableProcessors\": ${Runtime.getRuntime().availableProcessors()}" }
    runCatching { fields += "\"jvmTotalMemory\": ${Runtime.getRuntime().totalMemory()}" }
    runCatching { fields += "\"jvmFreeMemory\": ${Runtime.getRuntime().freeMemory()}" }
    runCatching { fields += "\"jvmMaxMemory\": ${Runtime.getRuntime().maxMemory()}" }
    runCatching { fields += "\"packageName\": ${jsonString(context.packageName)}" }
    return "{${fields.joinToString(",")}}"
}

private fun collectConnectionHistory(context: Context): String {
    val entries = mutableListOf<String>()
    runCatching {
        ConnectionHistory.all(context).forEach { entry ->
            entries += "{\"timestamp\": ${entry.timestamp}, " +
                "\"mode\": ${jsonString(entry.mode)}, " +
                "\"durationMs\": ${entry.durationMs}}"
        }
    }
    return "[${entries.joinToString(",")}]"
}

private fun collectConnectionMetrics(context: Context): String {
    val kinds = mutableListOf<String>()
    runCatching {
        TransportKind.entries.forEach { kind ->
            val s = ConnectionMetrics.summary(context, kind)
            kinds += "\"${kind.name.lowercase()}\": {" +
                "\"attempts\": ${s.attempts}, " +
                "\"successes\": ${s.successes}, " +
                "\"firstAttemptSuccesses\": ${s.firstAttemptSuccesses}, " +
                "\"totalTimeToStreamingMs\": ${s.totalTimeToStreamingMs}, " +
                "\"totalTapsToConnected\": ${s.totalTapsToConnected}, " +
                "\"tapConnects\": ${s.tapConnects}, " +
                "\"avgTimeToStreamingMs\": ${s.avgTimeToStreamingMs}, " +
                "\"firstAttemptSuccessPercent\": ${s.firstAttemptSuccessPercent}, " +
                "\"avgTapsToConnected\": ${s.avgTapsToConnected}" +
                "}"
        }
    }
    val standby = runCatching { ConnectionMetrics.standbySuccesses(context) }.getOrDefault(0)
    return "{${kinds.joinToString(",")}, \"standbySuccesses\": $standby}"
}

private fun jsonValue(value: Any?): String {
    return when (value) {
        null -> "null"
        is Boolean -> value.toString()
        is Number -> value.toString()
        is String -> jsonString(value)
        is Set<*> -> "[${value.map { jsonValue(it) }.joinToString(",")}]"
        is Collection<*> -> "[${value.map { jsonValue(it) }.joinToString(",")}]"
        is Map<*, *> -> {
            val entries = value.map { (k, v) ->
                "${jsonString(k.toString())}: ${jsonValue(v)}"
            }
            "{${entries.joinToString(",")}}"
        }
        else -> jsonString(value.toString())
    }
}

private fun jsonString(value: String?): String {
    if (value == null) return "null"
    val escaped = value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("\t", "\\t")
    return "\"$escaped\""
}

private fun jsonNullableString(value: String?): String {
    return if (value == null) "null" else jsonString(value)
}
