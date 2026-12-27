package dev.caraalink.aa

/**
 * Owns the "observe a live AA session" receive loop that used to live inside
 * [AaSessionProbe.observeSession]: periodic pings, message dispatch, and the
 * keep-going predicate. Extracted so [AaSessionProbe] stays focused on
 * connection setup/teardown and the loop can be reasoned about on its own.
 *
 * All state is read through the supplied lambdas so this class holds no
 * mutable connection state of its own.
 */
class AaSessionObserver(deps: Deps) {
    private val running: () -> Boolean = deps.running
    private val draining: () -> Boolean = deps.draining
    private val everEstablished: () -> Boolean = deps.everEstablished
    private val maxMessages: Int = deps.maxMessages
    private val pingIntervalMs: Long = deps.pingIntervalMs
    private val touchSender: AaTouchSender = deps.touchSender
    private val nightModeSender: NightModeSender = deps.nightModeSender
    private val onChannelMessage: (AaTlsChannel, AaTlsChannel.Message) -> Unit = deps.onChannelMessage
    private val onControlMessage: (AaTlsChannel, AaTlsChannel.Message) -> Unit = deps.onControlMessage
    private val onMessageReceived: () -> Unit = deps.onMessageReceived

    /** Dependencies for [AaSessionObserver], grouped to keep the constructor readable. */
    data class Deps(
        val running: () -> Boolean,
        val draining: () -> Boolean,
        val everEstablished: () -> Boolean,
        val maxMessages: Int,
        val pingIntervalMs: Long,
        val touchSender: AaTouchSender,
        val nightModeSender: NightModeSender,
        val onChannelMessage: (AaTlsChannel, AaTlsChannel.Message) -> Unit,
        val onControlMessage: (AaTlsChannel, AaTlsChannel.Message) -> Unit,
        val onMessageReceived: () -> Unit,
    )

    /**
     * Runs the receive loop until [running] is false (and not draining) or,
     * before the first successful session, [maxMessages] is reached.
     * Returns true when the loop exits normally.
     */
    fun observe(channel: AaTlsChannel): Boolean {
        var index = 0
        var lastPingSentAt = System.currentTimeMillis()
        val keepGoing: () -> Boolean = {
            (running() || draining()) && (everEstablished() || index < maxMessages)
        }
        while (keepGoing()) {
            index++
            if (System.currentTimeMillis() - lastPingSentAt > pingIntervalMs) {
                lastPingSentAt = System.currentTimeMillis()
                touchSender.sendPing(channel)
                nightModeSender.sendIfChanged()
            }
            val message = channel.receiveMessage()
            onMessageReceived()
            if (message.channelId != AaFraming.CHANNEL_CONTROL) {
                onChannelMessage(channel, message)
                continue
            }
            onControlMessage(channel, message)
        }
        return true
    }
}
