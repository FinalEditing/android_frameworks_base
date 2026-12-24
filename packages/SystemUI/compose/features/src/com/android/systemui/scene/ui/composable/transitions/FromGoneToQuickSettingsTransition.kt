package com.android.systemui.scene.ui.composable.transitions

import com.android.compose.animation.Easings
import com.android.compose.animation.scene.TransitionBuilder
import com.android.systemui.notifications.ui.composable.Notifications
import com.android.systemui.qs.flags.MistQsMode

fun TransitionBuilder.goneToQuickSettingsTransition(durationScale: Double = 1.0) {
    toQuickSettingsSceneTransition(
        durationScale = durationScale,
        // RisingOS: like in the legacy shade, the Modular style opens Quick Settings directly.
        areNotificationsPassingBy = !MistQsMode.isEnabled,
    )

    // In transitions from scenes that already contain notifications (e.g. Lockscreen -> QS or
    // Shade -> QS), StackPlaceholder is present in both scenes and animates smoothly.
    // However, in Gone -> QS, StackPlaceholder is not present in the Gone scene. We explicitly
    // fade it in here so it doesn't abruptly snap to visible when the transition starts.
    fractionRange(start = .1f, easing = Easings.Legacy) {
        fade(Notifications.Elements.StackPlaceholder)
    }
}
