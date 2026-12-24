/*
 * Copyright (C) 2026 RisingOS Revived Android Project
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.rising.scene.shade

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.android.internal.graphics.drawable.AxBlurCustomization
import com.android.systemui.shade.ui.ShadeColors

/**
 * Whether the shade draws its wallpaper-based colors behind its content. Over blur they are only
 * drawn when "Tint blur" is on, which is off by default. Without blur they are always needed, else
 * the app below would show through.
 */
@Composable
fun isShadeTinted(isBlurSupported: Boolean): Boolean =
    !isBlurSupported || rememberBlurCustomization().tintEnabled

/**
 * The color behind the content of the shade: over blur, the color and intensity chosen under "Tint
 * blur", or nothing when it is off. Without blur, the opaque panel color.
 */
@Composable
fun shadeBackgroundColor(isBlurSupported: Boolean): Color {
    // Read the configuration to resolve the colors again when it changes.
    LocalConfiguration.current
    val context = LocalContext.current
    return if (isBlurSupported) {
        Color(rememberBlurCustomization().resolveTint(context, Color.Transparent.toArgb()))
    } else {
        Color(ShadeColors.shadePanel(context, blurSupported = false, withScrim = true))
    }
}

@Composable
private fun rememberBlurCustomization(): AxBlurCustomization.State {
    val context = LocalContext.current
    val customization = remember(context) { AxBlurCustomization.getInstance(context) }
    var state by remember(customization) { mutableStateOf(customization.state) }
    DisposableEffect(customization) {
        val listener = Runnable { state = customization.state }
        customization.addListener(listener)
        onDispose { customization.removeListener(listener) }
    }
    return state
}
