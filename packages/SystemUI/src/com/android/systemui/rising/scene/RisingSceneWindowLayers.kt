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
import com.android.systemui.util.WallpaperDepthUtils

/**
 * Places the RisingOS full screen layers in the scene window.
 *
 * With the scene container the legacy shade root ([R.id.legacy_window_root]) stays in the window
 * but is hidden, so the views RisingOS used to add there (media art, Pulse, Edge Light, Now
 * Playing, charging animation and the depth wallpaper subject) would never show. They move to the
 * scene window root ([R.id.scene_window_root]):
 * - the overlay container goes first, behind the scenes. The lockscreen scene is transparent so
 *   the layers show on the lockscreen and AOD, while the shade, quick settings and bouncer draw
 *   over them like the legacy scrims did.
 * - the depth wallpaper layer goes right after the scenes and before the notification stack, the
 *   same "clock < subject < notifications" order the legacy keyguard root used.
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

    /**
     * Adds the depth wallpaper subject layer at the end of [sceneRoot]. Called by the scene window
     * binder right after it adds the scenes and before it adds the notification stack.
     */
    @JvmStatic
    fun addDepthWallpaperLayer(sceneRoot: ViewGroup) {
        val depth = WallpaperDepthUtils.get() ?: return
        val layer = depth.depthWallpaperLayer
        (layer.parent as? ViewGroup)?.removeView(layer)
        // The legacy elevation lifted the subject over its keyguard siblings. In the scene window
        // it would also lift it over the notifications and the bouncer, so the order of the
        // children decides instead.
        layer.elevation = 0f
        layer.translationZ = 0f
        sceneRoot.clipChildren = false
        sceneRoot.addView(
            layer,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        depth.updateDepthWallpaperVisibility()
    }
}
