package dev.caraalink.aa

import dev.caraalink.settings.VideoSettings
import dev.caraalink.settings.AudioSettings

import android.content.Context

private const val WIDTH_800 = 800
private const val HEIGHT_480 = 480
private const val WIDTH_1280 = 1280
private const val HEIGHT_720 = 720
private const val WIDTH_1920 = 1920
private const val HEIGHT_1080 = 1080
private const val WIDTH_2560 = 2560
private const val HEIGHT_1440 = 1440
private const val WIDTH_3840 = 3840
private const val HEIGHT_2160 = 2160
private const val WIDTH_720 = 720
private const val HEIGHT_1280 = 1280
private const val WIDTH_1080 = 1080
private const val HEIGHT_1920 = 1920
private const val WIDTH_1440 = 1440
private const val HEIGHT_2560 = 2560
private const val WIDTH_2160 = 2160
private const val HEIGHT_3840 = 3840

/**
 * Builds the head unit's `SERVICE_DISCOVERY_RESPONSE` — the message that tells
 * the phone what this head unit can do. This is where the video resolution is
 * actually chosen.
 *
 * Field numbers are from aasdk's `aap_protobuf` protos (all `proto2`, so
 * optional/required semantics matter):
 *
 * - `service/control/message/ServiceDiscoveryResponse.proto`
 *     channels = 1 (repeated), driver_position = 6, display_name = 14
 * - `service/Service.proto`
 *     id = 1 (required), media_sink_service = 3, input_source_service = 4
 * - `service/media/sink/MediaSinkService.proto`
 *     available_type = 1, video_configs = 4
 * - `service/media/sink/message/VideoConfiguration.proto`
 *     codec_resolution = 1, frame_rate = 2, density = 5, video_codec_type = 10
 * - `service/inputsource/InputSourceService.proto`
 *     touchscreen = 2 { width = 1, height = 2, type = 3 }
 * - enums: `VideoCodecResolutionType`, `VideoFrameRateType`,
 *   `MediaCodecType`, `DriverPosition`
 *
 * ## The resolution problem (important)
 *
 * Android Auto only offers these `VideoCodecResolutionType` values:
 *
 * ```
 * 800x480  1280x720  1920x1080  2560x1440  3840x2160
 * 720x1280 1080x1920 1440x2560 2160x3840        (portrait)
 * ```
 *
 * There is **no 1920x720** — the CarbitLink head unit's 2.67:1 aspect ratio is
 * not something AA will ever render. "Native res" therefore has to mean one of:
 *
 * - [AaResolution.R1280X720]  — exact height match, pillarboxed by the car
 * - [AaResolution.R1920X1080] — exact width match, letterboxed; more pixels
 *
 * Default is 1920x1080 (matches the car's width, so no horizontal scaling).
 * Whatever is chosen, the frames arrive at that size and the CarbitLink side
 * has to place them into 1920x720 rather than assume a 1:1 fit.
 */
object AaServiceDiscovery {

    /** Brand name reported to Android Auto as make/display name. */
    const val HEAD_UNIT_NAME = "AA Bridge"

    // Protobuf field numbers for the Service message (Service.proto).
    const val SERVICE_FIELD_SENSOR_SOURCE = 2
    const val SERVICE_FIELD_MEDIA_SINK = 3
    const val SERVICE_FIELD_INPUT_SOURCE = 4
    const val SERVICE_FIELD_MEDIA_SOURCE = 5
    const val SERVICE_FIELD_BLUETOOTH = 6
    const val SERVICE_FIELD_RADIO = 7
    const val SERVICE_FIELD_NAVIGATION_STATUS = 8
    const val SERVICE_FIELD_MEDIA_PLAYBACK = 9
    const val SERVICE_FIELD_PHONE_STATUS = 10
    const val SERVICE_FIELD_MEDIA_BROWSER = 11
    const val SERVICE_FIELD_VENDOR_EXTENSION = 12
    const val SERVICE_FIELD_GENERIC_NOTIFICATION = 13
    const val SERVICE_FIELD_WIFI_PROJECTION = 14

    // Protobuf field numbers for ServiceDiscoveryResponse.
    const val RESPONSE_FIELD_CHANNELS = 1
    const val RESPONSE_FIELD_DRIVER_POSITION = 6
    const val RESPONSE_FIELD_DISPLAY_NAME = 14
    const val RESPONSE_FIELD_PROBE_FOR_SUPPORT = 15
    const val RESPONSE_FIELD_CONNECTION_CONFIGURATION = 16
    const val RESPONSE_FIELD_HEADUNIT_INFO = 17

