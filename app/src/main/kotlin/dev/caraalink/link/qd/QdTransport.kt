package dev.caraalink.link.qd

import dev.caraalink.link.CaptureConfig
import dev.caraalink.link.CarTransport
import dev.caraalink.link.MirrorHost
import dev.caraalink.link.MirrorStream
import dev.caraalink.link.Queued
import dev.caraalink.link.TransportEnd

import android.os.Build
import dev.caraalink.util.Threads
import android.view.MotionEvent
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.usb.UsbAccessoryConnection
import org.json.JSONObject
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * Spike: QDLink's cable protocol on the accessory fd, feeding the same [MirrorHost]
 * as CarbitLink. Logs every car message so a remote tester's drive shows the real handshake.
 */
class QdTransport(
    internal val conn: UsbAccessoryConnection,
    internal val logger: DiagnosticLogger,
    internal val host: MirrorHost,
    internal val onClosed: (String, TransportEnd) -> Unit,
) : CarTransport {

    internal val queue = LinkedBlockingQueue<Queued>()
    internal val backlog = AtomicInteger()
    internal val closed = AtomicBoolean()
    internal var writer: Thread? = null
    internal var timer: Thread? = null
    internal val startedAt = System.currentTimeMillis()
    @Volatile internal var lastReadAt = startedAt
    @Volatile internal var reads = 0
    @Volatile internal var writeSince = 0L
    @Volatile internal var carInfo = false
    /** The car's first frame was 5A5A. */
    internal var json = false
    internal var appStatusResends = 0
    internal var appStatusAt = startedAt
    @Volatile internal var whitelist = false
    internal var whitelistWanted = false
    internal var carW = DEFAULT_CAR_W
    internal var carH = DEFAULT_CAR_H
    internal var encodingType = DEFAULT_ENCODING_TYPE
    internal var fps = 0
    internal var bitRate = 0
    internal var interval = 0
    internal var configured = false
    /** The car speaks the old `!BIN` format; QDLink then drops its JSON heartbeat. */
    @Volatile internal var bin = false
    /** The car's screen capture request: QDLink sends it back, amended, as every video header. */
    @Volatile internal var binScreen: ByteArray? = null
    internal var binHeartbeats = 0
    internal var binOther = 0
    internal var touches = 0
    @Volatile internal var framesSent = 0L
    @Volatile internal var videoBytes = 0L
    internal val video = VideoStream()
    internal val binHandler = QdBinHandler(this)

    fun start() {
        val a = conn.accessory
        logger.log("QD accessory: manufacturer=${a.manufacturer} model=${a.model} version=${a.version} " +
            "description=${a.description} uri=${a.uri} serial=${runCatching { a.serial }.getOrNull()}")
        writer = thread(name = "QDLink-writer", isDaemon = true) {
            Threads.setDisplayPriority()
            writeLoop()
        }
        logger.log("QD TX: AppStatus (!BIN)")
        send(QdFrames.appStatus(Build.VERSION.SDK_INT))
        thread(name = "QDLink-reader", isDaemon = true) {
            Threads.setDisplayPriority()
            readLoop()
        }
        timer = thread(name = "QDLink-timer", isDaemon = true) { timerLoop() }
    }

    override fun stop(reason: String, end: TransportEnd) {
        if (!closed.compareAndSet(false, true)) return
        logger.log("QD session closed: $reason (reads=$reads videoFrames=$framesSent)")
        writer?.interrupt()
        timer?.interrupt()
        conn.close()
        onClosed(reason, end)
    }

    internal fun send(frame: ByteArray, video: Boolean = false) {
        if (closed.get()) return
        backlog.addAndGet(frame.size)
        queue.put(Queued(frame, video))
    }

    internal fun sendJson(msgType: Int, text: String, log: Boolean = true) {
        if (log) logger.log("QD TX: $text")
        send(QdFrames.json(msgType, text))
    }

    internal fun sendCmd(name: String, para: JSONObject? = null) =
        sendJson(
            QdFrames.TYPE_CMD,
            JSONObject().put("CMD", name).apply { if (para != null) put("PARA", para) }.toString(),
        )

    internal fun writeLoop() {
        try {
            while (!closed.get()) {
                val f = queue.take()
                writeSince = System.currentTimeMillis()
                conn.output.write(f.bytes)
                writeSince = 0L
                backlog.addAndGet(-f.bytes.size)
            }
        } catch (_: InterruptedException) {
        } catch (e: IOException) {
            val writeReason = "write failed: ${e.message}"
            stop(writeReason, TransportEnd.fromReason(writeReason))
        }
    }

    internal fun readLoop() {
        val buf = ByteArray(QdFrames.CHUNK)
        val reader = QdReader(::onFrame, ::onBin) { junk ->
            logger.logBytes("QD RX junk", junk, minOf(junk.size, LOG_LIMIT_SHORT))
        }
        try {
            while (!closed.get()) {
                val n = conn.input.read(buf)
                if (n < 0) {
                    stop("read failed: end of stream", TransportEnd.IO_FAILURE)
                    return
                }
                if (n == 0) continue
                lastReadAt = System.currentTimeMillis()
                if (++reads <= RAW_READS_LOGGED) logger.logBytes("QD RX raw #$reads", buf, n)
                reader.feed(buf, n)
            }
        } catch (e: IOException) {
            val readReason = "read failed: ${e.message}"
            stop(readReason, TransportEnd.fromReason(readReason))
        }
    }

    internal fun timerLoop() {
        var tick = 0
        var silent = false
        try {
            while (!closed.get()) {
                Thread.sleep(TICK_MS)
                tick++
                val (cont, newSilent) = processTick(tick, silent)
                silent = newSilent
                if (!cont) return
            }
        } catch (_: InterruptedException) {
        }
    }

    internal fun processTick(tick: Int, silent: Boolean): Pair<Boolean, Boolean> {
        // QDLink: heartbeat every 3 s, the first after 1 s, before the car has said anything.
        if (tick % HEARTBEAT_EVERY == 1 && !bin) {
            sendJson(QdFrames.TYPE_CMD, """{"CMD":"HEARTBEAT"}""", log = tick == 1)
        }
        if (whitelist) {
            if (bin) sendHu("LEGAL_APP_ON", QdBin.INT_1, log = false)
            else sendJson(QdFrames.TYPE_APP, WHITELIST_ON, log = false)
        }
        val silentMs = System.currentTimeMillis() - lastReadAt
        var newSilent = silent
        if (silentMs >= SILENCE_MS && !silent) {
            newSilent = true
            logger.log("QD: no bytes from the car for ${silentMs / MS_PER_SECOND}s (reads=$reads)")
        } else if (silentMs < SILENCE_MS && silent) {
            newSilent = false
            logger.log("QD: the car is sending again")
        }
        if (tick % STATS_EVERY == 0) {
            logger.log(
                "QD stats: reads=$reads videoFrames=$framesSent " +
                    "videoBytes=$videoBytes backlog=${backlog.get()}",
            )
        }
        val stopReason = QdWatchdog.check(
            QdWatchdog.WatchdogState(
                System.currentTimeMillis(),
                startedAt,
                lastReadAt,
                reads > 0,
                carInfo,
                writeSince,
            ),
        )
        if (stopReason != null) {
            stop(stopReason, TransportEnd.WATCHDOG)
            return Pair(false, newSilent)
        }
        return Pair(true, newSilent)
    }

    internal fun onFrame(msgType: Int, payloadFormat: Int, payload: ByteArray) {
        json = true
        when {
            payloadFormat == QdFrames.FORMAT_JSON -> {
                val text = String(payload)
                logger.log("QD RX type=$msgType: $text")
                if (msgType == QdFrames.TYPE_CMD) {
                    runCatching { onCommand(JSONObject(text)) }.onFailure { logger.log("QD command failed: $it") }
                }
            }
            msgType == QdFrames.TYPE_TOUCH -> onTouch(payload)
            else -> logger.logBytes(
                "QD RX type=$msgType format=$payloadFormat size=${payload.size}",
                payload,
                minOf(payload.size, LOG_LIMIT_SHORT),
            )
        }
    }

    internal fun onCommand(msg: JSONObject) {
        val para = msg.optJSONObject("PARA") ?: JSONObject()
        when (msg.optString("CMD")) {
            "HEARTBEAT" -> if (!carInfo) resendAppStatus()
            "CAR_INFO" -> handleCarInfo(para)
            "VIDEO_SUP_REQ" -> handleVideoSupReq()
            "VIDEO_ARGS" -> handleVideoArgs(para)
            "VIDEO_CTRL" -> handleVideoCtrl(para)
            "KEY_FRAME_REQ" -> host.onStartVideo()
            "LAND_MODE_REQ" -> handleLandModeReq(para)
        }
    }

    internal fun handleCarInfo(para: JSONObject) {
        carInfo = true
        val w = para.optInt("CarWidth")
        val h = para.optInt("CarHeight")
        if (w > 0 || h > 0) {
            carW = evenInt(maxOf(w, h))
            carH = evenInt(minOf(w, h))
        }
        whitelistWanted = para.optJSONObject("CarFeature")?.optInt("legal_app_watch") == 1
        sendCmd("PHONE_INFO", phoneInfo(w, h, para.optInt("MirrorTypeReq")))
        sendCmd("UPDATE_NOTIFY", JSONObject().put("UpdateStatus", UPDATE_STATUS_AVAILABLE))
    }

    internal fun handleVideoSupReq() {
        sendCmd("VIDEO_SUP_RSP", JSONObject().put("VideoFormat", VIDEO_FORMAT).put("VideoSupport", 1))
        whitelist = whitelistWanted
    }

    internal fun handleVideoArgs(para: JSONObject) {
        encodingType = para.optInt("EncodingType").takeIf { it > 0 } ?: DEFAULT_ENCODING_TYPE
        fps = para.optInt("FrameRate")
        bitRate = para.optInt("BitRate")
        interval = para.optInt("FrameInterval")
        sendCmd("SPEECH_ARGS", JSONObject().put("EncodingType", 1).put("SampleRate", SPEECH_SAMPLE_RATE)
            .put("ChannelConfig", 1).put("AudioFormat", SPEECH_AUDIO_FORMAT))
        configure()
    }

    internal fun handleVideoCtrl(para: JSONObject) {
        if (para.optInt("PlayStatus") != 1) return
        if (!configured) configure()
        host.onDataStreamOpen(video)
    }

    internal fun handleLandModeReq(para: JSONObject) {
        sendCmd("LAND_MODE_RSP", JSONObject().put("Orientation", para.optInt("Orientation"))
            .put("Authority", 1).put("StatusArg", 0))
    }

    /** An old-format car: Version, capture support, the capture request and PlayStatus lead to video. */
    internal fun onBin(b: ByteArray, extra: ByteArray) {
        if (!bin) {
            // QDLink keeps to the format of the car's first frame.
            if (json) return logger.logBytes("QD RX !BIN in a 5A5A session", b, LOG_LIMIT_MEDIUM)
            bin = true
            carInfo = true // Version stands in for CAR_INFO; no handshake timeout.
            logger.log("QD: the car speaks the old !BIN format")
        }
        val bb = ByteBuffer.wrap(b)
        val type = bb.getInt(OFF_BLOCK_TYPE)
        val action = bb.getInt(OFF_ACTION)
        val cmd = bb.getInt(OFF_CMD)
        val value = bb.getInt(OFF_VALUE)
        when (type) {
            QdBin.TYPE_CMD -> if (action == 1) handleBinCmd(b, cmd, value)
            QdBin.TYPE_SCREEN -> if (action == QdBin.ACTION_ENCODER_ARGS) {
                fps = bb.getInt(OFF_ENCODER_FPS)
                bitRate = bb.getInt(OFF_ENCODER_BITRATE)
                interval = bb.getInt(OFF_ENCODER_INTERVAL)
                configure()
            } else {
                binHandler.onScreenRequest(b)
            }
            QdBin.TYPE_HU -> handleBinHu(b, extra, action, type, cmd)
            QdBin.TYPE_TOUCH -> binHandler.onBinTouch(bb)
            else -> if (binOther++ < BIN_OTHER_LOGGED) {
                logger.logBytes("QD RX !BIN type=$type action=$action cmd=$cmd", b, LOG_LIMIT_HEADER)
            }
        }
    }

    internal fun handleBinCmd(b: ByteArray, cmd: Int, value: Int) {
        if (cmd == QdBin.CMD_HEARTBEAT) {
            if (binHeartbeats++ < 2) logger.log("QD RX !BIN heartbeat value=$value")
            // QDLink 1.9.8 answers with ret 1.
            if (value == 1) send(QdBin.reply(b, REPLY_KEEP_HEARTBEAT).putInt(OFF_REPLY_SDK, 1).array())
        } else {
            logger.log("QD RX !BIN cmd=$cmd value=$value")
            onBinCommand(b, cmd, value)
        }
    }

    internal fun handleBinHu(b: ByteArray, extra: ByteArray, action: Int, type: Int, cmd: Int) {
        if (action == 1) {
            onHuMsg(extra.copyOf(minOf(maxOf(ByteBuffer.wrap(b).getInt(OFF_LEN), 0), extra.size)))
        } else if ((OFF_LEN until b.size).all { b[it].toInt() == 0 }) {
            Unit
        } else if (binOther++ < BIN_OTHER_LOGGED) {
            logger.logBytes("QD RX !BIN type=$type action=$action cmd=$cmd", b, LOG_LIMIT_HEADER)
        }
    }

    internal fun onBinCommand(b: ByteArray, cmd: Int, value: Int) {
        val bb = ByteBuffer.wrap(b)
        when (cmd) {
            QdBin.CMD_VERSION -> {
                lastCapture = null // A full handshake: the car will ask again.
                val w = bb.getInt(OFF_VERSION_W)
                val h = bb.getInt(OFF_VERSION_H)
                val versionText = String(b, VERSION_TEXT_OFFSET, VERSION_TEXT_LEN).trim('\u0000', ' ')
                val typeText = String(b, OFF_VERSION_TYPE, VERSION_TYPE_LEN).trim('\u0000', ' ')
                logger.log("QD car: ${w}x$h version='$versionText' type='$typeText'")
                if (w > 0 && h > 0) {
                    carW = evenInt(maxOf(w, h))
                    carH = evenInt(minOf(w, h))
                }
                sendVersionReply(b)
            }
            QdBin.CMD_CAPTURE_SUPPORT -> {
                // QDLink says yes only once the user accepts the capture dialog, so never at once.
                thread(name = "QDLink-consent", isDaemon = true) {
                    Thread.sleep(CONSENT_MS)
                    if (closed.get()) return@thread
                    send(QdBin.reply(b, REPLY_KEEP).putInt(OFF_REPLY_SDK, 1).array())
                    logger.log("QD TX: MirrorSupport ret=1")
                }
                // QDLink's pauses, also on its reader thread: they set the order of all its answers.
                Thread.sleep(CAPTURE_PAUSE_MS)
                sendHu("phoneready")
                Thread.sleep(CAPTURE_PAUSE_MS)
                sendHu("phonereadynew")
            }
            QdBin.CMD_PLAY_STATUS -> if (value == 1) handlePlayStatus()
            QdBin.CMD_KEY_FRAME -> host.onStartVideo()
            QdBin.CMD_LAND_MODE -> {
                val reply = QdBin.reply(b, REPLY_KEEP_HEARTBEAT).putInt(OFF_REPLY_SDK, value)
                send(reply.putInt(OFF_REPLY_RESULT, 1).array())
                logger.log("QD TX: LandMode $value ok")
            }
        }
    }

    internal fun handlePlayStatus() {
        if (!configured) {
            if (binScreen == null) lastCapture?.let { c ->
                logger.log("QD: the car skipped its capture request, using its last one")
                binHandler.useScreen(c.screen)
                fps = c.fps
                bitRate = c.bitRate
                interval = c.interval
            }
            configure()
        }
        host.onDataStreamOpen(video)
    }

    internal fun sendVersionReply(b: ByteArray) {
        val sizes = phoneSizes()
        send(
            QdBin.reply(b, REPLY_KEEP).putInt(OFF_REPLY_SDK, Build.VERSION.SDK_INT)
                .putInt(OFF_REPLY_PHONE_LONG, sizes.long).putInt(OFF_REPLY_PHONE_SHORT, sizes.short)
                .putInt(OFF_REPLY_MIRROR_W, sizes.mirrorWidth).putInt(OFF_REPLY_MIRROR_H, sizes.mirrorHeight)
                .array(),
        )
        send(QdBin.upgrade())
        logger.log("QD TX: Version reply + Upgrade")
    }


    internal fun onHuMsg(p: ByteArray) {
        val logic = QdBin.logicId(p)
        if (logic != "heartbeat") logger.log("QD RX A6A6: ${String(p)}")
        when (logic) {
            "HUINFO" -> {
                Thread.sleep(HU_PAUSE_MS)
                sendHu("phoneinitok")
                sendHu("NEEDUPGRADE", QdBin.INT_1) // No update for the car's link app.
                // QDLink starts its 1 s LEGAL_APP_ON timer here when the car watches apps.
                whitelist = Regex("legal_app_watch\\W+1").containsMatchIn(String(p))
            }
            "BTADDRESS" -> sendHu("BTADDRESS", """{"D":0,"T":"s","V":"00:00:00:00:00:00"}""")
            // ponytail: always "this phone is on the car's Bluetooth"; QDLink checks A2DP, which
            // needs BLUETOOTH_CONNECT.
            "CARBTADDRESS" -> sendHu("COMPARE_OK")
        }
    }


    internal fun sendHu(logic: String, vararg args: String, log: Boolean = true) {
        if (log) logger.log("QD TX A6A6: $logic ${args.joinToString()}")
        send(QdBin.huMsg(QdBin.a6a6(logic, *args)))
    }

    /** The car is alive but missed our AppStatus: send it again, a few times at most. */
    internal fun resendAppStatus() {
        val now = System.currentTimeMillis()
        if (appStatusResends >= APP_STATUS_RESENDS || now - appStatusAt < APP_STATUS_GAP_MS) return
        appStatusResends++
        appStatusAt = now
        logger.log(
            "QD TX: AppStatus again ($appStatusResends/$APP_STATUS_RESENDS), " +
                "the car sends heartbeats but no CAR_INFO",
        )
        send(QdFrames.appStatus(Build.VERSION.SDK_INT))
    }

    internal fun configure() {
        configured = true
        binScreen?.let { lastCapture = Capture(it, fps, bitRate, interval) }
        logger.log(
            "QD video: ${carW}x$carH fps=${videoFps()} bitRate=${videoBitRate()} " +
                "(car asked fps=$fps bitRate=$bitRate interval=$interval type=$encodingType)",
        )
        host.onCaptureConfig(CaptureConfig(carW, carH, videoFps(), 1, videoBitRate(), 0, 0, 0, align = 2))
    }

    // QDLink 1.9.8's defaults when the car asks for nothing.
    internal fun videoFps() = fps.takeIf { it > 0 } ?: DEFAULT_FPS
    internal fun videoBitRate() = bitRate.takeIf { it > 0 } ?: DEFAULT_BITRATE

    /** Phone long and short side, and the car-shaped mirror area that fits in them. */
    internal fun phoneSizes(): QdPhoneSizes {
        val dm = android.content.res.Resources.getSystem().displayMetrics
        return qdPhoneSizes(
            maxOf(dm.widthPixels, dm.heightPixels),
            minOf(dm.widthPixels, dm.heightPixels),
            carW,
            carH,
        )
    }

    internal fun phoneInfo(w: Int, h: Int, mirrorType: Int): JSONObject =
        qdPhoneInfo(w, h, mirrorType, phoneSizes())

    internal fun onTouch(p: ByteArray) {
        if (p.size < TOUCH_MIN_BYTES) {
            logger.logBytes("QD RX short touch", p, p.size)
            return
        }
        val bb = ByteBuffer.wrap(p)
        val action = bb.getInt(0)
        val fingerAction = p[TOUCH_FINGER_ACTION_INDEX].toInt()
        val x = bb.getFloat(TOUCH_X_OFFSET)
        val y = bb.getFloat(TOUCH_Y_OFFSET)
        if (touches++ < TOUCHES_LOGGED) {
            logger.log(
                "QD touch action=$action fingers=${p[TOUCH_FINGERS_INDEX]} id=${p[TOUCH_ID_INDEX]} " +
                    "fingerAction=$fingerAction x=$x y=$y",
            )
        }
        // 1.9.8 reads the per-finger action (1 down, 2 up, 3 move); 1.4.4 passed the int as an Android action.
        val ev = when (fingerAction) {
            1 -> MotionEvent.ACTION_DOWN
            2 -> MotionEvent.ACTION_UP
            TOUCH_FINGER_MOVE -> MotionEvent.ACTION_MOVE
            else -> action.takeIf { it in 0..2 } ?: return
        }
        host.onTouch(ev, x.toInt(), y.toInt())
    }

    /** CarSession hands over int32 LE length + Annex-B frames, as on CarbitLink's data channel. */
    internal inner class VideoStream : MirrorStream {
        override val localId = 0
        override val closed get() = this@QdTransport.closed.get()
        internal var parameterSets: ByteArray? = null

        override fun write(data: ByteArray) {
            val bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            while (bb.remaining() >= LENGTH_PREFIX_BYTES) {
                val n = bb.int
                if (n <= 0 || n > bb.remaining()) return
                val au = ByteArray(n).also { bb.get(it) }
                processAu(au, n)
            }
        }

        internal fun processAu(au: ByteArray, n: Int) {
            val nal = QdFrames.nalType(au)
            if (nal == NAL_SPS_PPS) {
                parameterSets = au
                return
            }
            if (bin) {
                // QDLink 1.5.0 sends SPS+PPS as their own frame; we repeat them before each key
                // frame, which some encoders open with SEI or AUD.
                if (nal != 1) parameterSets?.let { send(binFrame(it), video = true) }
                send(binFrame(au), video = true)
            } else {
                // QDLink 1.9.8 sends SPS+PPS ahead of every frame over USB.
                parameterSets?.let { send(videoFrame(it), video = true) }
                send(videoFrame(au), video = true)
            }
            framesSent++
            videoBytes += n
            if (framesSent <= FRAMES_LOGGED) {
                logger.log("QD video frame #$framesSent ($n bytes, nal ${QdFrames.nalType(au)})")
            }
        }

        internal fun videoFrame(au: ByteArray) = QdFrames.frame(QdFrames.TYPE_VIDEO, QdFrames.FORMAT_H264, au,
            QdFrames.videoExt(QdFrames.VideoExtParams(carW, carH, encodingType, fps, bitRate, interval)))

        /** The car's capture request up to 208, amended as QDLink's in-app capture does, then the AU padded to 512. */
        internal fun binFrame(au: ByteArray): ByteArray {
            val total = QdBin.SIZE + (au.size + QdBin.SIZE - 1) / QdBin.SIZE * QdBin.SIZE
            val sizes = phoneSizes()
            val fallback = QdBin.block(QdBin.TYPE_SCREEN, 0, BLOCK_REQ_SIZE, BLOCK_RESP_SIZE).array()
            val header = QdBin.reply(binScreen ?: fallback, HEADER_BYTES)
            val rate = header.getInt(OFF_SCREEN_FPS).takeIf { it > 0 } ?: DEFAULT_FPS
            val gop = header.getInt(OFF_SCREEN_INTERVAL).takeIf { it > 0 } ?: DEFAULT_GOP
            header.putInt(OFF_TOTAL, total).putInt(OFF_AU_SIZE, au.size)
                .putInt(OFF_PHONE_LONG, sizes.long).putInt(OFF_PHONE_SHORT, sizes.short)
                .putInt(OFF_CAR_W, carW).putInt(OFF_CAR_H, carH)
                .putInt(OFF_HDR_ENCODING, DEFAULT_ENCODING_TYPE).putInt(OFF_ROTATION, ROTATION_LANDSCAPE)
                .putInt(OFF_HDR_FLAG, 1).putInt(OFF_MAX_W, MAX_VIDEO_W).putInt(OFF_MAX_H, MAX_VIDEO_H)
                .putInt(OFF_SCREEN_FPS, rate).putInt(OFF_SCREEN_INTERVAL, gop)
                .putInt(OFF_HDR_FPS, rate).putInt(OFF_HDR_BITRATE, header.getInt(OFF_SCREEN_BITRATE))
                .putInt(OFF_HDR_GOP, gop).putInt(OFF_HDR_END, 1)
            if (framesSent == 0L) logger.logBytes("QD TX !BIN video header", header.array(), HEADER_BYTES)
            return ByteBuffer.allocate(total).put(header.array()).put(au).array()
        }

        override fun backlogAgeMs() = queue.peek()?.ageMs() ?: 0L

        // Heartbeats and replies stay queued; only video is dropped.
        override fun clearBacklog() {
            queue.removeIf { q -> q.video.also { if (it) backlog.addAndGet(-q.bytes.size) } }
        }
    }

    internal class Capture(val screen: ByteArray, val fps: Int, val bitRate: Int, val interval: Int)

    companion object {
        /** Reopened mid-session, the car goes straight to PlayStatus without its size and encoder args. */
        @Volatile internal var lastCapture: Capture? = null

        const val MANUFACTURER = "Neusoft"
        internal const val RAW_READS_LOGGED = 12
        internal const val TOUCHES_LOGGED = 200
        internal const val SILENCE_MS = 5_000L
        internal const val WHITELIST_ON =
            """{"AppID":"Mirror","FunctionID":"WhitelistAppOn","Para":{"WhitelistAppOn":1}}"""

        internal const val CONSENT_MS = 2_500L
        internal const val APP_STATUS_RESENDS = 3
        internal const val APP_STATUS_GAP_MS = 2_500L
        internal const val DEFAULT_CAR_W = 800
        internal const val DEFAULT_CAR_H = 480
        internal const val DEFAULT_ENCODING_TYPE = 3
        internal const val DEFAULT_FPS = 24
        internal const val DEFAULT_GOP = 4
        internal const val DEFAULT_BITRATE = 4_000_000
        internal const val TICK_MS = 1000L
        internal const val HEARTBEAT_EVERY = 3
        internal const val STATS_EVERY = 10
        internal const val HU_PAUSE_MS = 500L
        internal const val CAPTURE_PAUSE_MS = 300L
        internal const val UPDATE_STATUS_AVAILABLE = 5
        internal const val VIDEO_FORMAT = 3
        internal const val SPEECH_SAMPLE_RATE = 16000
        internal const val SPEECH_AUDIO_FORMAT = 16
        internal const val BIN_OTHER_LOGGED = 60
        internal const val LOG_LIMIT_SHORT = 64
        internal const val LOG_LIMIT_MEDIUM = 96
        internal const val MS_PER_SECOND = 1000L
        internal const val HEX_RADIX = 16
        internal const val LOG_LIMIT_HEADER = 208
        internal const val TOUCH_MIN_BYTES = 15
        internal const val TOUCH_FINGERS_INDEX = 4
        internal const val TOUCH_ID_INDEX = 5
        internal const val TOUCH_FINGER_ACTION_INDEX = 6
        internal const val TOUCH_X_OFFSET = 7
        internal const val TOUCH_Y_OFFSET = 11
        internal const val TOUCH_FINGER_MOVE = 3
        internal const val TOUCH_EVENT_DOWN = 0x8000
        internal const val TOUCH_EVENT_MOVE = 0x8001
        internal const val U16_MASK = 0xFFFF
        internal const val OFF_BLOCK_TYPE = 4
        internal const val OFF_TOTAL = 8
        internal const val OFF_ACTION = 28
        internal const val OFF_LEN = 64
        internal const val OFF_CMD = 68
        internal const val OFF_VALUE = 72
        internal const val OFF_ENCODER_FPS = 64
        internal const val OFF_ENCODER_BITRATE = 68
        internal const val OFF_ENCODER_INTERVAL = 72
        internal const val OFF_SCREEN_W = 64
        internal const val OFF_SCREEN_H = 68
        internal const val OFF_SCREEN_ENCODING = 80
        internal const val OFF_SCREEN_FPS = 180
        internal const val OFF_SCREEN_BITRATE = 184
        internal const val OFF_SCREEN_INTERVAL = 188
        internal const val OFF_VERSION_W = 128
        internal const val OFF_VERSION_H = 132
        internal const val OFF_VERSION_TYPE = 104
        internal const val VERSION_TEXT_OFFSET = 72
        internal const val VERSION_TEXT_LEN = 32
        internal const val VERSION_TYPE_LEN = 16
        internal const val REPLY_KEEP = 72
        internal const val REPLY_KEEP_HEARTBEAT = 76
        internal const val OFF_REPLY_SDK = 192
        internal const val OFF_REPLY_RESULT = 196
        internal const val OFF_REPLY_PHONE_LONG = 196
        internal const val OFF_REPLY_PHONE_SHORT = 200
        internal const val OFF_REPLY_MIRROR_W = 204
        internal const val OFF_REPLY_MIRROR_H = 208
        internal const val OFF_TOUCH_COUNT = 64
        internal const val OFF_TOUCH_EVENT = 66
        internal const val OFF_TOUCH_X = 68
        internal const val OFF_TOUCH_Y = 70
        internal const val OFF_HDR_BITRATE = 196
        internal const val HEADER_BYTES = 208
        internal const val BLOCK_REQ_SIZE = 28
        internal const val BLOCK_RESP_SIZE = 88
        internal const val OFF_AU_SIZE = 92
        internal const val OFF_PHONE_LONG = 100
        internal const val OFF_PHONE_SHORT = 104
        internal const val OFF_CAR_W = 116
        internal const val OFF_CAR_H = 120
        internal const val OFF_HDR_ENCODING = 132
        internal const val OFF_ROTATION = 136
        internal const val OFF_HDR_FLAG = 140
        internal const val OFF_MAX_W = 148
        internal const val OFF_MAX_H = 152
        internal const val OFF_HDR_FPS = 192
        internal const val OFF_HDR_GOP = 200
        internal const val OFF_HDR_END = 204
        internal const val ROTATION_LANDSCAPE = 90
        internal const val MAX_VIDEO_W = 1920
        internal const val MAX_VIDEO_H = 1080
        internal const val LENGTH_PREFIX_BYTES = 4
        internal const val NAL_SPS_PPS = 7
        internal const val FRAMES_LOGGED = 3
    }
}
