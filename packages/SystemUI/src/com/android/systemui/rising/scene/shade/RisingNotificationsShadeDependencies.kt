/*
 * Copyright (C) 2026 RisingOS Revived Android Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.rising.scene.shade

import android.view.View
import com.android.internal.jank.InteractionJankMonitor
import com.android.systemui.rising.scene.qs.RisingQsStyle
import com.android.systemui.statusbar.notification.NotificationActivityStarter
import com.android.systemui.statusbar.notification.NotificationActivityStarter.SettingsIntent
import com.android.systemui.statusbar.notification.domain.interactor.ActiveNotificationsInteractor
import com.android.systemui.statusbar.notification.stack.NotificationStackScrollLayout
import com.android.systemui.statusbar.notification.stack.ui.view.NotificationScrollView
import dagger.Lazy
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/**
 * What the OneUI notification panel of Dual Shade needs: its "Notification settings" and "Clear"
 * buttons.
 */
class RisingNotificationsShadeDependencies
@Inject
constructor(
    private val notificationActivityStarter: Lazy<NotificationActivityStarter>,
    activeNotificationsInteractor: ActiveNotificationsInteractor,
) {
    val style: RisingQsStyle
        get() = RisingQsStyle.current

    /** Whether there is a notification that "Clear" removes. */
    val hasClearableNotifications: Flow<Boolean> =
        activeNotificationsInteractor.hasClearableNotifications

    fun openNotificationSettings(view: View) {
        notificationActivityStarter
            .get()
            .startSettingsIntent(
                view,
                SettingsIntent.forNotificationSettings(
                    cujType = InteractionJankMonitor.CUJ_SHADE_APP_LAUNCH_FROM_HISTORY_BUTTON
                ),
            )
    }

    /** Clears the notifications the same way as the "Clear all" button of the stack's footer. */
    fun clearAllNotifications(stackScrollView: NotificationScrollView) {
        (stackScrollView.asView() as? NotificationStackScrollLayout)
            ?.clearAllNotifications(/* hideSilentSection= */ true)
    }
}
