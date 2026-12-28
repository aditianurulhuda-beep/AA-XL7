package dev.caraalink.link.qd

/**
 * Extracted handler for the QDLink "!BIN" (old-format) car path.
 * Owns bin-related state and dispatch; delegates transport I/O back to [QdTransport].
 */
class QdBinHandler(
    private val transport: QdTransport,
) {
    fun handleBinHu(b: ByteArray, extra: ByteArray, action: Int, type: Int, cmd: Int) {
        if (action == 1) {
            onHuMsg(extra.copyOf(minOf(maxOf(java.nio.ByteBuffer.wrap(b).getInt(QdTransport.OFF_LEN), 0), extra.size)))
        } else if ((QdTransport.OFF_LEN until b.size).all { b[it].toInt() == 0 }) {
            Unit
        } else if (transport.binOther++ < QdTransport.BIN_OTHER_LOGGED) {
            transport.logger.logBytes("QD RX !BIN type=$type action=$action cmd=$cmd", b, QdTransport.LOG_LIMIT_HEADER)
        }
    }

    fun onBin(b: ByteArray, extra: ByteArray) {
        if (!transport.bin) {
            // QDLink keeps to the format of the car's first frame.
            if (transport.json) return transport.logger.logBytes(
                "QD RX !BIN in a 5A5A session", b, QdTransport.LOG_LIMIT_MEDIUM,
            )
            transport.bin = true
            // Version stands in for CAR_INFO; no handshake timeout.
            transport.carInfo = true
            transport.logger.log("QD: the car speaks the old !BIN format")
        }
        val bb = java.nio.ByteBuffer.wrap(b)
        val type = bb.getInt(QdTransport.OFF_BLOCK_TYPE)
        val action = bb.getInt(QdTransport.OFF_ACTION)
        val cmd = bb.getInt(QdTransport.OFF_CMD)
        val value = bb.getInt(QdTransport.OFF_VALUE)
        when (type) {
            QdBin.TYPE_CMD -> if (action == 1) handleBinCmd(b, cmd, value)
            QdBin.TYPE_SCREEN -> if (action == QdBin.ACTION_ENCODER_ARGS) {
                transport.fps = bb.getInt(QdTransport.OFF_ENCODER_FPS)
                transport.bitRate = bb.getInt(QdTransport.OFF_ENCODER_BITRATE)
                transport.interval = bb.getInt(QdTransport.OFF_ENCODER_INTERVAL)
                transport.configure()
            } else {
                onScreenRequest(b)
            }
            QdBin.TYPE_HU -> handleBinHu(b, extra, action, type, cmd)
            QdBin.TYPE_TOUCH -> onBinTouch(bb)
            else -> if (transport.binOther++ < QdTransport.BIN_OTHER_LOGGED) {
                transport.logger.logBytes(
                    "QD RX !BIN type=$type action=$action cmd=$cmd", b, QdTransport.LOG_LIMIT_HEADER,
                )
            }
        }
    }

    /** The car's screen capture request: size at 64/68, encoding at 80, rate at 180/184/188. */
    fun onScreenRequest(b: ByteArray) {
        transport.logger.logBytes("QD RX !BIN screen request", b, QdTransport.LOG_LIMIT_HEADER)
        useScreen(b)
        transport.send(QdBin.speech())
    }

    fun useScreen(b: ByteArray) {
        transport.binScreen = b
        val bb = java.nio.ByteBuffer.wrap(b)
        val w = bb.getInt(QdTransport.OFF_SCREEN_W)
        val h = bb.getInt(QdTransport.OFF_SCREEN_H)
        if (w > 0 && h > 0) {
            transport.carW = evenInt(kotlin.math.max(w, h))
            transport.carH = evenInt(kotlin.math.min(w, h))
        }
        transport.encodingType = bb.getInt(QdTransport.OFF_SCREEN_ENCODING)
            .takeIf { it > 0 } ?: QdTransport.DEFAULT_ENCODING_TYPE
        transport.fps = bb.getInt(QdTransport.OFF_SCREEN_FPS)
        transport.bitRate = bb.getInt(QdTransport.OFF_SCREEN_BITRATE)
        transport.interval = bb.getInt(QdTransport.OFF_SCREEN_INTERVAL)
    }

    /** InputControl: int16 event 0x8000 down, 0x8001 move, else up, at 66; x, y at 68/70. */
    fun onBinTouch(bb: java.nio.ByteBuffer) {
        val event = bb.getShort(QdTransport.OFF_TOUCH_EVENT).toInt() and QdTransport.U16_MASK
        val x = bb.getShort(QdTransport.OFF_TOUCH_X).toInt()
        val y = bb.getShort(QdTransport.OFF_TOUCH_Y).toInt()
        if (transport.touches++ < QdTransport.TOUCHES_LOGGED) {
            transport.logger.log(
                "QD touch event=0x${event.toString(QdTransport.HEX_RADIX)} " +
                    "count=${bb.getShort(QdTransport.OFF_TOUCH_COUNT)} x=$x y=$y",
            )
        }
        val ev = when (event) {
            QdTransport.TOUCH_EVENT_DOWN -> android.view.MotionEvent.ACTION_DOWN
            QdTransport.TOUCH_EVENT_MOVE -> android.view.MotionEvent.ACTION_MOVE
            else -> android.view.MotionEvent.ACTION_UP
        }
        transport.host.onTouch(ev, x, y)
    }

    fun handlePlayStatus() {
        if (!transport.configured) {
            if (transport.binScreen == null) QdTransport.lastCapture?.let { c ->
                transport.logger.log("QD: the car skipped its capture request, using its last one")
                useScreen(c.screen)
                transport.fps = c.fps
                transport.bitRate = c.bitRate
                transport.interval = c.interval
            }
            transport.configure()
        }
        transport.host.onDataStreamOpen(transport.video)
    }

    fun sendVersionReply(b: ByteArray) {
        val sizes = transport.phoneSizes()
        transport.send(
            QdBin.reply(b, QdTransport.REPLY_KEEP).putInt(QdTransport.OFF_REPLY_SDK, android.os.Build.VERSION.SDK_INT)
                .putInt(QdTransport.OFF_REPLY_PHONE_LONG, sizes.long)
                .putInt(QdTransport.OFF_REPLY_PHONE_SHORT, sizes.short)
                .putInt(QdTransport.OFF_REPLY_MIRROR_W, sizes.mirrorWidth)
                .putInt(QdTransport.OFF_REPLY_MIRROR_H, sizes.mirrorHeight)
                .array(),
        )
        transport.send(QdBin.upgrade())
        transport.logger.log("QD TX: Version reply + Upgrade")
    }

    fun onBinCommand(b: ByteArray, cmd: Int, value: Int) {
        val bb = java.nio.ByteBuffer.wrap(b)
        when (cmd) {
            QdBin.CMD_VERSION -> {
                // A full handshake: the car will ask again.
                QdTransport.lastCapture = null
                val w = bb.getInt(QdTransport.OFF_VERSION_W)
                val h = bb.getInt(QdTransport.OFF_VERSION_H)
                val versionText = String(
                    b, QdTransport.VERSION_TEXT_OFFSET, QdTransport.VERSION_TEXT_LEN,
                ).trim('\u0000', ' ')
                val typeText = String(b, QdTransport.OFF_VERSION_TYPE, QdTransport.VERSION_TYPE_LEN).trim('\u0000', ' ')
                transport.logger.log("QD car: ${w}x$h version='$versionText' type='$typeText'")
                if (w > 0 && h > 0) {
                    transport.carW = evenInt(kotlin.math.max(w, h))
                    transport.carH = evenInt(kotlin.math.min(w, h))
                }
                sendVersionReply(b)
            }
            QdBin.CMD_CAPTURE_SUPPORT -> {
                Thread {
                    Thread.sleep(QdTransport.CONSENT_MS)
                    if (transport.closed.get()) return@Thread
                    transport.send(QdBin.reply(b, QdTransport.REPLY_KEEP).putInt(QdTransport.OFF_REPLY_SDK, 1).array())
                    transport.logger.log("QD TX: MirrorSupport ret=1")
                }.apply { isDaemon = true; name = "QDLink-consent" }.start()
                Thread.sleep(QdTransport.CAPTURE_PAUSE_MS)
                transport.sendHu("phoneready")
                Thread.sleep(QdTransport.CAPTURE_PAUSE_MS)
                transport.sendHu("phonereadynew")
            }
            QdBin.CMD_PLAY_STATUS -> if (value == 1) handlePlayStatus()
            QdBin.CMD_KEY_FRAME -> transport.host.onStartVideo()
            QdBin.CMD_LAND_MODE -> {
                val reply = QdBin.reply(b, QdTransport.REPLY_KEEP_HEARTBEAT).putInt(QdTransport.OFF_REPLY_SDK, value)
                transport.send(reply.putInt(QdTransport.OFF_REPLY_RESULT, 1).array())
                transport.logger.log("QD TX: LandMode $value ok")
            }
        }
    }

    fun handleBinCmd(b: ByteArray, cmd: Int, value: Int) {
        if (cmd == QdBin.CMD_HEARTBEAT) {
            if (transport.binHeartbeats++ < 2) transport.logger.log("QD RX !BIN heartbeat value=$value")
            // QDLink 1.9.8 answers with ret 1.
            if (value == 1) transport.send(
                QdBin.reply(b, QdTransport.REPLY_KEEP_HEARTBEAT).putInt(QdTransport.OFF_REPLY_SDK, 1).array(),
            )
        } else {
            transport.logger.log("QD RX !BIN cmd=$cmd value=$value")
            onBinCommand(b, cmd, value)
        }
    }

    fun onHuMsg(p: ByteArray) {
        val logic = QdBin.logicId(p)
        if (logic != "heartbeat") transport.logger.log("QD RX A6A6: ${String(p)}")
        when (logic) {
            "HUINFO" -> {
                // QDLink starts its 1 s LEGAL_APP_ON timer here when the car watches apps.
                Thread.sleep(QdTransport.HU_PAUSE_MS)
                transport.sendHu("phoneinitok")
                transport.sendHu("NEEDUPGRADE", QdBin.INT_1) // No update for the car's link app.
                // QDLink's pauses, also on its reader thread: they set the order of all its answers.
                transport.whitelist = Regex("legal_app_watch\\W+1").containsMatchIn(String(p))
            }
            "BTADDRESS" -> transport.sendHu("BTADDRESS", """{"D":0,"T":"s","V":"00:00:00:00:00:00"}""")
            // ponytail: always "this phone is on the car's Bluetooth"; QDLink checks A2DP, which
            // needs BLUETOOTH_CONNECT.
            "CARBTADDRESS" -> transport.sendHu("COMPARE_OK")
        }
    }
}
