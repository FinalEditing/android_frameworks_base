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

package com.android.systemui.statusbar.pipeline.mobile.ui.viewmodel

import android.content.Context
import androidx.compose.runtime.getValue
import com.android.systemui.activateIn
import com.android.systemui.kairos.KairosNetwork
import com.android.systemui.kairos.State as KairosState
import com.android.systemui.kairos.combine
import com.android.systemui.kairos.flatMap
import com.android.systemui.kairos.map
import com.android.systemui.kairos.stateOf
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.kairos.util.nameTag
import com.android.systemui.lifecycle.ExclusiveActivatable
import com.android.systemui.shade.ShadeDisplayAware
import com.android.systemui.statusbar.connectivity.ui.MobileContextProvider
import com.android.systemui.statusbar.pipeline.mobile.domain.model.SignalIconModel
import com.android.systemui.statusbar.pipeline.mobile.ui.SignalIconLoader
import com.android.systemui.statusbar.pipeline.mobile.ui.model.DualSim
import com.android.systemui.statusbar.pipeline.mobile.ui.model.NetworkType
import com.android.systemui.statusbar.pipeline.mobile.ui.model.tryParseDualSim
import com.android.systemui.util.composable.kairos.hydratedComposeStateOf
import com.android.systemui.util.lifecycle.kairos.kairosBuilder
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject

