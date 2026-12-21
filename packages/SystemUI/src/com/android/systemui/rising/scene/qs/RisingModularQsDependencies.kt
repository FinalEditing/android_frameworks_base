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

package com.android.systemui.rising.scene.qs

import androidx.compose.runtime.State
import com.android.systemui.media.remedia.ui.viewmodel.MediaViewModel
import com.android.systemui.qs.composefragment.viewmodel.QSFragmentComposeViewModel
import com.android.systemui.qs.panels.ui.compose.AxQsPanelState
import com.android.systemui.qs.panels.ui.viewmodel.AxMediaViewModel
import com.android.systemui.qs.panels.ui.viewmodel.AxQsViewModel
import com.android.systemui.qs.panels.ui.viewmodel.QuickQuickSettingsViewModel
import com.android.systemui.qs.panels.ui.viewmodel.toolbar.ToolbarViewModel
import com.android.systemui.qs.ui.viewmodel.QuickSettingsContainerViewModel
import com.android.systemui.statusbar.StatusBarState
import com.android.systemui.volume.panel.component.volume.slider.ui.viewmodel.AudioStreamSliderViewModel
import dagger.Lazy
import javax.inject.Inject
import javax.inject.Provider

/**
 * What the Modular (Mist) Quick Settings grid needs in the scene container, the same pieces the
 * Mist QS fragment injects. Everything is lazy so the default OneUI style creates none of it.
 */
class RisingModularQsDependencies
@Inject
constructor(
    private val axQsViewModelProvider: Provider<AxQsViewModel>,
    private val axMediaViewModelLazy: Lazy<AxMediaViewModel>,
    val toolbarViewModelFactory: ToolbarViewModel.Factory,
    val quickQuickSettingsViewModelFactory: QuickQuickSettingsViewModel.Factory,
    val mediaViewModelFactory: MediaViewModel.Factory,
    val audioStreamSliderViewModelFactory: AudioStreamSliderViewModel.Factory,
) {
    /** A new Modular view model, activated by the composable that shows it. */
    fun createAxQsViewModel(): AxQsViewModel = axQsViewModelProvider.get()

    val axMediaViewModel: AxMediaViewModel
        get() = axMediaViewModelLazy.get()
}

/**
 * [AxQsPanelState] for the scene container. A Quick Settings scene is the fully expanded panel of
 * the single shade, so only whether its transition has settled changes.
 */
class RisingSceneAxQsPanelState(
    override val containerViewModel: QuickSettingsContainerViewModel,
    override val quickQuickSettingsViewModel: QuickQuickSettingsViewModel,
    override val mediaViewModelFactory: MediaViewModel.Factory,
    private val isIdle: State<Boolean>,
) : AxQsPanelState {
    override val expansionState = QSFragmentComposeViewModel.QSExpansionState(1f)
    override val panelExpansionFraction: Float = 1f
    override val isEditing: Boolean
        get() = containerViewModel.editModeViewModel.isEditing

    override val isInSplitShade: Boolean = false
    override val isQsExpanded: Boolean = true
    override val isQsFullyCollapsed: Boolean = false
    override val isQsFullyExpanded: Boolean
        get() = isIdle.value

    override val isQsVisibleAndAnyShadeExpanded: Boolean = true
    override val isStackScrollerOverscrolling: Boolean = false
    override val isTransitioningToFullShade: Boolean = false
    override val overScrollAmount: Int = 0
    override val statusBarState: Int = StatusBarState.SHADE
}
