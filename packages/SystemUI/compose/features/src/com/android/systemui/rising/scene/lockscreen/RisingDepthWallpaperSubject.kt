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

import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.android.systemui.util.WallpaperDepthUtils

/**
 * The subject of the depth wallpaper, drawn over what was placed before it in the lockscreen scene
 * and under what comes after. [WallpaperDepthUtils] owns the view and decides when it shows.
 */
@Composable
internal fun RisingDepthWallpaperSubject(modifier: Modifier = Modifier) {
    val depthWallpaper = remember { WallpaperDepthUtils.get() } ?: return
    AndroidView(
        factory = {
            depthWallpaper.depthWallpaperLayer.apply {
                // The scene may have hosted it before.
                (parent as? ViewGroup)?.removeView(this)
                layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                // The legacy elevation lifted it over its keyguard siblings; here the order of the
                // composables decides.
                elevation = 0f
                translationZ = 0f
            }
        },
        modifier = modifier.fillMaxSize(),
    )
}
