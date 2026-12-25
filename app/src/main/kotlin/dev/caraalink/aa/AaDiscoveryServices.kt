package dev.caraalink.aa

/** Per-service builders for [AaServiceDiscovery.build]; one function per advertised service. */
internal object AaDiscoveryServices {

    // Protobuf field numbers reused across service builders.
    private const val FIELD_SERVICE_ID = 1
    private const val FIELD_CODEC_RESOLUTION = 1
    private const val FIELD_FRAME_RATE = 2
    private const val FIELD_WIDTH_MARGIN = 3
    private const val FIELD_HEIGHT_MARGIN = 4
    private const val FIELD_DENSITY = 5
    private const val FIELD_VIDEO_CODEC_TYPE = 10
    private const val FIELD_AVAILABLE_TYPE = 1
    private const val FIELD_AVAILABLE_WHILE_IN_CALL = 5
    private const val FIELD_VIDEO_CONFIGS = 4
    private const val FIELD_MEDIA_SINK_SERVICE = 3
    private const val FIELD_AUDIO_CONFIG_SAMPLING_RATE = 1
    private const val FIELD_AUDIO_CONFIG_NUMBER_OF_BITS = 2
    private const val FIELD_AUDIO_CONFIG_NUMBER_OF_CHANNELS = 3
    private const val FIELD_AUDIO_TYPE = 2
    private const val FIELD_AUDIO_CONFIGS = 3
    private const val FIELD_TOUCHSCREEN_WIDTH = 1
    private const val FIELD_TOUCHSCREEN_HEIGHT = 2
    private const val FIELD_INPUT_SOURCE_TOUCHSCREEN = 2
    private const val FIELD_INPUT_SOURCE_SERVICE = 4
    private const val FIELD_SENSOR_SERVICE = 2
    private const val FIELD_SENSOR_TYPE = 1
    private const val FIELD_SENSORS = 1
    private const val FIELD_MICROPHONE_AUDIO_CONFIG = 2
    private const val FIELD_MICROPHONE_MEDIA_SOURCE_SERVICE = 5
    private const val FIELD_VENDOR_EXTENSION_NAME = 1
    private const val FIELD_VENDOR_EXTENSION_SERVICE = 12
    private const val FIELD_PING_CONFIGURATION = 1
    private const val FIELD_PING_TIMEOUT_MS = 1
    private const val FIELD_PING_INTERVAL_MS = 2
    private const val FIELD_PING_HIGH_LATENCY_THRESHOLD_MS = 3
    private const val FIELD_PING_TRACKED_COUNT = 4
    private const val FIELD_HEAD_UNIT_INFO_MAKE = 1
    private const val FIELD_HEAD_UNIT_INFO_MODEL = 2
    private const val FIELD_HEAD_UNIT_INFO_YEAR = 3
    private const val FIELD_HEAD_UNIT_INFO_VEHICLE_ID = 4
    private const val FIELD_HEAD_UNIT_INFO_HEAD_UNIT_MAKE = 5
    private const val FIELD_HEAD_UNIT_INFO_HEAD_UNIT_MODEL = 6
    private const val FIELD_HEAD_UNIT_INFO_SOFTWARE_BUILD = 7
    private const val FIELD_HEAD_UNIT_INFO_SOFTWARE_VERSION = 8
    // Audio values.
    private const val SAMPLING_RATE_PHONE_AUDIO = 16_000
    private const val SAMPLING_RATE_CAR_AUDIO = 48_000
    private const val AUDIO_BITS = 16
    private const val AUDIO_CHANNELS_MONO = 1
    private const val AUDIO_CHANNELS_STEREO = 2
    private const val MIC_CHANNELS = 1
    // Ping values.
    private const val PING_TIMEOUT_MS_VALUE = 3000
    private const val PING_INTERVAL_MS_VALUE = 1000
    private const val PING_HIGH_LATENCY_THRESHOLD_MS_VALUE = 200
    private const val PING_TRACKED_COUNT_VALUE = 5
    fun buildVideoService(config: AaServiceDiscovery.Config): ByteArray {
        val videoConfig = AaProtobuf.Writer()
            .int(FIELD_CODEC_RESOLUTION, config.resolution.protocolValue) // codec_resolution
            .int(FIELD_FRAME_RATE, config.frameRate)                // frame_rate
            .int(FIELD_WIDTH_MARGIN, config.widthMargin)              // width_margin
            .int(FIELD_HEIGHT_MARGIN, config.heightMargin)             // height_margin
            .int(FIELD_DENSITY, config.density)                  // density
            .int(FIELD_VIDEO_CODEC_TYPE, AaServiceDiscovery.CODEC_VIDEO_H264_BP)            // video_codec_type
            .build()

        // openauto's VideoMediaSinkService::fillFeatures() sets available_type
        // to MEDIA_CODEC_VIDEO_H264_BP and available_while_in_call=true on a
        // *video* sink. Our earlier MEDIA_CODEC_AUDIO_PCM there was wrong and
        // is the likely reason the phone dropped us right after discovery.
        val mediaSink = AaProtobuf.Writer()
            .int(FIELD_AVAILABLE_TYPE, AaServiceDiscovery.CODEC_VIDEO_H264_BP)             // available_type
            .bool(FIELD_AVAILABLE_WHILE_IN_CALL, true)                           // available_while_in_call
            .message(FIELD_VIDEO_CONFIGS, videoConfig)                 // video_configs (repeated)
            .build()

        return AaProtobuf.Writer()
            .int(FIELD_SERVICE_ID, AaServiceDiscovery.CHANNEL_MEDIA_SINK_VIDEO)        // id (required)
            .message(FIELD_MEDIA_SINK_SERVICE, mediaSink)                   // media_sink_service
            .build()
    }

