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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.android.systemui.qs.panels.ui.viewmodel.AxQsViewModel
import com.android.systemui.qs.panels.ui.viewmodel.LocalLunarisFlashlightSliderViewModel
import com.android.systemui.qs.panels.ui.viewmodel.LunarisFlashlightSliderViewModel
import com.android.systemui.qs.tiles.ringer.LocalRingerSliderViewModel
import com.android.systemui.qs.tiles.ringer.RingerSliderViewModel

/**
 * Provides everything the Modular (Mist) Quick Settings grid reads from composition locals: the
 * tile and slider styles from [axQsViewModel] and the ringer and flashlight slider view models.
 * Every place that shows the grid goes through here, so none of them can miss a local.
 *
 * [extraValues] are the locals that only one host has, like the legacy shade gestures.
 */
@Composable
fun ProvideAxQsLocals(
    axQsViewModel: AxQsViewModel,
    ringerSliderViewModel: RingerSliderViewModel,
    flashlightSliderViewModel: LunarisFlashlightSliderViewModel,
    vararg extraValues: ProvidedValue<*>,
    content: @Composable () -> Unit,
) {
    val brightnessDrag = remember { AxQsSliderDrag<Int>() }
    val volumeDrag = remember { AxQsSliderDrag<Float>() }
    CompositionLocalProvider(
        LocalAxQsTileStyle provides axQsViewModel.tileStyle,
        LocalAxTileAnimationStyle provides axQsViewModel.tileAnimationStyle,
        LocalAxTileHaptic provides axQsViewModel.tileHapticEnabled,
        LocalAxBrightnessSliderHaptic provides axQsViewModel.brightnessSliderHapticEnabled,
        LocalAxVolumeSliderHaptic provides axQsViewModel.volumeSliderHapticEnabled,
        LocalAxFullColorDualTargetTiles provides axQsViewModel.fullColorDualTargetTiles,
        LocalLunarisQsBluetoothTileStyle provides axQsViewModel.bluetoothTileStyle,
        LocalLunarisQsGradientSettings provides axQsViewModel.gradientSettings,
        LocalLunarisQsTileStrokeStyle provides axQsViewModel.tileStrokeStyle,
        LocalLunarisQsTileStrokeWidth provides axQsViewModel.tileStrokeWidth.dp,
        LocalLunarisQsSliderStrokeStyle provides axQsViewModel.sliderStrokeStyle,
        LocalLunarisQsSliderStrokeWidth provides axQsViewModel.sliderStrokeWidth.dp,
        LocalLunarisQsCosTileBackground provides axQsViewModel.cosTileBackground,
        LocalLunarisQsIconOnlyActiveColor provides axQsViewModel.iconOnlyActiveColor,
        LocalShowQsSliderPercentage provides axQsViewModel.showSliderPercentage,
        LocalSmoothVolumeSlider provides axQsViewModel.smoothVolumeSlider,
        LocalFluidSliderAnimation provides axQsViewModel.fluidSliderAnimation,
        LocalBrightnessDrag provides brightnessDrag,
        LocalVolumeDrag provides volumeDrag,
        LocalRingerSliderViewModel provides ringerSliderViewModel,
        LocalLunarisFlashlightSliderViewModel provides flashlightSliderViewModel,
        *extraValues,
        content = content,
    )
}
