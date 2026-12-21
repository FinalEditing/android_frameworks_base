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

import android.media.AudioManager
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.android.compose.animation.scene.ContentScope
import com.android.settingslib.volume.shared.model.AudioStream
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.qs.panels.ui.compose.AxQsMixedGrid
import com.android.systemui.qs.ui.viewmodel.QuickSettingsContainerViewModel
import com.android.systemui.volume.panel.component.volume.slider.ui.viewmodel.AudioStreamSliderViewModel

/**
 * The Modular (Mist) Quick Settings grid in the scene container Quick Settings scene.
 *
 * It is the same [AxQsMixedGrid] the Mist QS fragment shows in the legacy shade, fed with the
 * scene's [QuickSettingsContainerViewModel] through [RisingSceneAxQsPanelState]. The grid pages
 * and scrolls on its own, so [modifier] has to give it a bounded height.
 */
@Composable
fun ContentScope.RisingModularQuickSettings(
    containerViewModel: QuickSettingsContainerViewModel,
    styleViewModel: RisingQsStyleViewModel,
    scrollState: ScrollState,
    isFullyExpanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val modular = styleViewModel.modular
    val axQsViewModel =
        rememberViewModel("RisingModularQuickSettings-axQs") { modular.createAxQsViewModel() }
    val toolbarViewModel =
        rememberViewModel("RisingModularQuickSettings-toolbar") {
            modular.toolbarViewModelFactory.create()
        }
    val quickQuickSettingsViewModel =
        rememberViewModel("RisingModularQuickSettings-qqs") {
            modular.quickQuickSettingsViewModelFactory.create()
        }
    val coroutineScope = rememberCoroutineScope()
    val volumeSliderViewModel =
        remember(coroutineScope) {
            modular.audioStreamSliderViewModelFactory.create(
                AudioStreamSliderViewModel.FactoryAudioStreamWrapper(
                    AudioStream(AudioManager.STREAM_MUSIC)
                ),
                coroutineScope,
            )
        }
    val isIdle = rememberUpdatedState(isFullyExpanded)
    val panelState =
        remember(containerViewModel, quickQuickSettingsViewModel) {
            RisingSceneAxQsPanelState(
                containerViewModel = containerViewModel,
                quickQuickSettingsViewModel = quickQuickSettingsViewModel,
                mediaViewModelFactory = modular.mediaViewModelFactory,
                isIdle = isIdle,
            )
        }

    AxQsMixedGrid(
        viewModel = panelState,
        toolbarViewModel = toolbarViewModel,
        axQsViewModel = axQsViewModel,
        mediaViewModel = modular.axMediaViewModel,
        qqs = false,
        listening = { true },
        brightnessSliderViewModel = containerViewModel.brightnessSliderViewModel,
        volumeSliderViewModel = volumeSliderViewModel,
        scrollState = scrollState,
        modifier = modifier,
    )
}
