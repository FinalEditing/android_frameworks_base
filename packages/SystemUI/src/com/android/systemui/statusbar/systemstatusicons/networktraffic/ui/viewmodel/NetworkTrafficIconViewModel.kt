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

package com.android.systemui.statusbar.systemstatusicons.networktraffic.ui.viewmodel

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.getValue
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.lifecycle.HydratedActivatable
import com.android.systemui.statusbar.systemstatusicons.SystemStatusIconsInCompose
import com.android.systemui.statusbar.systemstatusicons.ui.viewmodel.SystemStatusIconViewModel
import com.android.systemui.tuner.TunerService
import com.android.systemui.utils.coroutines.flow.conflatedCallbackFlow
import javax.inject.Inject
import kotlinx.coroutines.channels.awaitClose

/**
 * View model for the network traffic monitor in the status bar. It only follows the user setting;
 * the view itself hides while there is no traffic to show.
 */
@SysUISingleton
class NetworkTrafficIconViewModel
@Inject
constructor(@Application context: Context, private val tunerService: TunerService) :
    SystemStatusIconViewModel.NetworkTraffic, HydratedActivatable() {

    init {
        /* check if */ SystemStatusIconsInCompose.isUnexpectedlyInLegacyMode()
    }

    override val slotName =
        context.getString(com.android.internal.R.string.status_bar_network_traffic)

    override val visible: Boolean by
        conflatedCallbackFlow<Boolean> {
                val tunable =
                    TunerService.Tunable { _, value ->
                        trySend(TunerService.parseIntegerSwitch(value, false))
                    }
                tunerService.addTunable(tunable, NETWORK_TRAFFIC_ENABLED)
                awaitClose { tunerService.removeTunable(tunable) }
            }
            .hydratedStateOf(traceName = null, initialValue = false)

    private companion object {
        const val NETWORK_TRAFFIC_ENABLED = "system:" + Settings.System.NETWORK_TRAFFIC_ENABLED
    }
}
