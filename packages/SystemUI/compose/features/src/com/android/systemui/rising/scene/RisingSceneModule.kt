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

package com.android.systemui.rising.scene

import com.android.systemui.CoreStartable
import com.android.systemui.rising.scene.lockscreen.RisingDepthWallpaperSceneStartable
import com.android.systemui.rising.scene.shade.RisingSplitShadeSettingSync
import dagger.Binds
import dagger.Module
import dagger.multibindings.ClassKey
import dagger.multibindings.IntoMap

/**
 * Entry point for everything RisingOS adds to the scene container (flexiglass).
 *
 * Google's scene modules only get a one line hook that includes this module. The Rising features
 * themselves live in their own packages and are bound here, for example as extra
 * [com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElementProvider]s. A
 * Rising lockscreen key without a bound provider renders nothing, so every feature can be wired in
 * on its own.
 */
@Module(includes = [RisingLockscreenElementsModule::class])
interface RisingSceneModule {

    /** One split option for every QS style: see [RisingSplitShadeSettingSync]. */
    @Binds
    @IntoMap
    @ClassKey(RisingSplitShadeSettingSync::class)
    fun splitShadeSettingSync(impl: RisingSplitShadeSettingSync): CoreStartable

    /** Depth wallpaper visibility from the lockscreen scene: see [RisingDepthWallpaperSceneStartable]. */
    @Binds
    @IntoMap
    @ClassKey(RisingDepthWallpaperSceneStartable::class)
    fun depthWallpaperSceneStartable(impl: RisingDepthWallpaperSceneStartable): CoreStartable
}
