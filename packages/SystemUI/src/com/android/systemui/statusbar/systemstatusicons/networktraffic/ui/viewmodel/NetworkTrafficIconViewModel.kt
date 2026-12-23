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
import com.android.systemui.statusbar.NetworkTrafficMonitor
import com.android.systemui.statusbar.systemstatusicons.SystemStatusIconsInCompose
import com.android.systemui.statusbar.systemstatusicons.networktraffic.shared.model.NetworkTrafficModel
import com.android.systemui.statusbar.systemstatusicons.ui.viewmodel.SystemStatusIconViewModel
import com.android.systemui.tuner.TunerService
import com.android.systemui.utils.coroutines.flow.conflatedCallbackFlow
import java.util.concurrent.CopyOnWriteArraySet
import javax.inject.Inject
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/**
 * View model for the network traffic monitor in the status bar. It is visible while the user has
 * the monitor enabled, even without [traffic] to show, as the traffic is only sampled for the status
 * bars that [addHost] tells about.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@SysUISingleton
class NetworkTrafficIconViewModel
@Inject
constructor(
    @Application private val context: Context,
    private val tunerService: TunerService,
) : SystemStatusIconViewModel.NetworkTraffic, HydratedActivatable() {

    init {
        /* check if */ SystemStatusIconsInCompose.isUnexpectedlyInLegacyMode()
    }

    override val slotName =
        context.getString(com.android.internal.R.string.status_bar_network_traffic)

    private val hosts = CopyOnWriteArraySet<() -> Boolean>()

    private val isEnabled: Flow<Boolean> =
        conflatedCallbackFlow<Boolean> {
                val tunable =
                    TunerService.Tunable { _, value ->
                        trySend(TunerService.parseIntegerSwitch(value, false))
                    }
                tunerService.addTunable(tunable, NETWORK_TRAFFIC_ENABLED)
                awaitClose { tunerService.removeTunable(tunable) }
            }
            .distinctUntilChanged()

    override val visible: Boolean by
        isEnabled.hydratedStateOf(traceName = null, initialValue = false)

    override val traffic: NetworkTrafficModel? by
        isEnabled
            .flatMapLatest { enabled -> if (enabled) monitoredTraffic() else flowOf(null) }
            .hydratedStateOf(traceName = null, initialValue = null)

    override fun addHost(isShown: () -> Boolean): DisposableHandle {
        hosts.add(isShown)
        return DisposableHandle { hosts.remove(isShown) }
    }

    /** The traffic of the monitor, which runs while this is collected. */
    private fun monitoredTraffic(): Flow<NetworkTrafficModel?> = conflatedCallbackFlow {
        val monitor = NetworkTrafficMonitor.get(context)
        val listener =
            object : NetworkTrafficMonitor.Listener {
                override fun onTrafficStateChanged() {
                    trySend(monitor.toModel())
                }

                override fun canShowTraffic(): Boolean = hosts.any { isShown -> isShown() }
            }
        monitor.addListener(listener)
        awaitClose { monitor.removeListener(listener) }
    }

    private fun NetworkTrafficMonitor.toModel(): NetworkTrafficModel? =
        if (isShown) {
            NetworkTrafficModel(
                speed = speed,
                unit = unit,
                arrowsRes = drawableRes.takeUnless { areArrowsHidden() },
            )
        } else {
            null
        }

    private companion object {
        const val NETWORK_TRAFFIC_ENABLED = "system:" + Settings.System.NETWORK_TRAFFIC_ENABLED
    }
}
