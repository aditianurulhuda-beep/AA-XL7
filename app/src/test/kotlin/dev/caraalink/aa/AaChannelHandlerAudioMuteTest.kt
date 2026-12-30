package dev.caraalink.aa

import android.content.Context
import android.content.SharedPreferences
import dev.caraalink.diagnostics.DiagnosticLogger
import java.util.concurrent.Executor
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

/**
 * Pins the mute/resume behaviour added for wireless drop + handover: after
 * [AaChannelHandler.stopAudio] a new MEDIA_CODEC_CONFIG on the media-sink audio
 * channel must not touch audio at all, and [AaChannelHandler.resumeAudio] must
 * let it create (or reconfigure) a player again.
 *
 * The player is constructed on the calling thread immediately before its
 * setCodecConfig task is queued on [audioExecutor], so the number of queued
 * tasks is a direct proxy for "audio was created/touched".
 */
class AaChannelHandlerAudioMuteTest {

    private val preferences = mock(SharedPreferences::class.java)
    private val context = mock(Context::class.java).also {
        // logChannelMessage() reads the verbose-logging pref; the mock context
        // would otherwise return null and NPE on the platform-typed getter.
        `when`(it.getSharedPreferences(anyString(), anyInt())).thenReturn(preferences)
    }
    private val logger = mock(DiagnosticLogger::class.java)
    private val channel = FakeAaChannelSender()
    private val audioExecutor = RecordingExecutor()

    private fun newHandler(): AaChannelHandler = AaChannelHandler(
        AaChannelHandler.Deps(
            context = context,
            preview = false,
            logger = logger,
            videoSinkState = AaVideoSink(),
            avAckManager = AaAvAckManager(logger) { channel },
            nightModeSender = NightModeSender(
                logger = logger,
                getChannel = { null },
                nightMode = { false },
            ),
            mediaExecutor = RecordingExecutor(),
            audioExecutor = audioExecutor,
            isPhoneMediaAudio = { false },
            onVideoFrame = {},
            hasVideoThisConnection = { false },
            onVideoFocusExit = {},
        ),
    )

    private fun codecConfigMessage(): AaTlsChannel.Message {
        // payload is the 2-byte big-endian message id followed by the body
        // (see AaFraming.controlMessageId).
        val payload = byteArrayOf(
            0, AaFraming.MSG_MEDIA_CODEC_CONFIG.toByte(),
            0x12, 0x10, // minimal AAC-LC csd-0; never decoded here
        )
        return AaTlsChannel.Message(
            channelId = AaServiceDiscovery.CHANNEL_MEDIA_SINK_MEDIA_AUDIO,
            messageType = AaFraming.MESSAGE_SPECIFIC,
            payload = payload,
            frames = 1,
        )
    }

    @Test
    fun `codec config after stopAudio queues no audio work`() {
        val handler = newHandler()
        // Get a player in place first, so the codec config below exercises the
        // recreate path the review flagged (instead of a clean slate).
        handler.handleMessage(mock(AaTlsChannel::class.java), codecConfigMessage())
        handler.stopAudio()
        val tasksAfterStop = audioExecutor.tasks.size

        handler.handleMessage(mock(AaTlsChannel::class.java), codecConfigMessage())

        assertEquals(
            "codec config while muted must not touch audio",
            tasksAfterStop,
            audioExecutor.tasks.size,
        )
    }

    @Test
    fun `codec config after resumeAudio resumes audio`() {
        val handler = newHandler()
        handler.stopAudio()
        val tasksAfterStop = audioExecutor.tasks.size

        handler.resumeAudio()
        handler.handleMessage(mock(AaTlsChannel::class.java), codecConfigMessage())

        assertEquals(
            "codec config after resume must queue audio work again",
            tasksAfterStop + 1,
            audioExecutor.tasks.size,
        )
    }

    private class RecordingExecutor : Executor {
        val tasks = mutableListOf<Runnable>()

        override fun execute(command: Runnable) {
            tasks += command
        }
    }
}