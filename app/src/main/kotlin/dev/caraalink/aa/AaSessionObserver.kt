package dev.caraalink.aa

/**
 * Owns the "observe a live AA session" receive loop that used to live inside
 * AaSessionProbe: periodic pings, message dispatch, and the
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
    fun observe(channel: AaTlsChannel) {
        // Confirmed from mrmees/open-android-auto's own protocol docs
        // (docs/interactions/05-session-maintenance-teardown.md,
        // GPL-3.0 -- paraphrased field layout only): "Either side may
        // initiate a ping", with sample head-unit code sending periodic
        // PingRequests proactively, not just replying to the phone's
        // own. We previously only ever replied -- never initiated.
        // Plausible, doc-supported explanation for the long-standing,
        // never-fully-explained ~30s periodic AA disconnect: gearhead
        // may expect to hear from the head unit periodically to confirm
        // it's alive, same as the sample code's own timeout-detection
        // pattern implies. Not confirmed to be the actual cause -- worth
        // specifically watching whether that disconnect cadence changes on
        // the next live test.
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
    }
}
