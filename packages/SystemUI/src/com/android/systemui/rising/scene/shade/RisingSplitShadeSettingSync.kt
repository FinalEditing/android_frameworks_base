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

import android.provider.Settings
import com.android.systemui.CoreStartable
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.shade.shared.flag.DualShadeFlag
import com.android.systemui.shared.settings.data.repository.SecureSettingsRepository
import com.android.systemui.shared.settings.data.repository.SystemSettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Makes the RisingOS split QS option ([Settings.System.QS_SPLIT_SHADE], "Dual QS" of the Modular
 * style) and Google's Dual Shade option ([Settings.Secure.DUAL_SHADE]) one option.
 *
 * With the scene container, Google's ShadeModeInteractor decides between the single shade and Dual
 * Shade from [Settings.Secure.DUAL_SHADE]. Keeping the two settings equal lets the RisingOS
 * toggle turn the split on or off for every QS style (OneUI and Modular), and keeps the RisingOS
 * toggle in step when the option is changed from Google's Dual Shade page. Turning it off gives
 * the single shade with one QS panel.
 */
@SysUISingleton
class RisingSplitShadeSettingSync
@Inject
constructor(
    @Application private val applicationScope: CoroutineScope,
    private val systemSettings: SystemSettingsRepository,
    private val secureSettings: SecureSettingsRepository,
) : CoreStartable {

    override fun start() {
        if (!DualShadeFlag.isEnabled) return

        applicationScope.launch {
            systemSettings
                .intSetting(Settings.System.QS_SPLIT_SHADE, 0)
                .distinctUntilChanged()
                .collect { split ->
                    val isSplit = split != 0
                    if (secureSettings.getInt(Settings.Secure.DUAL_SHADE, -1) != split.toBit()) {
                        secureSettings.setBoolean(Settings.Secure.DUAL_SHADE, isSplit)
                    }
                }
        }
        applicationScope.launch {
            secureSettings
                .boolSetting(Settings.Secure.DUAL_SHADE, false)
                .distinctUntilChanged()
                // The RisingOS option is the source of truth at startup.
                .drop(1)
                .collect { isDual ->
                    val value = if (isDual) 1 else 0
                    if (systemSettings.getInt(Settings.System.QS_SPLIT_SHADE, 0) != value) {
                        systemSettings.setInt(Settings.System.QS_SPLIT_SHADE, value)
                    }
                }
        }
    }

    private fun Int.toBit() = if (this != 0) 1 else 0
}
