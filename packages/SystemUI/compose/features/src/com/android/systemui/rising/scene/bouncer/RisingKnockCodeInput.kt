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

package com.android.systemui.rising.scene.bouncer

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import com.android.keyguard.KnockCodePad
import com.android.keyguard.KnockCodeUiState
import com.android.systemui.bouncer.ui.viewmodel.KnockCodeConfig
import com.android.systemui.bouncer.ui.viewmodel.PinBouncerViewModel
import com.android.systemui.res.R

/**
 * The RisingOS knock code pad for the scene container bouncer, in place of the PIN pad.
 *
 * It reuses the legacy [KnockCodePad] and [KnockCodeUiState]. A full sequence is already encoded
 * as the user's PIN digits, so it goes through Google's [PinBouncerViewModel] like a typed PIN,
 * and the bouncer keeps its own message, lockout and haptics.
 */
@Composable
fun RisingKnockCodeInput(
    viewModel: PinBouncerViewModel,
    config: KnockCodeConfig,
    modifier: Modifier = Modifier,
) {
    val state = remember(viewModel) { KnockCodeUiState() }
    val isInputEnabled = viewModel.isInputEnabled()

    SideEffect {
        state.configure(gridSize = config.gridSize, expectedLength = config.length)
        state.setInputEnabled(isInputEnabled)
        state.onTouchDown = viewModel::onDown
        state.onSequenceComplete = viewModel::onKnockCodeEntered
    }

    val animateFailure = viewModel.animateFailure
    LaunchedEffect(animateFailure) {
        if (animateFailure) {
            state.showError()
            viewModel.onFailureAnimationShown()
        }
    }

    val padHeight =
        dimensionResource(R.dimen.knock_code_pad_max_size) +
            dimensionResource(R.dimen.knock_code_quadrant_inset) * 2 +
            dimensionResource(R.dimen.knock_code_dot_radius) * 2 +
            dimensionResource(R.dimen.knock_code_dot_spacing)

    KnockCodePad(state = state, modifier = modifier.fillMaxWidth().height(padHeight))
}
