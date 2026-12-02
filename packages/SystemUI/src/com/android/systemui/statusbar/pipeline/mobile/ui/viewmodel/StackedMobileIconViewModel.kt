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
import com.android.systemui.common.shared.model.ContentDescription
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.lifecycle.Activatable
import com.android.systemui.lifecycle.HydratedActivatable
import com.android.systemui.log.table.TableLogBuffer
import com.android.systemui.log.table.logDiffsForTable
import com.android.systemui.res.R
import com.android.systemui.shade.ShadeDisplayAware
import com.android.systemui.statusbar.connectivity.ui.MobileContextProvider
import com.android.systemui.statusbar.pipeline.dagger.StackedMobileIconTableLog
import com.android.systemui.statusbar.pipeline.mobile.StatusBarMobileIconKairos
import com.android.systemui.statusbar.pipeline.mobile.domain.model.SignalIconModel
import com.android.systemui.statusbar.pipeline.mobile.ui.SignalIconLoader
import com.android.systemui.statusbar.pipeline.mobile.ui.model.DualSim
import com.android.systemui.statusbar.pipeline.mobile.ui.model.logDualSimDiff
import com.android.systemui.statusbar.pipeline.mobile.ui.model.tryParseDualSim
import com.android.systemui.util.kotlin.pairwiseBy
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

interface StackedMobileIconViewModel : Activatable {
    val dualSim: DualSim?
    val contentDescription: String?
    val networkTypeIcon: Icon.Resource?
    val activityInVisible: Boolean
    val activityOutVisible: Boolean
    val activityContainerVisible: Boolean
    /** [Context] to use when loading the [networkTypeIcon] */
    val mobileContext: Context?
    val isRoamingVisible: Boolean
    val isIconVisible: Boolean
    /**
     * Slot-aware HD calling badge for both connections. Unlike the individual icons, the stacked
     * icon has no room to draw it inside the bars, so it is always a badge.
     */
    val hdCallingBadge: Icon.Resource?
        get() = null

    val useCustomOverlays: Boolean
    val useStackedThemedOverlays: Boolean
        get() = false
    val overlayVersion: Int
    val dotShapeStyle: SignalIconLoader.DotShapeStyle
    val primaryIcon: SignalIconModel.CellularTypeIconModel.Cellular?
    val secondaryIcon: SignalIconModel.CellularTypeIconModel.Cellular?
    val primarySubId: Int?
    val secondarySubId: Int?
    val primaryNetworkTypeIcon: Icon.Resource?
    val secondaryNetworkTypeIcon: Icon.Resource?
    val primaryRoaming: Boolean
    val secondaryRoaming: Boolean

