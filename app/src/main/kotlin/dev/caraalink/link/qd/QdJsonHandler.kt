package dev.caraalink.link.qd

import org.json.JSONObject

/**
 * Extracted handler for the QDLink JSON (new-format) car path: car info,
 * video setup args, control and land-mode requests, plus the AppStatus resend.
 * Owns its own retry counters; delegates transport I/O back to [QdTransport].
 */
class QdJsonHandler(
    private val transport: QdTransport,
) {
    private var appStatusResends = 0
    private var appStatusAt: Long = System.currentTimeMillis()

    fun onCommand(msg: JSONObject) {
        val para = msg.optJSONObject("PARA") ?: JSONObject()
        when (msg.optString("CMD")) {
            "HEARTBEAT" -> if (!transport.carInfo) resendAppStatus()
            "CAR_INFO" -> handleCarInfo(para)
            "VIDEO_SUP_REQ" -> handleVideoSupReq()
            "VIDEO_ARGS" -> handleVideoArgs(para)
            "VIDEO_CTRL" -> handleVideoCtrl(para)
            "KEY_FRAME_REQ" -> transport.host.onStartVideo()
            "LAND_MODE_REQ" -> handleLandModeReq(para)
        }
    }

    private fun handleCarInfo(para: JSONObject) {
        transport.carInfo = true
        val w = para.optInt("CarWidth")
        val h = para.optInt("CarHeight")
        if (w > 0 || h > 0) {
            transport.carW = evenInt(kotlin.math.max(w, h))
            transport.carH = evenInt(kotlin.math.min(w, h))
        }
        transport.whitelistWanted = para.optJSONObject("CarFeature")?.optInt("legal_app_watch") == 1
        transport.sendCmd("PHONE_INFO", phoneInfo(w, h, para.optInt("MirrorTypeReq")))
        transport.sendCmd("UPDATE_NOTIFY", JSONObject().put("UpdateStatus", QdTransport.UPDATE_STATUS_AVAILABLE))
    }

    private fun handleVideoSupReq() {
        transport.sendCmd(
            "VIDEO_SUP_RSP",
            JSONObject().put("VideoFormat", QdTransport.VIDEO_FORMAT).put("VideoSupport", 1),
        )
        transport.whitelist = transport.whitelistWanted
    }

    private fun handleVideoArgs(para: JSONObject) {
        transport.encodingType = para.optInt("EncodingType").takeIf { it > 0 } ?: QdTransport.DEFAULT_ENCODING_TYPE
        transport.fps = para.optInt("FrameRate")
        transport.bitRate = para.optInt("BitRate")
        transport.interval = para.optInt("FrameInterval")
        transport.sendCmd(
            "SPEECH_ARGS",
            JSONObject().put("EncodingType", 1).put("SampleRate", QdTransport.SPEECH_SAMPLE_RATE)
                .put("ChannelConfig", 1).put("AudioFormat", QdTransport.SPEECH_AUDIO_FORMAT),
        )
        transport.configure()
    }

    private fun handleVideoCtrl(para: JSONObject) {
        if (para.optInt("PlayStatus") != 1) return
        if (!transport.configured) transport.configure()
        transport.host.onDataStreamOpen(transport.video)
    }

    private fun handleLandModeReq(para: JSONObject) {
        transport.sendCmd(
            "LAND_MODE_RSP",
            JSONObject().put("Orientation", para.optInt("Orientation"))
                .put("Authority", 1).put("StatusArg", 0),
        )
    }

    /** The car is alive but missed our AppStatus: send it again, a few times at most. */
    private fun resendAppStatus() {
        val now = System.currentTimeMillis()
        if (appStatusResends >= QdTransport.APP_STATUS_RESENDS ||
            now - appStatusAt < QdTransport.APP_STATUS_GAP_MS
        ) return
        appStatusResends++
        appStatusAt = now
        transport.logger.log(
            "QD TX: AppStatus again ($appStatusResends/${QdTransport.APP_STATUS_RESENDS}), " +
                "the car sends heartbeats but no CAR_INFO",
        )
        transport.send(QdFrames.appStatus(android.os.Build.VERSION.SDK_INT))
    }

    private fun phoneInfo(w: Int, h: Int, mirrorType: Int): JSONObject =
        qdPhoneInfo(w, h, mirrorType, transport.phoneSizes())
}
