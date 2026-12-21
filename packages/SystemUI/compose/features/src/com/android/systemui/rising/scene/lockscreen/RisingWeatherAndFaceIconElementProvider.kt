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

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.android.compose.animation.scene.ElementContentScope
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.keyguard.ui.view.KeyguardIndicationAreaTop
import com.android.systemui.plugins.keyguard.ui.composable.elements.BaseLockscreenElement.ElementSource
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElement
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElementProvider
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenScope
import com.android.systemui.res.R
import com.android.systemui.rising.scene.RisingLockscreenKeys
import com.android.systemui.shade.ShadeDisplayAware
import com.android.systemui.weather.WeatherImageView
import com.android.systemui.weather.WeatherTextView
import javax.inject.Inject

/**
 * The OmniJaws lockscreen weather and the face unlock icon as lockscreen elements. Both views bind
 * themselves when attached; the legacy lockscreen adds them in KeyguardWeatherViewSection and
 * DefaultIndicationAreaTopSection.
 */
@SysUISingleton
class RisingWeatherAndFaceIconElementProvider
@Inject
constructor(@param:ShadeDisplayAware private val context: Context) : LockscreenElementProvider {
    override val elements: List<LockscreenElement> by lazy {
        listOf(WeatherElement(), FaceUnlockIconElement())
    }

    private inner class WeatherElement : LockscreenElement {
        override val key = RisingLockscreenKeys.Weather
        override val context = this@RisingWeatherAndFaceIconElementProvider.context
        override val source = ElementSource.STANDARD

        @Composable
        override fun LockscreenScope<ElementContentScope>.LockscreenElement() {
            RisingLockscreenAndroidView(
                factory = { context ->
                    // Same views and look as KeyguardWeatherViewSection; they hide themselves
                    // while the weather is off.
                    LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        addView(
                            WeatherImageView(context, isCustomClock = false).apply {
                                id = R.id.default_weather_image
                                visibility = View.GONE
                            }
                        )
                        addView(
                            WeatherTextView(context, isCustomClock = false).apply {
                                id = R.id.default_weather_text
                                setTextColor(context.getColor(android.R.color.white))
                                textSize = 16f
                                visibility = View.GONE
                            },
                            LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                )
                                .apply {
                                    marginStart = (12 * resources.displayMetrics.density).toInt()
                                    gravity = android.view.Gravity.CENTER_VERTICAL
                                },
                        )
                    }
                },
                modifier = Modifier.burnInAware(isClock = false).nonAuthUI(),
            )
        }
    }

    private inner class FaceUnlockIconElement : LockscreenElement {
        override val key = RisingLockscreenKeys.FaceUnlockIcon
        override val context = this@RisingWeatherAndFaceIconElementProvider.context
        override val source = ElementSource.STANDARD

        @Composable
        override fun LockscreenScope<ElementContentScope>.LockscreenElement() {
            RisingLockscreenAndroidView(
                factory = { context -> KeyguardIndicationAreaTop(context, null) },
                modifier = Modifier.nonAuthUI(),
            )
        }
    }
}
