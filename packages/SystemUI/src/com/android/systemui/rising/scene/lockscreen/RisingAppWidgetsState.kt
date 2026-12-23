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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.android.systemui.dagger.SysUISingleton
import javax.inject.Inject

/**
 * The space the app widgets take at the bottom of the lockscreen clock region, for the
 * notifications that start above the clock and have to end before them.
 */
@SysUISingleton
class RisingAppWidgetsState @Inject constructor() {
    /** Height of the app widgets in pixels, 0 while none is shown. */
    var heightPx by mutableIntStateOf(0)
}
