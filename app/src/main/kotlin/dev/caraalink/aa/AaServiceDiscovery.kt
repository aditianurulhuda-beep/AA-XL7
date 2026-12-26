package dev.caraalink.aa

import dev.caraalink.settings.VideoSettings
import dev.caraalink.settings.AudioSettings

import android.content.Context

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
    @Suppress("MagicNumber")
    enum class AaResolution(val protocolValue: Int, val width: Int, val height: Int) {
        R800X480(1, 800, 480),
        R1280X720(2, 1280, 720),
        R1920X1080(3, 1920, 1080),
        R2560X1440(4, 2560, 1440),
        R3840X2160(5, 3840, 2160),
        R720X1280(6, 720, 1280),
        R1080X1920(7, 1080, 1920),
        R1440X2560(8, 1440, 2560),
        R2160X3840(9, 2160, 3840),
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
    ): Config {
        val customWh = if (snapshot.resolutionMode == VideoSettings.ResolutionMode.CUSTOM) {
            snapshot.customResolution
        } else {
            null
        }
        val portrait = resolvePortrait(snapshot, customWh, carSize, phoneMetrics, preview)
        val resolution = resolveResolution(snapshot, customWh, portrait, phoneMetrics, preview)
        val density = resolveDensity(snapshot, resolution, phoneMetrics, preview)
        // Advertise the touchscreen at the CONTENT size, not the full video
        // frame -- confirmed from mrmees/open-android-auto's own docs
        // (docs/video-resolution.md, GPL-3.0, facts only): "Touches in the
        // content region map to full AA coordinate space (0-remoteWidth x
        // 0-remoteHeight)", where remoteWidth/Height are the content
        // dimensions, not the margin-padded frame. AaCarPresentation/
        // AaPreviewActivity now map touch events into that same content
        // space (see their own comment), so this has to match or AA
        // misinterprets the range -- this was advertising the full frame
        // size while touch was sent in full-frame coords too, which is
        // internally consistent but wrong per the protocol: AA was always
        // expecting content-space coordinates on the wire.
        // Auto-crop margin and FILL mode both solve the same 16:9-vs-car-panel
        // aspect mismatch, in conflicting ways: the margin asks AA to
        // pre-crop its own video, while FILL then crops our already-cropped
        // render to fill the screen on top of that -- confirmed live, this
        // combination double-crops ("fill made it worse"). They're mutually
        // exclusive: FIT relies on the margin for a clean no-letterbox fit;
        // FILL needs the full uncropped frame to crop from itself.
        val autoCropFit = snapshot.autoCrop && snapshot.fillMode == VideoSettings.AaFillMode.FIT
        val (widthMargin, heightMargin) = if (autoCropFit) {
            autoMargin(resolution, carSize.width, carSize.height)
        } else 0 to 0
        return Config(
            resolution = resolution,
            frameRate = if (snapshot.frameRateSetting >= 60) FPS_60 else FPS_30,
            density = density,
            touchWidth = (resolution.width - widthMargin).coerceAtLeast(1),
            touchHeight = (resolution.height - heightMargin).coerceAtLeast(1),
            widthMargin = widthMargin, heightMargin = heightMargin,
            phoneMediaAudio = snapshot.phoneMediaAudio,
        )
    }

    private fun resolvePortrait(
        snapshot: SettingsSnapshot,
        customWh: Pair<Int, Int>?,
        carSize: CarSize,
        phoneMetrics: PhoneMetrics,
        preview: Boolean,
    ): Boolean {
        // Car orientation/resolution settings (and CarScreenInfo, which only
        // ever reflects the last REAL car connected) describe the car's own
        // panel, not whatever phone happens to be running the preview --
        // using them here produced a landscape 1920x1080 feed on a portrait
        // phone screen, confirmed from a real log. Preview always matches
        // the phone's own current screen shape and size instead.
        // A Custom resolution is still the owner's explicit choice -- preview
        // should honour it like the real car does, not silently override it
        // with phone-matched auto-sizing. Preview only takes over orientation
        // and sizing when the owner hasn't set a specific custom target.
        return if (preview && customWh == null) {
            phoneMetrics.heightPixels >= phoneMetrics.widthPixels
        } else if (customWh != null) {
            customWh.second > customWh.first
        } else {
            when (snapshot.carOrientation) {
                VideoSettings.CarOrientation.PORTRAIT -> true
                VideoSettings.CarOrientation.LANDSCAPE -> false
                // AUTO: go by what the car itself reported; unknown (no car
                // connected yet) falls back to landscape, the overwhelmingly
                // common case.
                VideoSettings.CarOrientation.AUTO -> carSize.isPortrait ?: false
            }
        }
    }

    private fun resolveResolution(
        snapshot: SettingsSnapshot,
        customWh: Pair<Int, Int>?,
        portrait: Boolean,
        phoneMetrics: PhoneMetrics,
        preview: Boolean,
    ): AaResolution {
        val candidates = AaResolution.values().filter { (it.height > it.width) == portrait }
        // "Downscale resolution" (Settings > Video), separate from Custom
        // resolution -- Custom is an exact owner-typed WxH; this is a
        // simpler one-tap "send AA 720p instead of 1080p" for when AA's own
        // adaptive bitrate is making 1080p blocky. Only changes what the
        // *default* (non-custom) path resolves to -- Custom resolution
        // still wins outright below when it's set.
        val defaultRes = if (snapshot.downscale720p) {
            if (portrait) AaResolution.R720X1280 else AaResolution.R1280X720
        } else if (portrait) AaResolution.R720X1280 else AaResolution.R800X480
        return if (customWh != null) {
            val (w, h) = customWh
            candidates.minByOrNull { kotlin.math.abs(it.width * it.height - w * h) } ?: defaultRes
        } else if (preview) {
            candidates.minByOrNull {
                kotlin.math.abs(it.width * it.height - phoneMetrics.widthPixels * phoneMetrics.heightPixels)
            } ?: defaultRes
        } else {
            defaultRes
        }
    }

    private fun resolveDensity(
        snapshot: SettingsSnapshot,
        resolution: AaResolution,
        phoneMetrics: PhoneMetrics,
        preview: Boolean,
    ): Int {
        // Same principle as Custom resolution above: a manually-set DPI is
        // still the owner's explicit choice, honoured in preview too --
        // only the *auto* case gets overridden with the phone's own density.
        return if (preview && snapshot.dpiAuto) {
            phoneMetrics.densityDpi
        } else if (snapshot.dpiAuto) {
            VideoSettings.autoDpi(resolution.width, resolution.height)
        } else {
            snapshot.manualDpi
        }
    }

    /** Thin settings-reading wrapper over [resolveConfig] (see its doc for the rules). */
    fun configFromSettings(context: Context, preview: Boolean = false): Config {
        val metrics = context.resources.displayMetrics
        val snapshot = SettingsSnapshot(
            resolutionMode = VideoSettings.resolutionMode(context),
            customResolution = VideoSettings.customResolution(context),
            carOrientation = VideoSettings.carOrientation(context),
            downscale720p = VideoSettings.videoDownscale720p(context),
            frameRateSetting = VideoSettings.frameRate(context),
            dpiAuto = VideoSettings.videoDpiAuto(context),
            manualDpi = VideoSettings.manualVideoDpi(context),
            autoCrop = VideoSettings.aaAutoCrop(context),
            fillMode = VideoSettings.aaFillMode(context),
            phoneMediaAudio = AudioSettings.aaAudioRoute(context) == AudioSettings.AaAudioRoute.PHONE_DIRECT,
        )
        val carSize = CarSize(
            dev.caraalink.link.CarScreenInfo.width,
            dev.caraalink.link.CarScreenInfo.height,
            dev.caraalink.link.CarScreenInfo.isPortrait,
        )
        val phoneMetrics = PhoneMetrics(metrics.widthPixels, metrics.heightPixels, metrics.densityDpi)
        return resolveConfig(snapshot, carSize, phoneMetrics, preview)
    }

    /**
     * Crops [resolution]'s content area down to the car's real aspect ratio,
     * so AA letterboxes/pillarboxes to the *exact* shape the car wants
     * instead of a generic 16:9. Which axis gets cropped follows directly
     * from comparing aspect ratios -- that part is just geometry. What's
     * NOT confirmed (claude/roadmap.md) is whether AA's `width_margin`/
     * `height_margin` wire fields mean "total pixels to remove" (this
     * function's assumption) or "pixels to remove per side" (which would
     * make the real crop twice as deep as computed here). Wrong in the
     * worst case means an imperfect crop, never a crash -- this replaces
     * the old manual "Test height_margin" debug probe now that the
     * direction/magnitude is at least derived from real numbers instead of
     * a hand-typed guess, but the per-side-vs-total question is still open.
     */
    fun autoMargin(resolution: AaResolution, carWidth: Int, carHeight: Int): Pair<Int, Int> {
        if (carWidth <= 0 || carHeight <= 0) return 0 to 0
        val carAspect = carWidth.toFloat() / carHeight
        val resAspect = resolution.width.toFloat() / resolution.height
        return when {
            resAspect > carAspect + ASPECT_EPSILON -> {
                // Video is wider than the car's panel -- crop width.
                val desiredWidth = (resolution.height * carAspect).toInt()
                (resolution.width - desiredWidth).coerceAtLeast(0) to 0
            }
            resAspect < carAspect - ASPECT_EPSILON -> {
                // Video is taller/narrower than the car's panel -- crop height.
                val desiredHeight = (resolution.width / carAspect).toInt()
                0 to (resolution.height - desiredHeight).coerceAtLeast(0)
            }
            else -> 0 to 0 // already a near-exact aspect match, nothing to crop
        }
    }

    private const val ASPECT_EPSILON = 0.01f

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

    /** Decode and log a discovery request body (phone -> head unit). */
    @Suppress("MagicNumber")
    fun decodeDiscoveryRequest(body: ByteArray, logger: dev.caraalink.diagnostics.DiagnosticLogger) {
        val fields = runCatching { AaProtobuf.parse(body) }.getOrElse {
            logger.log("  could not parse discovery request: ${it.message}")
            return
        }
        for (f in fields) {
            when (f.number) {
                4 -> logger.log("  label_text='${AaProtobuf.utf8(f)}'")
                5 -> logger.log("  device_name='${AaProtobuf.utf8(f)}'")
                6 -> logger.log("  phone_info (${f.bytes?.size ?: 0}B)")
                1, 2, 3 -> logger.log("  icon field ${f.number} (${f.bytes?.size ?: 0}B)")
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
