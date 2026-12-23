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

package com.android.systemui.statusbar.pipeline.shared.ui.viewmodel

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.UserHandle
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.Display
import com.android.systemui.globalactions.GlobalActionsComponent
import com.android.systemui.lifecycle.HydratedActivatable
import com.android.systemui.statusbar.phone.SystemIconsPopupController
import com.android.systemui.tuner.TunerService
import dagger.Lazy
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject

/**
 * View model for the RisingOS system icons popup, which opens with a long press on the system icons
 * of the status bar, or at the bottom of the screen with the gesture of the window manager.
 */
class SystemIconsPopupViewModel
@AssistedInject
constructor(
    private val tunerService: TunerService,
    globalActionsComponent: Lazy<GlobalActionsComponent>,
    @Assisted private val context: Context,
) : HydratedActivatable() {

    /** Whether a long press on the system icons opens the popup. */
    var isEnabled = false
        private set

    private val popup =
        SystemIconsPopupController(
            context = context,
            onShowPowerMenu = { globalActionsComponent.get().handleShowGlobalActionsMenu() },
        )
    private val vibrator = context.getSystemService(Vibrator::class.java)

    /** The bottom of the status bar on the screen, in pixels. The popup opens below it. */
    private var statusBarBottom = 0

    private val tunable =
        TunerService.Tunable { _, value ->
            isEnabled = TunerService.parseIntegerSwitch(value, false)
            if (!isEnabled) popup.hidePopup()
        }

    private val gestureReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != ACTION_SHOW_POPUP) return
                popup.showPopup(
                    anchorBottom = statusBarBottom,
                    atBottom = intent.getBooleanExtra(EXTRA_AT_BOTTOM, true),
                )
            }
        }

    /**
     * The status bars of other displays have a window context that can't add the popup, and the
     * gesture of the window manager has to open it only once.
     */
    private val isSupported = context.displayId == Display.DEFAULT_DISPLAY

    override suspend fun onActivated() {
        if (!isSupported) return
        tunerService.addTunable(tunable, POPUP_ENABLED)
        // The window manager sends it to the current user, who may not be the one of SystemUI.
        context.registerReceiverAsUser(
            gestureReceiver,
            UserHandle.ALL,
            IntentFilter(ACTION_SHOW_POPUP),
            /* broadcastPermission= */ null,
            /* scheduler= */ null,
            Context.RECEIVER_NOT_EXPORTED,
        )
    }

    override suspend fun onDeactivated() {
        if (!isSupported) return
        tunerService.removeTunable(tunable)
        context.unregisterReceiver(gestureReceiver)
        popup.destroy()
    }

    /** Notifies that the status bar was placed, with its [bottom] on the screen in pixels. */
    fun onStatusBarPlaced(bottom: Int) {
        statusBarBottom = bottom
    }

    /** Notifies that the system icons were long pressed. */
    fun onSystemIconsLongPressed() {
        if (popup.isShowing) {
            popup.hidePopup()
        } else {
            vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
            popup.showPopup(anchorBottom = statusBarBottom)
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(context: Context): SystemIconsPopupViewModel
    }

    private companion object {
        const val POPUP_ENABLED = "system:" + Settings.System.STATUSBAR_SYSTEM_ICONS_POPUP_ENABLED
        const val ACTION_SHOW_POPUP = "com.android.systemui.action.SHOW_SYSTEM_ICONS_POPUP"
        const val EXTRA_AT_BOTTOM = "at_bottom"
    }
}
