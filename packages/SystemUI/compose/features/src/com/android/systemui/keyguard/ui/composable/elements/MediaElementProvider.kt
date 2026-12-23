/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.systemui.keyguard.ui.composable.elements

import android.content.Context
import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import com.android.compose.animation.scene.ElementContentScope
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.keyguard.ui.viewmodel.KeyguardMediaViewModel
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.media.ui.compose.MiniPlayerCompact
import com.android.systemui.media.ui.viewmodel.MiniPlayerViewModel
import com.android.systemui.statusbar.notification.stack.rising.RisingStacksController
import com.android.systemui.plugins.keyguard.ui.composable.elements.BaseLockscreenElement.ElementSource
import com.android.systemui.media.remedia.ui.compose.LockscreenMedia
import com.android.systemui.media.remedia.ui.compose.Media
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElement
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElementKeys
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElementProvider
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenScope
import com.android.systemui.shade.ShadeDisplayAware
import com.android.systemui.res.R
import com.android.systemui.statusbar.notification.stack.NotificationStackScrollLayout
import javax.inject.Inject
import kotlin.collections.List

@SysUISingleton
class MediaElementProvider
@Inject
constructor(
    @param:ShadeDisplayAware private val context: Context,
    private val mediaViewModelFactory: KeyguardMediaViewModel.Factory,
    private val miniPlayerViewModelFactory: MiniPlayerViewModel.Factory,
    private val risingStacksController: RisingStacksController,
) : LockscreenElementProvider {
    override val elements: List<LockscreenElement> by lazy { listOf(MediaCarouselElement()) }
    private var lastOrientation: Int = Configuration.ORIENTATION_UNDEFINED

    private inner class MediaCarouselElement : LockscreenElement {
        override val key = LockscreenElementKeys.MediaCarousel
        override val context = this@MediaElementProvider.context
        override val source = ElementSource.STANDARD

        @Composable
        override fun LockscreenScope<ElementContentScope>.LockscreenElement() {
            val viewModel =
                rememberViewModel("MediaCarouselElement") { mediaViewModelFactory.create() }

            val currentOrientation = LocalConfiguration.current.orientation
            val isOrientationChanged =
                remember(currentOrientation, viewModel.isDozing) {
                    val changed =
                        !viewModel.isDozing &&
                            lastOrientation != Configuration.ORIENTATION_UNDEFINED &&
                            lastOrientation != currentOrientation
                    lastOrientation = currentOrientation
                    changed
                }

            val root = LocalView.current.rootView
            val mediaVisible =
                viewModel.isMediaVisible && !viewModel.isCoveredByNotificationPreview
            DisposableEffect(root, mediaVisible) {
                fun updateStacks(visible: Boolean) {
                    root.setTag(R.id.rising_stacks_media_visible, visible)
                    root.findViewById<NotificationStackScrollLayout>(R.id.notification_stack_scroller)
                        ?.onRisingStacksMediaVisibilityChanged()
                }
                updateStacks(mediaVisible)
                onDispose { updateStacks(false) }
            }
            AnimatedVisibility(
                mediaVisible,
                enter =
                    if (!isOrientationChanged) {
                        expandVertically(expandFrom = Alignment.Top)
                    } else {
                        EnterTransition.None
                    },
                exit = fadeOut(),
            ) {
                val stacksEnabled by risingStacksController.isEnabled.collectAsStateWithLifecycle()
                if (stacksEnabled) {
                    val miniPlayer = rememberViewModel("MiniPlayerStacks") {
                        miniPlayerViewModelFactory.create()
                    }
                    MiniPlayerCompact(viewModel = miniPlayer, compact = true,
                        notificationAppearance = true, modifier = Modifier.fillMaxWidth())
                } else contentScope.Element(
                    key = Media.Elements.MediaCarousel,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    LockscreenMedia(
                        viewModelFactory = viewModel.mediaViewModelFactory,
                        lockscreenViewModel = viewModel.lockscreenMediaViewModel,
                        behavior = viewModel.mediaUiBehavior,
                        onDismissed = viewModel::onSwipeToDismiss,
                    )
                }
            }
        }
    }
}
