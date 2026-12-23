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

package com.android.systemui.statusbar.pipeline.shared.ui.viewmodel

import android.content.Context
import com.android.systemui.kosmos.Kosmos
import com.android.systemui.tuner.tunerService
import org.mockito.kotlin.mock

val Kosmos.systemIconsPopupViewModelFactory: SystemIconsPopupViewModel.Factory by
    Kosmos.Fixture {
        object : SystemIconsPopupViewModel.Factory {
            override fun create(context: Context): SystemIconsPopupViewModel =
                SystemIconsPopupViewModel(
                    tunerService = tunerService,
                    globalActionsComponent = { mock() },
                    context = context,
                )
        }
    }
