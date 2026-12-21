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

package com.android.systemui.rising.scene.bouncer

import android.app.ActivityManager
import android.content.Context
import androidx.annotation.StringRes
import com.android.internal.widget.LockPatternUtils
import com.android.systemui.DejankUtils.whitelistIpcs
import com.android.systemui.res.R

/**
 * Words the scene container bouncer messages for the RisingOS knock code.
 *
 * Google's bouncer only knows the PIN, and a knock code is checked as the user's PIN, so its PIN
 * messages are swapped for the knock code ones while the knock code is on.
 */
object RisingKnockCodeMessages {

    private val pinToKnockCode =
        mapOf(
            R.string.keyguard_enter_pin to R.string.kg_knock_code_instructions,
            R.string.kg_unlock_with_pin_or_fp to R.string.kg_knock_code_instructions,
            R.string.kg_wrong_pin_try_again to R.string.kg_knock_code_wrong,
            R.string.kg_primary_auth_duplicate_guess_pin to R.string.kg_knock_code_duplicate_guess,
            R.string.kg_prompt_reason_restart_pin to R.string.kg_knock_code_prompt_restart,
            R.string.kg_prompt_pin_auth_timeout to R.string.kg_knock_code_prompt_timeout,
            R.string.kg_prompt_reason_timeout_pin to R.string.kg_knock_code_prompt_timeout,
            R.string.kg_prompt_after_update_pin to
                R.string.kg_knock_code_prompt_prepare_for_update,
            R.string.kg_prompt_after_user_lockdown_pin to
                R.string.kg_knock_code_prompt_user_request,
        )

    @Volatile private var lockPatternUtils: LockPatternUtils? = null

    /** Returns the knock code message for [resId] when it is a PIN message and knock code is on. */
    @StringRes
    @JvmStatic
    fun remap(context: Context, @StringRes resId: Int): Int {
        val knockCodeResId = pinToKnockCode[resId] ?: return resId
        val utils =
            lockPatternUtils ?: LockPatternUtils(context).also { lockPatternUtils = it }
        val enabled = whitelistIpcs<Boolean> {
            utils.isKnockCodeEnabled(ActivityManager.getCurrentUser())
        }
        return if (enabled) knockCodeResId else resId
    }
}