    // Defaults for Config.
    const val DEFAULT_DENSITY = 160
    const val DEFAULT_TOUCH_WIDTH = 1920
    const val DEFAULT_TOUCH_HEIGHT = 720

    /** Model name reported to Android Auto as head unit model. Separate from brand so make/model can diverge later. */
    const val HEAD_UNIT_MODEL = "AA Bridge"
    /** aap_protobuf/service/Service.proto field numbers. */
    fun serviceName(field: Int): String =
        SERVICE_NAMES[field] ?: "field$field"

    private val SERVICE_NAMES: Map<Int, String> = mapOf(
        SERVICE_FIELD_SENSOR_SOURCE to "sensor_source",
        SERVICE_FIELD_MEDIA_SINK to "media_sink",
        SERVICE_FIELD_INPUT_SOURCE to "input_source",
        SERVICE_FIELD_MEDIA_SOURCE to "media_source",
        SERVICE_FIELD_BLUETOOTH to "bluetooth",
        SERVICE_FIELD_RADIO to "radio",
        SERVICE_FIELD_NAVIGATION_STATUS to "navigation_status",
        SERVICE_FIELD_MEDIA_PLAYBACK to "media_playback",
        SERVICE_FIELD_PHONE_STATUS to "phone_status",
        SERVICE_FIELD_MEDIA_BROWSER to "media_browser",
        SERVICE_FIELD_VENDOR_EXTENSION to "vendor_extension",
        SERVICE_FIELD_GENERIC_NOTIFICATION to "generic_notification",
        SERVICE_FIELD_WIFI_PROJECTION to "wifi_projection",
    )

    /**
     * `VideoCodecResolutionType` — only the values AA actually defines
     * (`VideoCodecResolutionType.proto`, confirmed in aasdk). The portrait
     * variants (6-9) exist for head units whose panel is taller than it is
     * wide (e.g. a Tesla-style portrait screen) -- these were previously
     * documented above but never actually implemented, so `configFromSettings`
     * could only ever pick a landscape resolution even for a portrait car.
     */
    // protocolValue is the proto enum ordinal (0-based ordinal + 1, in declaration order);
    // width/height are literal panel resolutions kept as named constants below.
    enum class AaResolution(val width: Int, val height: Int) {
        R800X480(WIDTH_800, HEIGHT_480),
        R1280X720(WIDTH_1280, HEIGHT_720),
        R1920X1080(WIDTH_1920, HEIGHT_1080),
        R2560X1440(WIDTH_2560, HEIGHT_1440),
        R3840X2160(WIDTH_3840, HEIGHT_2160),
        R720X1280(WIDTH_720, HEIGHT_1280),
        R1080X1920(WIDTH_1080, HEIGHT_1920),
        R1440X2560(WIDTH_1440, HEIGHT_2560),
        R2160X3840(WIDTH_2160, HEIGHT_3840),
        ;

        val protocolValue: Int get() = ordinal + 1
    }

    /** `VideoFrameRateType` */
    const val FPS_60 = 1
    const val FPS_30 = 2

    /** `MediaCodecType` */
    const val CODEC_AUDIO_PCM = 1
    const val CODEC_AUDIO_AAC_LC = 2
    const val CODEC_VIDEO_H264_BP = 3

    /** `AudioStreamType` */
    const val AUDIO_STREAM_SYSTEM = 2
    const val AUDIO_STREAM_MEDIA = 3

    /** `DriverPosition` */
    const val DRIVER_POSITION_LEFT = 0

    /** `SensorType` (sensorsource/message/SensorType.proto) */
    const val SENSOR_LOCATION = 1
    const val SENSOR_NIGHT_MODE = 10
    const val SENSOR_DRIVING_STATUS_DATA = 13

