package dev.caraalink.video

import android.app.Presentation
import android.view.WindowManager

/**
 * Keeps the [Presentation] visible when the phone locks so the car screen is not
 * covered by the keyguard.
 *
 * Uses [FLAG_SHOW_WHEN_LOCKED] only: it draws the window above the keyguard
 * without dismissing the keyguard itself. [FLAG_DISMISS_KEYGUARD] is
 * intentionally not used: it can dismiss/unlock the phone from the car-side
 * window, which is a behaviour change on top of PR #92's intent for a device
 * that sits in a car.
 *
 * The actual lock-screen regression is handled before this window: while the
 * phone is actually locked the app freezes the decoded AA feed (see
 * [dev.caraalink.link.AaSessionController.onPhoneScreenOff],
 * [onPhoneScreenOn] and [onUserPresent]) so the head unit keeps the last AA
 * frame instead of receiving the phone's lock screen.
 * That freeze/resume path, not this window flag, is what keeps AA/status on
 * the car while the phone is locked.
 *
 * FLAG_SHOW_WHEN_LOCKED is deprecated since API 27 but still honoured for
 * windows, so a note here is enough instead of an opt-in annotation.
 *
 * Trade-off accepted: a PUBLIC virtual display (see [CarDisplay.VIRTUAL_DISPLAY_FLAGS])
 * can be used by other apps for their own presentations. This is required so the
 * foreground-service-owned display can show its Presentation without a focused
 * Activity task.
 */
fun Presentation.showAboveKeyguard() {
    window?.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
}
