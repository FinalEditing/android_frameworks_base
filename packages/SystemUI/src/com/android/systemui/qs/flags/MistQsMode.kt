/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.systemui.qs.flags

import android.content.Context
import android.os.UserHandle
import android.provider.Settings

/**
 * Process configuration: which Quick Settings the `qs_mist_enabled` system setting selects. It is 0
 * for the OneUI style, 1 for the Modular (Mist) style and 2 for the stock Android Quick Settings.
 * QSFragmentStartable restarts SystemUI when this setting changes.
 */
object MistQsMode {
    const val SETTING = "qs_mist_enabled"
    private const val MODE_ONE_UI = 0
    private const val MODE_MODULAR = 1
    private const val MODE_STOCK = 2
    private const val QS_HEADER_CLOCK_STYLE = "qs_header_clock_style"
    private const val STOCK_CLOCK_STYLE = 0
    private const val OOS_CLOCK_STYLE = 2

    private var mode = MODE_ONE_UI

    /** Whether the Modular style is selected. */
    @JvmStatic
    val isEnabled: Boolean
        get() = mode == MODE_MODULAR

    /** Whether the stock Android Quick Settings are selected. */
    @JvmStatic
    val isStock: Boolean
        get() = mode == MODE_STOCK

    @JvmStatic
    fun initialize(context: Context) {
        val userId = UserHandle.USER_CURRENT
        mode = readMode(context, userId)
        initializeClockStyle(context, userId)
    }

    /** Whether the setting selects other Quick Settings than the ones SystemUI started with. */
    fun hasChanged(context: Context, userId: Int): Boolean = readMode(context, userId) != mode

    private fun readMode(context: Context, userId: Int): Int =
        Settings.System.getIntForUser(context.contentResolver, SETTING, MODE_ONE_UI, userId)

    private fun initializeClockStyle(context: Context, userId: Int) {
        val savedStyle =
            Settings.System.getStringForUser(context.contentResolver, QS_HEADER_CLOCK_STYLE, userId)
        if (savedStyle == null) {
            val defaultStyle = if (isEnabled) OOS_CLOCK_STYLE else STOCK_CLOCK_STYLE
            Settings.System.putIntForUser(
                context.contentResolver,
                QS_HEADER_CLOCK_STYLE,
                defaultStyle,
                userId,
            )
        }
    }
}
