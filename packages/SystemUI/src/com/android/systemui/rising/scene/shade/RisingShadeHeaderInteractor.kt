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

package com.android.systemui.rising.scene.shade

import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.shared.settings.data.repository.SystemSettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * RisingOS Quick Settings header options for the scene container shade header: the header clock
 * style and the clock and date colors. The legacy header (ShadeHeaderController) reads the same
 * settings.
 */
@SysUISingleton
class RisingShadeHeaderInteractor
@Inject
constructor(
    @Application applicationScope: CoroutineScope,
    systemSettings: SystemSettingsRepository,
) {
    /** 0 is the stock clock; any other value is drawn by CustomClockViewStub. */
    val clockStyle: StateFlow<Int> =
        systemSettings
            .intSetting(QS_HEADER_CLOCK_STYLE, 0)
            .stateIn(applicationScope, SharingStarted.Eagerly, 0)

    /** The custom clock color, or null to keep the theme color. */
    val clockColor: StateFlow<Int?> =
        customColor(systemSettings, QS_CLOCK_COLOR_ENABLED, QS_CLOCK_COLOR)
            .stateIn(applicationScope, SharingStarted.Eagerly, null)

    /** The custom date color, or null to keep the theme color. */
    val dateColor: StateFlow<Int?> =
        customColor(systemSettings, QS_DATE_COLOR_ENABLED, QS_DATE_COLOR)
            .stateIn(applicationScope, SharingStarted.Eagerly, null)

    private fun customColor(
        systemSettings: SystemSettingsRepository,
        enabledKey: String,
        colorKey: String,
    ) =
        combine(
            systemSettings.intSetting(enabledKey, 0),
            systemSettings.intSetting(colorKey, android.graphics.Color.WHITE),
        ) { enabled, color ->
            if (enabled != 0) color else null
        }

    private companion object {
        const val QS_HEADER_CLOCK_STYLE = "qs_header_clock_style"
        const val QS_CLOCK_COLOR_ENABLED = "qs_header_clock_color_enabled"
        const val QS_CLOCK_COLOR = "qs_header_clock_color"
        const val QS_DATE_COLOR_ENABLED = "qs_header_date_color_enabled"
        const val QS_DATE_COLOR = "qs_header_date_color"
    }
}