    fun interface Factory {
        fun create(): StackedMobileIconViewModel
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class StackedMobileIconViewModelImpl
@AssistedInject
constructor(
    private val mobileIconsViewModel: MobileIconsViewModel,
    @StackedMobileIconTableLog private val tableLogger: TableLogBuffer,
    @ShadeDisplayAware private val context: Context,
    private val mobileContextProvider: MobileContextProvider,
) : HydratedActivatable(), StackedMobileIconViewModel {

    init {
        StatusBarMobileIconKairos.assertInLegacyMode()
    }

    private val signalIconLoader = SignalIconLoader.getInstance(context)

    private val effectivePrimarySubIdFlow: Flow<Int?> =
        combine(
            mobileIconsViewModel.mobileSubViewModels.map { vms -> vms.map { it.subscriptionId } },
            mobileIconsViewModel.activeMobileDataSubscriptionId,
            mobileIconsViewModel.defaultDataSubId,
        ) { subIds, activeSubId, defaultSubId ->
            when {
                activeSubId != null && activeSubId in subIds -> activeSubId
                defaultSubId != null && defaultSubId in subIds -> defaultSubId
                else -> null
            }
        }

    private val iconViewModelFlow: Flow<List<MobileIconViewModelCommon>> =
        combine(
            mobileIconsViewModel.mobileSubViewModels,
            effectivePrimarySubIdFlow,
        ) { viewModels, primarySubId ->
            // Sort to get the active (or default data) subscription first
            viewModels.sortedByDescending { it.subscriptionId == primarySubId }
        }

    private val _dualSim: Flow<DualSim?> =
        iconViewModelFlow.flatMapLatest { viewModels ->
            // Map subIds to icons
            combine(viewModels.map { vm -> vm.icon.map { vm.subscriptionId to it } }) { icons ->
                tryParseDualSim(icons.toList())
            }
        }

    private val _isIconVisible: Flow<Boolean> =
        combine(_dualSim, mobileIconsViewModel.isStackable) { dualSim, isStackable ->
            dualSim != null && isStackable
        }

    override val overlayVersion: Int by
        signalIconLoader.reloadVersion.hydratedStateOf(
            initialValue = signalIconLoader.reloadVersion.value
        )

    override val useCustomOverlays: Boolean by
        signalIconLoader.reloadVersion
            .map { signalIconLoader.hasOverlayIcons() }
            .hydratedStateOf(initialValue = signalIconLoader.hasOverlayIcons())

    override val useStackedThemedOverlays: Boolean by
        signalIconLoader.reloadVersion
            .map { signalIconLoader.useStackedThemedOverlays }
            .hydratedStateOf(initialValue = signalIconLoader.useStackedThemedOverlays)

    override val dotShapeStyle: SignalIconLoader.DotShapeStyle by
        signalIconLoader.reloadVersion
            .map { signalIconLoader.dotShapeStyle }
            .hydratedStateOf(initialValue = signalIconLoader.dotShapeStyle)

    override val dualSim: DualSim? by
        _dualSim
            .pairwiseBy(initialValue = null) { old: DualSim?, new: DualSim? ->
                // _dualSim is nullable, meaning logDiffsForTable can't be used here. Instead,
                // we do the comparison manually and return the new value
                logDualSimDiff(old, new, tableLogger)
                new
            }
            .hydratedStateOf(initialValue = null)

    /** Content description of both icons, starting with the active connection. */
    override val contentDescription: String? by
        flowIfIconIsVisible(
                iconViewModelFlow.flatMapLatest { viewModels ->
                    combine(viewModels.map { it.contentDescription }) { contentDescriptions ->
                            contentDescriptions.map { it?.loadContentDescription(context) }
                        }
                        .map { loadedStrings ->
                            // Only provide the content description if both icons have one
                            if (loadedStrings.any { it == null }) {
                                null
                            } else {
                                // The content description of each icon has the format:
                                // "[Carrier name], N bars."
                                // To combine, we simply join them with a space
                                loadedStrings.joinToString(" ")
                            }
                        }
                }
            )
            .hydratedStateOf(initialValue = null)

    override val networkTypeIcon: Icon.Resource? by
        flowIfIconIsVisible(
                iconViewModelFlow.flatMapLatest { viewModels ->
                    viewModels.firstOrNull()?.networkTypeIcon ?: flowOf(null)
                }
            )
            .hydratedStateOf(initialValue = null)

    override val activityInVisible: Boolean by
        flowIfIconIsVisible(
                iconViewModelFlow.flatMapLatest { viewModels ->
                    viewModels.firstOrNull()?.activityInVisible ?: flowOf(false)
                }
            )
            .map { it == true }
            .hydratedStateOf(initialValue = false)

    override val activityOutVisible: Boolean by
        flowIfIconIsVisible(
                iconViewModelFlow.flatMapLatest { viewModels ->
                    viewModels.firstOrNull()?.activityOutVisible ?: flowOf(false)
                }
            )
            .map { it == true }
            .hydratedStateOf(initialValue = false)

    override val activityContainerVisible: Boolean by
        flowIfIconIsVisible(
                iconViewModelFlow.flatMapLatest { viewModels ->
                    viewModels.firstOrNull()?.activityContainerVisible ?: flowOf(false)
                }
            )
            .map { it == true }
            .hydratedStateOf(initialValue = false)

    override val mobileContext: Context? by
        flowIfIconIsVisible(
                iconViewModelFlow.map { viewModels ->
                    // Get mobile context of primary connection
                    viewModels.firstOrNull()?.let {
                        mobileContextProvider.getMobileContextForSub(it.subscriptionId, context)
                    }
                }
            )
            .hydratedStateOf(initialValue = null)

    override val hdCallingBadge: Icon.Resource? by
        flowIfIconIsVisible(
                iconViewModelFlow.flatMapLatest { viewModels ->
                    if (viewModels.isEmpty()) {
                        flowOf(null)
                    } else {
                        combine(viewModels.map { it.hdCallingSlot }) { slots ->
                            hdCallingBadgeFor(slots.filterNotNull())
                        }
                    }
                }
            )
            .hydratedStateOf(initialValue = null)

    private val roaming: Boolean by
        _isIconVisible
            .flatMapLatest { isVisible ->
                if (isVisible) {
                        iconViewModelFlow.flatMapLatest { viewModels ->
                            viewModels.firstOrNull()?.roaming ?: flowOf(false)
                        }
                    } else {
                        flowOf(false)
                    }
                    .logDiffsForTable(
                        tableLogBuffer = tableLogger,
                        columnName = COL_ROAMING,
                        initialValue = false,
                    )
            }
            .hydratedStateOf(initialValue = false)

    override val isRoamingVisible: Boolean by
        _isIconVisible
            .flatMapLatest { isVisible ->
                if (isVisible) {
                    iconViewModelFlow.flatMapLatest { viewModels ->
                        viewModels.firstOrNull()?.isRoamingVisible ?: flowOf(false)
                    }
                } else {
                    flowOf(false)
                }
            }
            .logDiffsForTable(
                tableLogBuffer = tableLogger,
                columnName = COL_ROAMING_VISIBLE,
                initialValue = false,
            )
            .hydratedStateOf(initialValue = false)

    override val isIconVisible: Boolean by
        _isIconVisible
            .logDiffsForTable(tableLogger, columnName = COL_IS_ICON_VISIBLE, initialValue = false)
            .hydratedStateOf(initialValue = false)

    override val primaryIcon: SignalIconModel.CellularTypeIconModel.Cellular? by
        _dualSim.map { it?.primary }.hydratedStateOf(initialValue = null)

    override val secondaryIcon: SignalIconModel.CellularTypeIconModel.Cellular? by
        _dualSim.map { it?.secondary }.hydratedStateOf(initialValue = null)

    override val primarySubId: Int? by
        iconViewModelFlow
            .map { it.firstOrNull()?.subscriptionId }
            .hydratedStateOf(initialValue = null)

    override val secondarySubId: Int? by
        iconViewModelFlow
            .map { it.getOrNull(1)?.subscriptionId }
            .hydratedStateOf(initialValue = null)

    override val primaryNetworkTypeIcon: Icon.Resource? by
        flowIfIconIsVisible(
                iconViewModelFlow.flatMapLatest { viewModels ->
                    viewModels.firstOrNull()?.networkTypeIcon ?: flowOf(null)
                }
            )
            .hydratedStateOf(initialValue = null)

    override val secondaryNetworkTypeIcon: Icon.Resource? by
        flowIfIconIsVisible(
                iconViewModelFlow.flatMapLatest { viewModels ->
                    viewModels.getOrNull(1)?.networkTypeIcon ?: flowOf(null)
                }
            )
            .hydratedStateOf(initialValue = null)

    override val primaryRoaming: Boolean by
        _isIconVisible
            .flatMapLatest { isVisible ->
                if (isVisible) {
                    iconViewModelFlow.flatMapLatest { viewModels ->
                        viewModels.firstOrNull()?.roaming ?: flowOf(false)
                    }
                } else {
                    flowOf(false)
                }
            }
            .hydratedStateOf(initialValue = false)

    override val secondaryRoaming: Boolean by
        _isIconVisible
            .flatMapLatest { isVisible ->
                if (isVisible) {
                    iconViewModelFlow.flatMapLatest { viewModels ->
                        viewModels.getOrNull(1)?.roaming ?: flowOf(false)
                    }
                } else {
                    flowOf(false)
                }
            }
            .hydratedStateOf(initialValue = false)

    private fun <T> flowIfIconIsVisible(flow: Flow<T>): Flow<T?> {
        return _isIconVisible.flatMapLatest { isVisible ->
            if (isVisible) {
                flow
            } else {
                flowOf(null)
            }
        }
    }

    /**
     * Share one badge when both SIMs have HD calling, otherwise mark the SIM that has it. Falls
     * back to the plain badge if telephony did not report a slot.
     */
    private fun hdCallingBadgeFor(slots: List<Int>): Icon.Resource? {
        val resId =
            when {
                slots.isEmpty() -> return null
                slots.size >= 2 -> R.drawable.ic_hd_badge_both
                slots[0] == 0 -> R.drawable.ic_hd_badge_1
                slots[0] == 1 -> R.drawable.ic_hd_badge_2
                else -> R.drawable.ic_hd_badge
            }
        return Icon.Resource(resId, ContentDescription.Resource(R.string.status_bar_hd_calling))
    }

    @AssistedFactory
    interface Factory : StackedMobileIconViewModel.Factory {
        override fun create(): StackedMobileIconViewModelImpl
    }

    private companion object {
        const val COL_IS_ICON_VISIBLE = "isIconVisible"
        const val COL_ROAMING = "roam"
        const val COL_ROAMING_VISIBLE = "roamVisible"
    }
}