    /** Control-channel channel ids (`ChannelId.hpp`). */
    const val CHANNEL_MEDIA_SINK_VIDEO = 3
    const val CHANNEL_MEDIA_SINK_MEDIA_AUDIO = 4
    const val CHANNEL_SENSOR = 1
    const val CHANNEL_MEDIA_SOURCE_MICROPHONE = 9
    const val CHANNEL_MEDIA_PLAYBACK_STATUS = 13
    const val CHANNEL_PHONE_STATUS = 14
    const val CHANNEL_MEDIA_BROWSER = 15
    const val CHANNEL_VENDOR_EXTENSION = 16
    const val CHANNEL_GENERIC_NOTIFICATION = 17
    const val CHANNEL_WIFI_PROJECTION = 18
    const val CHANNEL_INPUT_SOURCE = 8

    data class Config(
        val resolution: AaResolution = AaResolution.R1920X1080,
        val frameRate: Int = FPS_30,
        /** Physical density; 160 is the AA convention for 1x layouts. */
        val density: Int = DEFAULT_DENSITY,
        /** Touch area reported to the phone, in the head unit's own pixels. */
        val touchWidth: Int = DEFAULT_TOUCH_WIDTH,
        val touchHeight: Int = DEFAULT_TOUCH_HEIGHT,
        /**
         * Pixels of the rendered video that are cropped/masked per axis.
         * AA uses these to fit a 16:9 render onto a differently-shaped panel.
         * Semantics taken from openauto's usage only (it exposes them as user
         * settings); exact AA behaviour is NOT confirmed here, so both default
         * to 0 and the car letterboxes instead.
         */
        val widthMargin: Int = 0,
        val heightMargin: Int = 0,
        val displayName: String = HEAD_UNIT_NAME,
        val driverPosition: Int = DRIVER_POSITION_LEFT,
        /** Declare only the required system sink, so AA plays media and guidance on the phone itself. */
        val phoneMediaAudio: Boolean = false,
    )

    /** Everything [resolveConfig] needs from Settings, read once by [configFromSettings]. */
    data class SettingsSnapshot(
        val resolutionMode: VideoSettings.ResolutionMode = VideoSettings.ResolutionMode.AUTO,
        val customResolution: Pair<Int, Int>? = null,
        val carOrientation: VideoSettings.CarOrientation = VideoSettings.CarOrientation.AUTO,
        val downscale720p: Boolean = false,
        val frameRateSetting: Int = 30,
        val dpiAuto: Boolean = true,
        val manualDpi: Int = 160,
        val autoCrop: Boolean = true,
        val fillMode: VideoSettings.AaFillMode = VideoSettings.AaFillMode.FIT,
        val phoneMediaAudio: Boolean = false,
    )

    /** The car's reported panel size; [isPortrait] is null until a car has been seen. */
    data class CarSize(val width: Int, val height: Int, val isPortrait: Boolean?)

    /** The phone's own screen metrics, for the on-phone preview path. */
    data class PhoneMetrics(val widthPixels: Int, val heightPixels: Int, val densityDpi: Int)

    /**
     * Builds [Config] from Settings > Video. AA only ever offers the 9 fixed
     * [AaResolution] values (see the class doc) -- there is no way to
     * request an arbitrary custom size from the phone, so "Custom
     * width/height" picks whichever is closest by pixel count *among
     * resolutions matching the car's orientation setting*, rather than being
     * sent verbatim. A portrait car asking for a landscape resolution (or
     * vice versa) is what made the old "native res" option look wrong/huge
     * on a portrait head unit -- AA has separate portrait codec-resolution
     * values (6-9) and picking from the landscape set regardless of the
     * car's actual shape sent the phone a sideways frame every time.
     * Frame rate only has two real values (30/60); anything else in the
     * setting falls back to 30.
     */
    /**
     * [preview] is true only for the on-phone Car Preview test screen, never
     * for a real car. The auto-DPI formula below keeps AA's logical UI width
     * constant (~541dp) regardless of which resolution is picked, which is
     * the right calibration for a real car panel -- but Car Preview then
     * scales that same buffer up to fill the *phone's* much bigger screen,
     * so UI drawn for a small car panel's dp-width ends up looking tiny
     * relative to the phone. Declaring the phone's own real density instead
     * makes the preview look like a normal-sized app on it.
     */
    fun resolveConfig(
        snapshot: SettingsSnapshot,
        carSize: CarSize,
        phoneMetrics: PhoneMetrics,
        preview: Boolean = false,
    ): Config = AaConfigBuilder.resolveConfig(snapshot, carSize, phoneMetrics, preview)

    fun configFromSettings(context: Context, preview: Boolean = false): Config =
        AaConfigBuilder.configFromSettings(context, preview)

