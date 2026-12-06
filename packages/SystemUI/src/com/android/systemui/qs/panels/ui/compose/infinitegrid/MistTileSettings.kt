/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.panels.ui.compose.infinitegrid

import android.os.UserHandle
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush

@Composable
fun rememberTileShapeMode(): Int =
    rememberObservedSetting(Settings.System.QS_TILE_SHAPE, 0) { context ->
        Settings.System.getIntForUser(
            context.contentResolver,
            Settings.System.QS_TILE_SHAPE,
            0,
            UserHandle.USER_CURRENT,
        )
    }

@Composable
fun rememberTileHaptic(): Boolean =
    rememberObservedSetting(Settings.System.QS_TILE_HAPTIC, true) { context ->
        Settings.System.getIntForUser(
            context.contentResolver,
            Settings.System.QS_TILE_HAPTIC,
            1,
            UserHandle.USER_CURRENT,
        ) != 0
    }

@Composable
fun rememberQsGradient(): Boolean =
    rememberObservedSetting(Settings.System.QS_TILE_GRADIENT, false) { context ->
        Settings.System.getIntForUser(
            context.contentResolver,
            Settings.System.QS_TILE_GRADIENT,
            0,
            UserHandle.USER_CURRENT,
        ) != 0
    }

enum class DualTargetTileStyle {
    DUAL,
    SINGLE,
}

@Composable
internal fun rememberDualTargetTileStyle(): DualTargetTileStyle {
    val value =
        rememberObservedSetting(Settings.System.DUAL_TARGET_TILE_STYLE, 0) { context ->
            Settings.System.getIntForUser(
                context.contentResolver,
                Settings.System.DUAL_TARGET_TILE_STYLE,
                0,
                UserHandle.USER_CURRENT,
            )
        }
    return if (value == 1) DualTargetTileStyle.SINGLE else DualTargetTileStyle.DUAL
}

@Composable
internal fun rememberQsTileBackgroundBrush(): Brush? =
    if (rememberQsGradient()) {
        Brush.horizontalGradient(
            listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
        )
    } else {
        null
    }