class StackedMobileIconViewModelKairos
@AssistedInject
constructor(
    mobileIcons: MobileIconsViewModelKairos,
    @ShadeDisplayAware private val context: Context,
    private val mobileContextProvider: MobileContextProvider,
    private val kairosNetwork: KairosNetwork,
) : StackedMobileIconViewModel, ExclusiveActivatable() {

    private val builder = kairosBuilder("StackedMobileIconViewModelKairos")

    private val signalIconLoader = SignalIconLoader.getInstance(context)

    private val reloadVersionState: KairosState<Int> =
        builder.buildState {
            signalIconLoader.reloadVersion.toState(
                nameTag("StackedMobileIconViewModelKairos.reloadVersion")
            )
        }

    private val isStackable: Boolean by
        builder.hydratedComposeStateOf(
            "StackedMobileIconViewModelKairos.isStackable",
            mobileIcons.isStackable,
            initialValue = false,
        )

    private val iconList: KairosState<List<MobileIconViewModelKairos>> =
        combine(
            mobileIcons.icons,
            mobileIcons.activeSubscriptionId,
            mobileIcons.defaultSubscriptionId,
        ) { iconsBySubId, activeSubId, defaultSubId ->
            val primarySubId = when {
                activeSubId != null && activeSubId in iconsBySubId -> activeSubId
                defaultSubId != null && defaultSubId in iconsBySubId -> defaultSubId
                else -> null
            }
            buildList {
                primarySubId?.let { iconsBySubId[it]?.let { add(it) } }
                addAll(iconsBySubId.values.asSequence().filter { it.subscriptionId != primarySubId })
            }
        }

    override val overlayVersion: Int by
        builder.hydratedComposeStateOf(
            "StackedMobileIconViewModelKairos.overlayVersion",
            reloadVersionState,
            initialValue = signalIconLoader.reloadVersion.value,
        )

    override val useCustomOverlays: Boolean by
        builder.hydratedComposeStateOf(
            "StackedMobileIconViewModelKairos.useCustomOverlays",
            reloadVersionState.map { signalIconLoader.hasOverlayIcons() },
            initialValue = signalIconLoader.hasOverlayIcons(),
        )

    override val useStackedThemedOverlays: Boolean by
        builder.hydratedComposeStateOf(
            "StackedMobileIconViewModelKairos.useStackedThemedOverlays",
            reloadVersionState.map { signalIconLoader.useStackedThemedOverlays },
            initialValue = signalIconLoader.useStackedThemedOverlays,
        )

    override val dotShapeStyle: SignalIconLoader.DotShapeStyle by
        builder.hydratedComposeStateOf(
            "StackedMobileIconViewModelKairos.dotShapeStyle",
            reloadVersionState.map { signalIconLoader.dotShapeStyle },
            initialValue = signalIconLoader.dotShapeStyle,
        )

    override val dualSim: DualSim? by
        builder.hydratedComposeStateOf(
            "StackedMobileIconViewModelKairos.dualSim",
            iconList.flatMap { icons ->
                icons
                    .map { vm -> vm.icon.map { vm.subscriptionId to it } } // Map subId to icon
                    .combine { signalIcons -> tryParseDualSim(signalIcons) }
            },
            initialValue = null,
        )

    override val contentDescription: String? by
        builder.hydratedComposeStateOf(
            "StackedMobileIconViewModelKairos.contentDescription",
            iconList.flatMap { icons ->
                if (icons.size != 2) {
                    return@flatMap stateOf(null)
                }
                val primaryComponents =
                    icons.firstOrNull()?.contentDescriptionComponents ?: stateOf(null)
                val secondaryComponents =
                    icons.getOrNull(1)?.contentDescriptionComponents ?: stateOf(null)
                combine(primaryComponents, secondaryComponents) { comp1, comp2 ->
                    val str1 =
                        comp1
                            ?.toMobileContentDescriptionForStackedIcons()
                            ?.loadContentDescription(context)
                    val str2 =
                        comp2
                            ?.toMobileContentDescriptionForStackedIcons()
                            ?.loadContentDescription(context)

                    if (str1 != null && str2 != null) {
                        "$str1. $str2"
                    } else {
                        null
                    }
                }
            },
            initialValue = null,
        )

    override val networkTypeIcon: NetworkType? by
        builder.hydratedComposeStateOf(
            "StackedMobileIconViewModelKairos.networkTypeIcon",
            iconList.flatMap { icons -> icons.firstOrNull()?.networkTypeIcon ?: stateOf(null) },
            initialValue = null,
        )

    override val activityInVisible: Boolean by
        builder.hydratedComposeStateOf(
            name = "activityInVisible",
            source =
                iconList.flatMap { icons ->
                    icons.firstOrNull()?.activityInVisible ?: stateOf(false)
                },
            initialValue = false,
        )

    override val activityOutVisible: Boolean by
        builder.hydratedComposeStateOf(
            name = "activityOutVisible",
            source =
                iconList.flatMap { icons ->
                    icons.firstOrNull()?.activityOutVisible ?: stateOf(false)
                },
            initialValue = false,
        )

    override val activityContainerVisible: Boolean by
        builder.hydratedComposeStateOf(
            name = "activityContainerVisible",
            source =
                iconList.flatMap { icons ->
                    icons.firstOrNull()?.activityContainerVisible ?: stateOf(false)
                },
            initialValue = false,
        )

    override val mobileContext: Context? by
        builder.hydratedComposeStateOf(
            "StackedMobileIconViewModelKairos.mobileContext",
            iconList.map { icons ->
                icons.firstOrNull()?.let {
                    mobileContextProvider.getMobileContextForSub(it.subscriptionId, context)
                }
            },
            initialValue = null,
        )

    private val roaming: Boolean by
        builder.hydratedComposeStateOf(
            name = "roaming",
            source = iconList.flatMap { icons -> icons.firstOrNull()?.roaming ?: stateOf(false) },
            initialValue = false,
        )

    override val isRoamingVisible: Boolean by
        builder.hydratedComposeStateOf(
            name = "isRoamingVisible",
            source = iconList.flatMap { icons ->
                icons.firstOrNull()?.isRoamingVisible ?: stateOf(false)
            },
            initialValue = false,
        )

    override val isIconVisible: Boolean
        get() = isStackable && dualSim != null

    override val primaryIcon: SignalIconModel.CellularTypeIconModel? by
        builder.hydratedComposeStateOf(
            "StackedMobileIconViewModelKairos.primaryIcon",
            iconList.flatMap { icons ->
                icons.firstOrNull()?.icon?.map {
                    it as? SignalIconModel.CellularTypeIconModel
                } ?: stateOf(null)
            },
            initialValue = null,
        )

    override val secondaryIcon: SignalIconModel.CellularTypeIconModel? by
        builder.hydratedComposeStateOf(
            "StackedMobileIconViewModelKairos.secondaryIcon",
            iconList.flatMap { icons ->
                icons.getOrNull(1)?.icon?.map {
                    it as? SignalIconModel.CellularTypeIconModel
                } ?: stateOf(null)
            },
            initialValue = null,
        )

    override val primarySubId: Int? by
        builder.hydratedComposeStateOf(
            "StackedMobileIconViewModelKairos.primarySubId",
            iconList.map { it.firstOrNull()?.subscriptionId },
            initialValue = null,
        )

    override val secondarySubId: Int? by
        builder.hydratedComposeStateOf(
            "StackedMobileIconViewModelKairos.secondarySubId",
            iconList.map { it.getOrNull(1)?.subscriptionId },
            initialValue = null,
        )

    override val primaryNetworkTypeIcon: NetworkType? by
        builder.hydratedComposeStateOf(
            "StackedMobileIconViewModelKairos.primaryNetworkTypeIcon",
            iconList.flatMap { icons -> icons.firstOrNull()?.networkTypeIcon ?: stateOf(null) },
            initialValue = null,
        )

    override val secondaryNetworkTypeIcon: NetworkType? by
        builder.hydratedComposeStateOf(
            "StackedMobileIconViewModelKairos.secondaryNetworkTypeIcon",
            iconList.flatMap { icons -> icons.getOrNull(1)?.networkTypeIcon ?: stateOf(null) },
            initialValue = null,
        )

    override val primaryRoaming: Boolean by
        builder.hydratedComposeStateOf(
            "StackedMobileIconViewModelKairos.primaryRoaming",
            iconList.flatMap { icons -> icons.firstOrNull()?.roaming ?: stateOf(false) },
            initialValue = false,
        )

    override val secondaryRoaming: Boolean by
        builder.hydratedComposeStateOf(
            "StackedMobileIconViewModelKairos.secondaryRoaming",
            iconList.flatMap { icons -> icons.getOrNull(1)?.roaming ?: stateOf(false) },
            initialValue = false,
        )

    override suspend fun onActivated() {
        builder.activateIn(kairosNetwork)
    }

    @AssistedFactory
    fun interface Factory : StackedMobileIconViewModel.Factory {
        override fun create(): StackedMobileIconViewModelKairos
    }
}