    fun autoMargin(resolution: AaResolution, carWidth: Int, carHeight: Int): Pair<Int, Int> =
        AaMarginCalculator.autoMargin(resolution, carWidth, carHeight)

    /**
     * Serialized `ServiceDiscoveryResponse`. Deliberately minimal: a video
     * sink and an input source, which is what the CarAALink path needs. Audio
     * and sensor channels are omitted rather than guessed at — add them from
     * the protos when there is evidence they are needed.
     */
    fun build(config: Config = Config()): ByteArray {
        val builder = AaProtobuf.Writer()
            .message(RESPONSE_FIELD_CHANNELS, AaDiscoveryServices.buildVideoService(config)) // channels (repeated)
            .message(RESPONSE_FIELD_CHANNELS, AaDiscoveryServices.buildAudioService(config))
            .message(RESPONSE_FIELD_CHANNELS, AaDiscoveryServices.buildInputService(config))
            .message(RESPONSE_FIELD_CHANNELS, AaDiscoveryServices.buildSensorService())
            .message(RESPONSE_FIELD_CHANNELS, AaDiscoveryServices.buildMicrophoneService())
        AaDiscoveryServices.buildExtraServices().forEach { builder.message(RESPONSE_FIELD_CHANNELS, it) }
        return builder.message(RESPONSE_FIELD_CHANNELS, AaDiscoveryServices.buildVendorService(config))
            .int(RESPONSE_FIELD_DRIVER_POSITION, config.driverPosition)           // driver_position
            .string(RESPONSE_FIELD_DISPLAY_NAME, config.displayName)          // display_name
            .bool(RESPONSE_FIELD_PROBE_FOR_SUPPORT, false)                         // probe_for_support
            .message(
                RESPONSE_FIELD_CONNECTION_CONFIGURATION,
                AaDiscoveryServices.buildConnectionConfig(),
            ) // connection_configuration
            .message(RESPONSE_FIELD_HEADUNIT_INFO, AaDiscoveryServices.buildHeadUnitInfo()) // headunit_info
            .build()
    }

    /** Field numbers in the phone's discovery request (`aa_request.proto`); only these are logged. */
    const val REQUEST_FIELD_LABEL_TEXT = 4
    const val REQUEST_FIELD_DEVICE_NAME = 5
    const val REQUEST_FIELD_PHONE_INFO = 6
    /** Icon slots: 1 = icon, 2 = icon id, 3 = icon bitmap. */
    const val REQUEST_FIELD_ICON = 1
    const val REQUEST_FIELD_ICON_ID = 2
    const val REQUEST_FIELD_ICON_BITMAP = 3
    /** Absent/empty byte payload, reported as 0 bytes. */
    const val REQUEST_EMPTY_BYTES = 0

    /** Decode and log a discovery request body (phone -> head unit). */
    fun decodeDiscoveryRequest(body: ByteArray, logger: dev.caraalink.diagnostics.DiagnosticLogger) {
        val fields = runCatching { AaProtobuf.parse(body) }.getOrElse {
            logger.log("  could not parse discovery request: ${it.message}")
            return
        }
        for (f in fields) {
            when (f.number) {
                REQUEST_FIELD_LABEL_TEXT -> logger.log("  label_text='${AaProtobuf.utf8(f)}'")
                REQUEST_FIELD_DEVICE_NAME -> logger.log("  device_name='${AaProtobuf.utf8(f)}'")
                REQUEST_FIELD_PHONE_INFO -> logger.log("  phone_info (${f.bytes?.size ?: REQUEST_EMPTY_BYTES}B)")
                REQUEST_FIELD_ICON, REQUEST_FIELD_ICON_ID, REQUEST_FIELD_ICON_BITMAP -> {
                    logger.log("  icon field ${f.number} (${f.bytes?.size ?: REQUEST_EMPTY_BYTES}B)")
                }
            }
        }
    }

    /** Human-readable summary for the log. */
    fun describe(config: Config = Config()): String =
        "video=${config.resolution.width}x${config.resolution.height}" +
            "@${if (config.frameRate == FPS_60) "60" else "30"}fps h264bp density=${config.density}, " +
            "touch=${config.touchWidth}x${config.touchHeight}, name='${config.displayName}', " +
            "audio=${if (config.phoneMediaAudio) "phone" else "aa-media"}"
}