    fun buildAudioService(config: AaServiceDiscovery.Config): ByteArray {
        // AudioConfiguration: sampling_rate=1, number_of_bits=2,
        // number_of_channels=3 (all required). AudioStreamType: MEDIA=3.
        // openauto registers media/guidance/system/telephony audio sinks; the
        // phone's endpoint start failed with only video+input, so start with
        // the media sink (48 kHz / 16-bit / stereo, AAC-LC).
        // phoneMediaAudio: headunit-revived's loopback mode declares only SYSTEM (PCM 16 kHz mono),
        // and AA then plays media on the phone (headswap docs/aa-headunit.md section 3.2).
        val audioConfig = AaProtobuf.Writer()
            .int(
                FIELD_AUDIO_CONFIG_SAMPLING_RATE,
                if (config.phoneMediaAudio) SAMPLING_RATE_PHONE_AUDIO else SAMPLING_RATE_CAR_AUDIO,
            ) // sampling_rate
            .int(FIELD_AUDIO_CONFIG_NUMBER_OF_BITS, AUDIO_BITS) // number_of_bits
            .int(
                FIELD_AUDIO_CONFIG_NUMBER_OF_CHANNELS,
                if (config.phoneMediaAudio) AUDIO_CHANNELS_MONO else AUDIO_CHANNELS_STEREO,
            ) // number_of_channels
            .build()

        val audioSink = AaProtobuf.Writer()
            .int(
                FIELD_AVAILABLE_TYPE, // available_type
                if (config.phoneMediaAudio) {
                    AaServiceDiscovery.CODEC_AUDIO_PCM
                } else {
                    AaServiceDiscovery.CODEC_AUDIO_AAC_LC
                },
            )
            .int(
                FIELD_AUDIO_TYPE, // audio_type
                if (config.phoneMediaAudio) {
                    AaServiceDiscovery.AUDIO_STREAM_SYSTEM
                } else {
                    AaServiceDiscovery.AUDIO_STREAM_MEDIA
                },
            )
            .message(FIELD_AUDIO_CONFIGS, audioConfig)       // audio_configs (repeated)
            .build()

        return AaProtobuf.Writer()
            .int(FIELD_SERVICE_ID, AaServiceDiscovery.CHANNEL_MEDIA_SINK_MEDIA_AUDIO)
            .message(FIELD_MEDIA_SINK_SERVICE, audioSink)         // media_sink_service
            .build()
    }

