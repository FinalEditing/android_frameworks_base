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

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.android.systemui.res.R
import com.android.systemui.util.Utils

/** Horizontal padding the upper region puts around its content, which the clock reaches over. */
internal val LocalUpperRegionPadding = compositionLocalOf { PaddingValues(0.dp) }

/**
 * Lets the RisingOS clock use the full screen width, like it does on the legacy lockscreen, inside
 * an upper region that is padded for the notifications.
 */
@Composable
internal fun Modifier.fillUpperRegionPadding(): Modifier {
    val padding = LocalUpperRegionPadding.current
    return layout { measurable, constraints ->
        val start = padding.calculateStartPadding(layoutDirection).roundToPx()
        val end = padding.calculateEndPadding(layoutDirection).roundToPx()
        val placeable = measurable.measure(constraints.offset(horizontal = start + end))
        layout((placeable.width - start - end).coerceAtLeast(0), placeable.height) {
            placeable.placeRelative(-start, 0)
        }
    }
}

/**
 * Space between the keyguard status bar and the RisingOS clock. The clock and its preview in the
 * Knock Lock app measure from 1.25 status bar heights below the top of the screen.
 */
@Composable
internal fun risingClockTopPadding(): Dp {
    val context = LocalContext.current
    val statusBarHeight = context.resources.getDimensionPixelSize(R.dimen.status_bar_height)
    val top = (statusBarHeight * 1.25f).toInt() - Utils.getStatusBarHeaderHeightKeyguard(context)
    return with(LocalDensity.current) { top.coerceAtLeast(0).toDp() }
}
