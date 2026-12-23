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

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.android.systemui.res.R

/**
 * Places the RisingOS full screen layers in the scene window.
 *
 * With the scene container the legacy shade root ([R.id.legacy_window_root]) stays in the window
 * but is hidden, so the views RisingOS used to add there (media art, Pulse, Edge Light, Now
 * Playing, charging animation) would never show. They move to the scene window root
 * ([R.id.scene_window_root]), behind the scenes. The lockscreen scene is transparent so the layers
 * show on the lockscreen and AOD, while the shade, quick settings and bouncer draw over them like
 * the legacy scrims did.
 *
 * The depth wallpaper subject is part of the lockscreen scene, see RisingDepthWallpaperSubject.
 */
object RisingSceneWindowLayers {

    /** The scene window root holding [legacyRoot], or null in legacy mode. */
    @JvmStatic
    fun sceneWindowRoot(legacyRoot: View): ViewGroup? {
        val parent = legacyRoot.parent as? ViewGroup ?: return null
        return if (parent.id == R.id.scene_window_root) parent else null
    }

    /** The container for the full screen overlays, created behind the scenes on first use. */
    @JvmStatic
    fun overlayContainer(sceneRoot: ViewGroup): ViewGroup {
        sceneRoot.findViewById<ViewGroup>(R.id.custom_overlay_container)?.let {
            return it
        }
        return FrameLayout(sceneRoot.context).apply {
            id = R.id.custom_overlay_container
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            sceneRoot.addView(
                this,
                0,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
        }
    }
}
