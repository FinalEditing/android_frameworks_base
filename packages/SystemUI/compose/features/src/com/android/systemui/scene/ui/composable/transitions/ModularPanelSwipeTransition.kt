/*
 * Copyright (C) 2026 RisingOS Revived Android Project
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.scene.ui.composable.transitions

import androidx.compose.animation.core.tween
import com.android.compose.animation.scene.Edge
import com.android.compose.animation.scene.TransitionBuilder
import com.android.systemui.notifications.ui.composable.Notifications
import com.android.systemui.shade.ui.composable.ShadeHeader

/**
 * The sideways swipe between the notifications and QS panels of the Modular split. The QS content
 * and the notification list move by themselves, see RisingSceneQsHost.
 */
fun TransitionBuilder.modularPanelSwipeTransition() {
    spec = tween(durationMillis = 300)

    translate(Notifications.Elements.NotificationScrim, Edge.Left)
    fade(Notifications.Elements.EmptyShadeContent)

    fractionRange(end = .5f) {
        fade(ShadeHeader.Elements.CollapsedContentStart)
        fade(ShadeHeader.Elements.CollapsedContentEnd)
    }
    fractionRange(start = .5f) {
        fade(ShadeHeader.Elements.ExpandedContent)
        fade(ShadeHeader.Elements.ShadeCarrierGroup)
    }
}
