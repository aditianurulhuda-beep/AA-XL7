package dev.caraalink.video

import android.app.Presentation
import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import android.view.WindowManager
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.settings.VideoConstants
import android.view.MotionEvent
import android.view.Surface

/**
 * Owns what the car sees. One presentation virtual display renders into
 * the encoder's surface and shows Android Auto or a status screen. It is
 * public so its Presentation can show while the app is in the background
 * (e.g. after a widget-only connect).
 *
 * Lock-screen suppression is handled per-presentation via
 * [showAboveKeyguard] in AaCarPresentation and CarStatusPresentation, so the
 * car keeps showing Android Auto / the status screen even when the phone locks
 * (PR #92 rationale). The feed itself is frozen while the phone is actually
 * locked (see [dev.caraalink.link.AaSessionController.onPhoneScreenOff]) so the
 * lock screen never reaches the encoder either.
 *
 * Widget-only connect works through dev.caraalink.widget.WidgetStarterActivity:
 * the widget tap is routed through a short-lived Activity so the Android 12+
 * foreground-service start is allowed, then the service shows its Presentation
 * on this display. The Activity does not need to stay alive, so the phone is
 * not blocked.
 * All work happens on the main thread.
 * See PR #89 and PR #92.
 */
class CarDisplay(
    private val context: Context,
    private val onOpenAa: () -> Unit,
) {
    enum class Mode { STATUS, AA }

    private val main = Handler(Looper.getMainLooper())
    private val logger = DiagnosticLogger(context, "car-display")
    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: Presentation? = null
    @Volatile var mode = Mode.STATUS
        private set
    /** Last status screen shown; stays put while Android Auto is on screen. */
    @Volatile var screen = CarScreen.STARTING
        private set
    private var touchDownAt = 0L

    /** Point the car display at a (new) encoder surface of [w]x[h]. */
    fun attach(surface: Surface, w: Int, h: Int) = main.post {
        val dpi = (minOf(w, h) / VideoConstants.BASE_WIDTH * VideoConstants.REFERENCE_DPI)
            .toInt().coerceIn(VideoConstants.DPI_MIN, VideoConstants.DPI_MAX)
        val existing = virtualDisplay
        if (existing == null) {
            val dm = context.getSystemService(DisplayManager::class.java)
            virtualDisplay = dm.createVirtualDisplay(
                "CarAALink",
                w,
                h,
                dpi,
                surface,
                VIRTUAL_DISPLAY_FLAGS,
            )
            if (virtualDisplay == null) logger.log("createVirtualDisplay returned null -- the car gets no picture")
        } else {
            existing.resize(w, h, dpi)
            existing.surface = surface
        }
        showCurrent()
    }

    fun showStatus(screen: CarScreen) = main.post {
        this.screen = screen
        mode = Mode.STATUS
        showCurrent()
    }

    /**
     * Shows a live Android Auto session at [videoWidth]x[videoHeight] (the
     * resolution actually negotiated with the phone -- see
     * AaServiceDiscovery.configFromSettings()). [onSurface]/[onTouch] wire
     * the decoder and touch forwarding; the caller (CarSession) owns the
     * actual AaSessionProbe/AaVideoDecoder/AaAudioPlayer.
     */
    fun showAa(
        videoSize: Pair<Int, Int>,
        margin: Pair<Int, Int> = 0 to 0,
        onSurface: (Surface?) -> Unit,
        onTouch: (pointers: List<Triple<Int, Int, Int>>, actionIndex: Int, action: Int) -> Unit,
    ) = main.post {
        aaVideoSize = videoSize
        aaMargin = margin
        aaOnSurface = onSurface
        aaOnTouch = onTouch
        mode = Mode.AA
        showCurrent()
    }

    private var aaVideoSize: Pair<Int, Int>? = null
    private var aaMargin: Pair<Int, Int> = 0 to 0
    private var aaOnSurface: ((Surface?) -> Unit)? = null
    private var aaOnTouch: ((pointers: List<Triple<Int, Int, Int>>, actionIndex: Int, action: Int) -> Unit)? = null

    private fun showCurrent() {
        val display = virtualDisplay?.display ?: return
        presentation?.dismiss()
        presentation = try {
            when {
                mode == Mode.AA && aaVideoSize != null -> aaPresentation(display)
                else -> {
                    mode = Mode.STATUS
                    CarStatusPresentation(context, display, screen, onOpenAa)
                }
            }?.also { it.show() }
        } catch (e: WindowManager.InvalidDisplayException) {
            logger.log("presentation failed: $e")
            null
        }
    }

    private fun aaPresentation(display: Display): Presentation? {
        val (w, h) = aaVideoSize ?: return null
        val (wm, hm) = aaMargin
        return AaCarPresentation(
            context, display,
            videoSize = w to h,
            margin = wm to hm,
            callbacks = AaCarPresentation.Callbacks(
                onSurface = { s -> aaOnSurface?.invoke(s) },
                onTouch = { pointers, actionIndex, action -> aaOnTouch?.invoke(pointers, actionIndex, action) },
            ),
        )
    }

    /** Car touch in car-display pixels, delivered to whatever is on screen. */
    fun touch(action: Int, x: Float, y: Float) = main.post {
        val view = presentation?.window?.decorView ?: return@post
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) touchDownAt = now
        val ev = MotionEvent.obtain(touchDownAt, now, action, x, y, 0)
        view.dispatchTouchEvent(ev)
        ev.recycle()
    }

    /** Draws the current screen again, so a still picture still gives the encoder a fresh frame. */
    fun redraw() = main.post { presentation?.window?.decorView?.invalidate() }

    fun release() = main.post {
        presentation?.dismiss()
        presentation = null
        virtualDisplay?.release()
        virtualDisplay = null
    }

    internal companion object {
        /**
         * Presentation display with the PUBLIC flag so the Presentation can be
         * shown even while the app is in the background and no Activity task is
         * focused (e.g. widget-only connect, foreground-service-owned virtual
         * display). Without PUBLIC the display is private and KeyguardDisplayManager
         * refuses to show it unless the app's task is focused -- which left the
         * car screen black for widget-only connect and for AA video.
         *
         * Lock-screen suppression is handled per-presentation via
         * [showAboveKeyguard] in AaCarPresentation and CarStatusPresentation
         * (see PR #92 rationale).
         */
        const val VIRTUAL_DISPLAY_FLAGS: Int =
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or
                DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
    }
}