    fun buildInputService(config: AaServiceDiscovery.Config): ByteArray {
        val touchscreen = AaProtobuf.Writer()
            .int(FIELD_TOUCHSCREEN_WIDTH, config.touchWidth)
            .int(FIELD_TOUCHSCREEN_HEIGHT, config.touchHeight)
            .build()

        val inputSource = AaProtobuf.Writer()
            .message(FIELD_INPUT_SOURCE_TOUCHSCREEN, touchscreen)                 // touchscreen (repeated)
            .build()

        return AaProtobuf.Writer()
            .int(FIELD_SERVICE_ID, AaServiceDiscovery.CHANNEL_INPUT_SOURCE)            // id (required)
            .message(FIELD_INPUT_SOURCE_SERVICE, inputSource)                 // input_source_service
            .build()
    }

    fun buildSensorService(): ByteArray {
        // SensorSourceService.sensors (field 1, repeated Sensor{sensor_type=1
        // required}). openauto's SensorService::fillFeatures() advertises
        // exactly these three (driving status, location, night mode); matched
        // byte-for-byte rather than left empty, since it's cheap and this is a
        // known-good reference.
        return AaProtobuf.Writer()
            .int(FIELD_SERVICE_ID, AaServiceDiscovery.CHANNEL_SENSOR)
            .message(
                FIELD_SENSOR_SERVICE,
                AaProtobuf.Writer()
                    .message(
                        FIELD_SENSORS,
                        AaProtobuf.Writer()
                            .int(FIELD_SENSOR_TYPE, AaServiceDiscovery.SENSOR_DRIVING_STATUS_DATA)
                            .build(),
                    )
                    .message(
                        FIELD_SENSORS,
                        AaProtobuf.Writer().int(FIELD_SENSOR_TYPE, AaServiceDiscovery.SENSOR_LOCATION).build(),
                    )
                    .message(
                        FIELD_SENSORS,
                        AaProtobuf.Writer().int(FIELD_SENSOR_TYPE, AaServiceDiscovery.SENSOR_NIGHT_MODE).build(),
                    )
                    .build(),
            )
            .build()
    }

    fun buildMicrophoneService(): ByteArray {
        // MediaSourceService (microphone, channel 9): available_type=1,
        // audio_config=2 {sampling_rate, number_of_bits, number_of_channels},
        // available_while_in_call=3. openauto's MediaSourceService::
        // fillFeatures() always fills audio_config from its real input device
        // -- an EMPTY body here (no codec, no config) is almost certainly why
        // CAR.SERVICE logged "Critical error 2 detail: 24 msg: No audio/mic"
        // immediately before the phone disconnected. 16 kHz/16-bit/mono is the
        // standard AA mic format (aasdk/openauto default input config).
        val micAudioConfig = AaProtobuf.Writer()
            .int(FIELD_AUDIO_CONFIG_SAMPLING_RATE, SAMPLING_RATE_PHONE_AUDIO)   // sampling_rate
            .int(FIELD_AUDIO_CONFIG_NUMBER_OF_BITS, AUDIO_BITS)       // number_of_bits
            .int(FIELD_AUDIO_CONFIG_NUMBER_OF_CHANNELS, MIC_CHANNELS)        // number_of_channels
            .build()
        val micService = AaProtobuf.Writer()
            .int(FIELD_AVAILABLE_TYPE, AaServiceDiscovery.CODEC_AUDIO_PCM)      // available_type
            .message(FIELD_MICROPHONE_AUDIO_CONFIG, micAudioConfig)   // audio_config
            .build()
        return AaProtobuf.Writer()
            .int(FIELD_SERVICE_ID, AaServiceDiscovery.CHANNEL_MEDIA_SOURCE_MICROPHONE)
            .message(FIELD_MICROPHONE_MEDIA_SOURCE_SERVICE, micService)       // media_source_service
            .build()
    }

