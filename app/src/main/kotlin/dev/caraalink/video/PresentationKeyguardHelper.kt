package dev.caraalink.video

import android.app.Presentation
import android.view.WindowManager

/**
 * Keeps the [Presentation] visible when the phone locks so the car screen is not
 * covered by the keyguard.
 *
 * Uses [FLAG_SHOW_WHEN_LOCKED] plus [FLAG_DISMISS_KEYGUARD] for the owner-approved
 * experiment described below. [FLAG_SHOW_WHEN_LOCKED] alone was not enough on the
 * test Xiaomi/Android 14 ROM: with build 8073319e the car feed showed the phone
 * lock screen for widget/QS/background launches and returned to Android Auto when
 * the phone was unlocked. [FLAG_DISMISS_KEYGUARD] forces the presentation above
 * the keyguard.
 *
 * Trade-off accepted for this experiment: [FLAG_DISMISS_KEYGUARD] can dismiss and
 * possibly unlock the phone from the car-side window. If unlocking the phone is
 * unacceptable, revert this function and revisit the approach; do not ship the
 * flag without an explicit owner decision.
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
        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
    )
}
