/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.systemui.statusbar.systemstatusicons.ui.viewmodel

import androidx.annotation.DimenRes
import com.android.internal.statusbar.StatusBarIcon
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.lifecycle.Activatable
import com.android.systemui.res.R
import com.android.systemui.statusbar.pipeline.mobile.ui.viewmodel.MobileIconsState
import com.android.systemui.statusbar.pipeline.mobile.ui.viewmodel.StackedMobileIconViewModel
import com.android.systemui.statusbar.systemstatusicons.networktraffic.shared.model.NetworkTrafficModel
import kotlinx.coroutines.DisposableHandle

data class IconSpecs(@DimenRes val heightRes: Int = R.dimen.status_bar_composable_icon_height)

/** Common interface for all system status icon view models. */
sealed interface SystemStatusIconViewModel {
    /** The associated slot in the status bar that this icon should be displayed on. */
    val slotName: String

    /** Whether this icon should be visible in the status bar. */
    val visible: Boolean

    /** Specs for the icon, such as size and padding. */
    val iconSpecs: IconSpecs
        get() = IconSpecs()

    interface Default : SystemStatusIconViewModel {
        /**
         * [Icon] to be displayed on the right side of the status bar. This should be implemented as
         * a hydrated value by individual system status icon view models.
         */
        val icon: Icon?
    }

    /** Model for the wifi icon, which could also contain activity in/out indicators. */
    interface Wifi : SystemStatusIconViewModel {
        /**
         * [Icon] to be displayed on the right side of the status bar. This should be implemented as
         * a hydrated value.
         */
        val icon: Icon?
        /** True if we should always reserve space for the activity in/out indicators. */
        val isActivityContainerVisible: Boolean
        /** True if the activity in arrow should be visible. */
        val isActivityInVisible: Boolean
        /** True if the activity out arrow should be visible. */
        val isActivityOutVisible: Boolean
    }

    interface MobileIcons : SystemStatusIconViewModel, Activatable {
        val mobileIcons: MobileIconsState
        val stackedMobileIconViewModel: StackedMobileIconViewModel
    }

    /** The RisingOS network traffic monitor. */
    interface NetworkTraffic : SystemStatusIconViewModel {
        /**
         * The traffic to show, or null if there is none to show at the moment. This should be
         * implemented as a hydrated value.
         */
        val traffic: NetworkTrafficModel?

        /**
         * Adds a status bar that shows the traffic, until the returned handle is disposed. The
         * traffic is only sampled while [isShown] is true for one of them.
         */
        fun addHost(isShown: () -> Boolean): DisposableHandle
    }

    /** Used for icons that come from an external process. */
    interface External : SystemStatusIconViewModel {
        val statusBarIcon: StatusBarIcon
    }
}
