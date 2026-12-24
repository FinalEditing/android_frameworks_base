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

package com.android.systemui.qs.panels.ui.compose

import com.android.systemui.media.remedia.ui.viewmodel.MediaViewModel
import com.android.systemui.qs.composefragment.viewmodel.QSFragmentComposeViewModel
import com.android.systemui.qs.panels.ui.viewmodel.QuickQuickSettingsViewModel
import com.android.systemui.qs.ui.viewmodel.QuickSettingsContainerViewModel

/**
 * What the Modular Quick Settings grid ([AxQsMixedGrid] and [LunarisSplitQsPager]) reads from the
 * panel that hosts it.
 *
 * The legacy shade hosts it in the QS fragment ([QSFragmentComposeViewModel], see
 * [asAxQsPanelState]); the scene container hosts it in the quick settings scene and the Dual
 * Shade quick settings overlay. Values are read in composition, so implementations back them with
 * snapshot state.
 */
interface AxQsPanelState {
    val containerViewModel: QuickSettingsContainerViewModel
    val quickQuickSettingsViewModel: QuickQuickSettingsViewModel
    val mediaViewModelFactory: MediaViewModel.Factory
    val expansionState: QSFragmentComposeViewModel.QSExpansionState
    val panelExpansionFraction: Float
    /** How far the tiles have come in. Also read while drawing. */
    val squishiness: Float
    val isEditing: Boolean
    val isInSplitShade: Boolean
    val isQsExpanded: Boolean
    val isQsFullyCollapsed: Boolean
    val isQsFullyExpanded: Boolean
    val isQsVisibleAndAnyShadeExpanded: Boolean
    val isStackScrollerOverscrolling: Boolean
    val isTransitioningToFullShade: Boolean
    val overScrollAmount: Int
    val statusBarState: Int
}

/** The Modular grid state of the legacy QS fragment. */
fun QSFragmentComposeViewModel.asAxQsPanelState(): AxQsPanelState {
    val vm = this
    return object : AxQsPanelState {
        override val containerViewModel
            get() = vm.containerViewModel

        override val quickQuickSettingsViewModel
            get() = vm.quickQuickSettingsViewModel

        override val mediaViewModelFactory
            get() = vm.mediaViewModelFactory

        override val expansionState
            get() = vm.expansionState

        override val panelExpansionFraction
            get() = vm.panelExpansionFraction

        override val squishiness
            get() = vm.constrainedSquishinessFraction

        override val isEditing
            get() = vm.isEditing

        override val isInSplitShade
            get() = vm.isInSplitShade

        override val isQsExpanded
            get() = vm.isQsExpanded

        override val isQsFullyCollapsed
            get() = vm.isQsFullyCollapsed

        override val isQsFullyExpanded
            get() = vm.isQsFullyExpanded

        override val isQsVisibleAndAnyShadeExpanded
            get() = vm.isQsVisibleAndAnyShadeExpanded

        override val isStackScrollerOverscrolling
            get() = vm.isStackScrollerOverscrolling

        override val isTransitioningToFullShade
            get() = vm.isTransitioningToFullShade

        override val overScrollAmount
            get() = vm.overScrollAmount

        override val statusBarState
            get() = vm.statusBarState
    }
}
