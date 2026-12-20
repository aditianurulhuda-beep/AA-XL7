package dev.caraalink.video

import android.app.Presentation
import android.view.WindowManager

/**
 * Keeps the [Presentation] visible when the phone locks so the car screen is not
 * covered by the keyguard (PR #92 rationale).
 *
 * Uses [FLAG_SHOW_WHEN_LOCKED] only: it draws the window above the keyguard
 * without dismissing the keyguard itself. [FLAG_DISMISS_KEYGUARD] is
 * intentionally not used because it can unlock the phone from the car-side
 * window, which is a behaviour change on top of PR #92's intent for a device
 * that sits in a car.
 *
 * Both flags are deprecated since API 27 but still honoured for windows, so a
 * note here is enough instead of an opt-in annotation.
 *
 * Trade-off accepted: a PUBLIC virtual display (see [CarDisplay.VIRTUAL_DISPLAY_FLAGS])
 * can be used by other apps for their own presentations. This is required so the
 * foreground-service-owned display can show its Presentation without a focused
 * Activity task.
 */
fun Presentation.showAboveKeyguard() {
    window?.addFlags(
        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
    )
}