    /** Remaining services openauto registers: no required fields, so an empty body is valid. */
    fun buildExtraServices(): List<ByteArray> {
        // Skipped on purpose: bluetooth (required car_address),
        // navigation_status (required interval + cluster type) -- nothing to
        // guess about those yet.
        val extraServiceDefinitions = listOf(
            AaServiceDiscovery.CHANNEL_MEDIA_PLAYBACK_STATUS to
                AaServiceDiscovery.SERVICE_FIELD_MEDIA_PLAYBACK, // media_playback_service
            AaServiceDiscovery.CHANNEL_PHONE_STATUS to
                AaServiceDiscovery.SERVICE_FIELD_PHONE_STATUS, // phone_status_service
            AaServiceDiscovery.CHANNEL_MEDIA_BROWSER to
                AaServiceDiscovery.SERVICE_FIELD_MEDIA_BROWSER, // media_browser_service
            AaServiceDiscovery.CHANNEL_GENERIC_NOTIFICATION to
                AaServiceDiscovery.SERVICE_FIELD_GENERIC_NOTIFICATION, // generic_notification_service
            AaServiceDiscovery.CHANNEL_WIFI_PROJECTION to
                AaServiceDiscovery.SERVICE_FIELD_WIFI_PROJECTION, // wifi_projection_service
        )
        return extraServiceDefinitions.map { (channel, field) ->
            AaProtobuf.Writer()
                .int(FIELD_SERVICE_ID, channel)
                .message(field, ByteArray(0))
                .build()
        }
    }

    fun buildVendorService(config: AaServiceDiscovery.Config): ByteArray {
        val vendorExtension = AaProtobuf.Writer()
            .string(FIELD_VENDOR_EXTENSION_NAME, config.displayName)   // VendorExtensionService.name (required)
            .build()

        return AaProtobuf.Writer()
            .int(FIELD_SERVICE_ID, AaServiceDiscovery.CHANNEL_VENDOR_EXTENSION)
            .message(FIELD_VENDOR_EXTENSION_SERVICE, vendorExtension)
            .build()
    }

    fun buildConnectionConfig(): ByteArray {
        // ConnectionConfiguration.ping_configuration -- values copied from
        // openauto's AndroidAutoEntity::onServiceDiscoveryRequest(), which is a
        // known-good head unit: tracked=5, timeout=3000ms, interval=1000ms,
        // high-latency threshold=200ms. The phone appears to need this block;
        // without it our earlier 46-byte response was rejected with an EOF.
        val ping = AaProtobuf.Writer()
            .int(FIELD_PING_TIMEOUT_MS, PING_TIMEOUT_MS_VALUE)   // timeout_ms
            .int(FIELD_PING_INTERVAL_MS, PING_INTERVAL_MS_VALUE)   // interval_ms
            .int(
                FIELD_PING_HIGH_LATENCY_THRESHOLD_MS,
                PING_HIGH_LATENCY_THRESHOLD_MS_VALUE,
            ) // high_latency_threshold_ms
            .int(FIELD_PING_TRACKED_COUNT, PING_TRACKED_COUNT_VALUE)      // tracked_ping_count
            .build()
        return AaProtobuf.Writer()
            .message(FIELD_PING_CONFIGURATION, ping) // ping_configuration
            .build()
    }

    fun buildHeadUnitInfo(): ByteArray = AaProtobuf.Writer()
        .string(FIELD_HEAD_UNIT_INFO_MAKE, AaServiceDiscovery.HEAD_UNIT_NAME)   // make
        .string(FIELD_HEAD_UNIT_INFO_MODEL, "Universal")   // model
        .string(FIELD_HEAD_UNIT_INFO_YEAR, "2026")        // year
        .string(FIELD_HEAD_UNIT_INFO_VEHICLE_ID, "caraalink")   // vehicle_id
        .string(FIELD_HEAD_UNIT_INFO_HEAD_UNIT_MAKE, AaServiceDiscovery.HEAD_UNIT_NAME)   // head_unit_make
        .string(FIELD_HEAD_UNIT_INFO_HEAD_UNIT_MODEL, AaServiceDiscovery.HEAD_UNIT_MODEL)   // head_unit_model
        .string(FIELD_HEAD_UNIT_INFO_SOFTWARE_BUILD, "1")           // head_unit_software_build
        .string(FIELD_HEAD_UNIT_INFO_SOFTWARE_VERSION, "0.1.0")       // head_unit_software_version
        .build()
}
