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

package com.android.systemui.rising.scene.lockscreen

import android.provider.Settings
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.keyguard.domain.interactor.KeyguardClockInteractor
import com.android.systemui.shared.settings.data.repository.SecureSettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.lunaris.clockmaker.DynamicClockSettings

/**
 * Which lockscreen clock RisingOS draws in the scene container, as KeyguardClockStyleSection and
 * KeyguardClockViewBinder decide it for the legacy lockscreen.
 */
@SysUISingleton
class RisingLockscreenClockInteractor
@Inject
constructor(
    @Application applicationScope: CoroutineScope,
    secureSettings: SecureSettingsRepository,
    keyguardClockInteractor: KeyguardClockInteractor,
) {
    /** Whether the RisingOS clock view (a clock style or the dynamic clock) is shown. */
    val isRisingClockShown: StateFlow<Boolean> =
        combine(
                secureSettings.intSetting(Settings.Secure.LOCK_SCREEN_CUSTOM_CLOCK_STYLE, 0),
                secureSettings.intSetting(DynamicClockSettings.ENABLED, 0),
            ) { style, dynamicClock ->
                style != 0 || dynamicClock != 0
            }
            .stateIn(applicationScope, SharingStarted.Eagerly, false)

    /** Whether the notifications start over the RisingOS clock instead of below it. */
    val areNotificationsAboveClock: StateFlow<Boolean> =
        combine(
                isRisingClockShown,
                secureSettings.intSetting(Settings.Secure.LOCK_SCREEN_NOTIFICATIONS_ABOVE_CLOCK, 0),
            ) { isClockShown, aboveClock ->
                isClockShown && aboveClock != 0
            }
            .stateIn(applicationScope, SharingStarted.Eagerly, false)

    /** Whether a clock style replaces the clock plugin (the stock clock is then not drawn). */
    val replacesStockClock: StateFlow<Boolean> = keyguardClockInteractor.isCustomClockEnabled
}
