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
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.animation.scene.MovableElementContentScope
import com.android.systemui.clocks.ClockStyle
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.keyguard.domain.interactor.KeyguardTransitionInteractor
import com.android.systemui.keyguard.shared.model.Edge
import com.android.systemui.keyguard.shared.model.KeyguardState
import com.android.systemui.media.controls.domain.pipeline.interactor.MediaCarouselInteractor
import com.android.systemui.plugins.keyguard.ui.composable.elements.BaseLockscreenElement.ElementSource
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElementProvider
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenScope
import com.android.systemui.plugins.keyguard.ui.composable.elements.MovableLockscreenElement
import com.android.systemui.res.R
import com.android.systemui.rising.scene.RisingLockscreenKeys
import com.android.systemui.scene.shared.model.Scenes
import com.android.systemui.shade.ShadeDisplayAware
import com.android.systemui.statusbar.notification.domain.interactor.ActiveNotificationsInteractor
import com.android.systemui.statusbar.phone.BiometricUnlockController
import dagger.Lazy
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * The RisingOS lockscreen clock (clock styles and the dynamic clock) as a lockscreen element. The
 * [ClockStyle] view is the one KeyguardClockStyleSection adds to the legacy lockscreen, with the
 * same inputs: notification and media presence, whether the clock may switch layouts, and whether
 * an ambient clock is being dismissed.
 */
@SysUISingleton
class RisingClockStyleElementProvider
@Inject
constructor(
    @param:ShadeDisplayAware private val context: Context,
    private val clockInteractor: RisingLockscreenClockInteractor,
    private val activeNotificationsInteractor: ActiveNotificationsInteractor,
    private val mediaCarouselInteractor: MediaCarouselInteractor,
    private val keyguardTransitionInteractor: KeyguardTransitionInteractor,
    private val biometricUnlockController: Lazy<BiometricUnlockController>,
) : LockscreenElementProvider {
    override val elements: List<MovableLockscreenElement> by lazy { listOf(ClockStyleElement()) }

    private inner class ClockStyleElement : MovableLockscreenElement {
        override val key = RisingLockscreenKeys.ClockStyle
        override val context = this@RisingClockStyleElementProvider.context
        override val source = ElementSource.STANDARD

        @Composable
        override fun LockscreenScope<MovableElementContentScope>.LockscreenElement() {
            val isShown by clockInteractor.isRisingClockShown.collectAsStateWithLifecycle()
            if (!isShown) return

            var clock by remember { mutableStateOf<ClockStyle?>(null) }
            clock?.let { view -> BindClock(view) }

            RisingLockscreenAndroidView(
                factory = { context ->
                    // The clock style layout expects a parent for its layout params.
                    val parent = FrameLayout(context)
                    val view =
                        (LayoutInflater.from(context)
                                .inflate(R.layout.keyguard_clock_style, parent, false) as ClockStyle)
                            .apply {
                                biometricUnlockController =
                                    this@RisingClockStyleElementProvider.biometricUnlockController
                                        .get()
                                setClockSwitchingAllowed(false)
                                clipChildren = false
                                clipToPadding = false
                                addOnAttachStateChangeListener(unclipHostListener)
                                onDynamicClockLayoutChanged = { requestLayout() }
                                layoutParams =
                                    ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.WRAP_CONTENT,
                                    )
                            }
                    clock = view
                    view.onTimeChanged()
                    view
                },
                onRelease = { view ->
                    view.onDynamicClockLayoutChanged = null
                    clock = null
                },
                modifier = Modifier.fillMaxWidth().burnInAware(isClock = true),
            )
        }
    }

    /** Lets a scaled, rotated or full-screen clock draw outside the view that hosts it. */
    private val unclipHostListener =
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) {
                (view.parent as? ViewGroup)?.apply {
                    clipChildren = false
                    clipToPadding = false
                }
            }

            override fun onViewDetachedFromWindow(view: View) {}
        }

    @Composable
    private fun BindClock(clock: ClockStyle) {
        LaunchedEffect(clock) {
            launch {
                combine(isDismissingFrom(KeyguardState.AOD), isDismissingFrom(KeyguardState.DOZING)) {
                        aod,
                        dozing ->
                        aod || dozing
                    }
                    .distinctUntilChanged()
                    .collect { clock.dismissingAmbientClock = it }
            }
            combine(
                    activeNotificationsInteractor.allNotificationsCount,
                    mediaCarouselInteractor.hasActiveMedia,
                    mediaCarouselInteractor.allowMediaOnLockscreen,
                    keyguardTransitionInteractor.currentKeyguardState,
                    keyguardTransitionInteractor.isInTransition,
                ) { notificationCount, hasActiveMedia, allowMediaOnLockscreen, state, transitioning ->
                    val present =
                        notificationCount > 0 || (hasActiveMedia && allowMediaOnLockscreen)
                    present to (state == KeyguardState.LOCKSCREEN && !transitioning)
                }
                .distinctUntilChanged()
                .collect { (present, allowed) ->
                    if (!allowed) clock.setClockSwitchingAllowed(false)
                    clock.setNotificationPresence(present)
                    if (allowed) clock.setClockSwitchingAllowed(true)
                }
        }
    }

    private fun isDismissingFrom(state: KeyguardState) =
        keyguardTransitionInteractor.isInTransition(
            Edge.create(from = state, to = Scenes.Gone),
            Edge.create(from = state, to = KeyguardState.GONE),
        )
}
