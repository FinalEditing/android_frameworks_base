/*
 * Copyright (C) 2023 The Android Open Source Project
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

package com.android.systemui.qs.ui.composable

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.UserAction
import com.android.compose.animation.scene.UserActionResult
import com.android.compose.gesture.gesturesDisabled
import com.android.compose.lifecycle.LaunchedEffectWithLifecycle
import com.android.compose.modifiers.padding
import com.android.compose.modifiers.thenIf
import com.android.internal.jank.InteractionJankMonitor
import com.android.systemui.Flags
import com.android.systemui.blur.ui.composable.blur
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.lifecycle.ExclusiveActivatable
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.notifications.ui.composable.HeadsUpPlaceholder
import com.android.systemui.notifications.ui.composable.ScrollingNotificationPanel
import com.android.systemui.notifications.ui.composable.StackPlaceholder
import com.android.systemui.qs.shared.ui.QuickSettings
import com.android.systemui.qs.ui.viewmodel.QuickSettingsSceneContentViewModel
import com.android.systemui.qs.ui.viewmodel.QuickSettingsUserActionsViewModel
import com.android.systemui.res.R
import com.android.systemui.rising.scene.qs.RisingQsStyle
import com.android.systemui.rising.scene.qs.RisingQsStyleViewModel
import com.android.systemui.rising.scene.qs.RisingQuickSettings
import com.android.systemui.rising.scene.shade.isShadeTinted
import com.android.systemui.scene.session.ui.composable.SaveableSession
import com.android.systemui.scene.shared.model.Scenes
import com.android.systemui.scene.ui.composable.Scene
import com.android.systemui.scene.ui.composable.ShadeDimens
import com.android.systemui.shade.ui.composable.ShadePanelScrim
import com.android.systemui.shade.ui.viewmodel.ShadeHeaderViewModel
import com.android.systemui.statusbar.notification.stack.ui.view.NotificationScrollView
import com.android.systemui.statusbar.notification.stack.ui.viewmodel.NotificationsPlaceholderViewModel
import dagger.Lazy
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/** The Quick Settings (AKA "QS") scene shows the quick setting tiles. */
@SysUISingleton
class QuickSettingsScene
@Inject
constructor(
    private val shadeSession: SaveableSession,
    private val notificationStackScrollView: Lazy<NotificationScrollView>,
    private val notificationsPlaceholderViewModelFactory: NotificationsPlaceholderViewModel.Factory,
    private val actionsViewModelFactory: QuickSettingsUserActionsViewModel.Factory,
    private val contentViewModelFactory: QuickSettingsSceneContentViewModel.Factory,
    private val jankMonitor: InteractionJankMonitor,
    private val risingQsStyleViewModel: RisingQsStyleViewModel,
) : ExclusiveActivatable(), Scene {
    override val key = Scenes.QuickSettings

    private val actionsViewModel: QuickSettingsUserActionsViewModel by lazy {
        actionsViewModelFactory.create()
    }

    override val userActions: Flow<Map<UserAction, UserActionResult>> =
        risingQsStyleViewModel.sceneQsHost.quickSettingsActions(actionsViewModel.actions)
    override val userActionsInitialized = actionsViewModel.actionsInitialized

    override val alwaysCompose: Boolean = true

    override suspend fun onActivated() {
        actionsViewModel.activate()
    }

    @Composable
    override fun ContentScope.Content(modifier: Modifier) {
        val viewModel =
            rememberViewModel("QuickSettingsScene-viewModel") { contentViewModelFactory.create() }
        val notificationsPlaceholderViewModel =
            rememberViewModel("QuickSettingsScene-notifPlaceholderViewModel") {
                notificationsPlaceholderViewModelFactory.create(Scenes.QuickSettings)
            }
        val brightnessMirrorShowing =
            viewModel.qsContainerViewModel.brightnessSliderViewModel.showMirror
        val contentAlpha by
            animateFloatAsState(
                targetValue = if (brightnessMirrorShowing) 0f else 1f,
                label = "alphaAnimationBrightnessMirrorContentHiding",
            )

        LaunchedEffectWithLifecycle(key1 = Unit) {
            try {
                snapshotFlow { contentAlpha }
                    .collect { notificationsPlaceholderViewModel.setAlphaForBrightnessMirror(it) }
            } finally {
                notificationsPlaceholderViewModel.setAlphaForBrightnessMirror(1f)
            }
        }

        LaunchedEffectWithLifecycle(key1 = Unit) { viewModel.detectShadeModeChanges() }

        QuickSettingsScene(
            notificationStackScrollView = notificationStackScrollView.get(),
            viewModel = viewModel,
            headerViewModel = viewModel.qsContainerViewModel.shadeHeaderViewModel,
            notificationsPlaceholderViewModel = notificationsPlaceholderViewModel,
            modifier =
                modifier
                    .graphicsLayer { alpha = contentAlpha }
                    .thenIf(brightnessMirrorShowing) { Modifier.gesturesDisabled() },
            shadeSession = shadeSession,
            jankMonitor = jankMonitor,
            risingQsStyleViewModel = risingQsStyleViewModel,
        )
    }
}

@Composable
private fun ContentScope.QuickSettingsScene(
    notificationStackScrollView: NotificationScrollView,
    viewModel: QuickSettingsSceneContentViewModel,
    headerViewModel: ShadeHeaderViewModel,
    notificationsPlaceholderViewModel: NotificationsPlaceholderViewModel,
    modifier: Modifier = Modifier,
    shadeSession: SaveableSession,
    jankMonitor: InteractionJankMonitor,
    risingQsStyleViewModel: RisingQsStyleViewModel,
) {
    val targetBlur by
        remember(layoutState) {
            derivedStateOf { viewModel.calculateBlur(layoutState.transitionState) }
        }
    val animatedBlurRadiusPx: Float by
        animateFloatAsState(targetValue = targetBlur, label = "QS-blurRadius")

    Box(modifier.fillMaxSize().blur("QS-scene") { animatedBlurRadiusPx }) {
        // This is the background for the whole scene, as the elements don't necessarily provide
        // a background that extends to the edges.
        ShadePanelScrim(viewModel.isTransparencyEnabled)
        if (risingQsStyleViewModel.style == RisingQsStyle.Stock) {
            StockQuickSettings(
                viewModel = viewModel,
                headerViewModel = headerViewModel,
                notificationsPlaceholderViewModel = notificationsPlaceholderViewModel,
            )
        } else {
            RisingQuickSettings(
                viewModel = viewModel,
                headerViewModel = headerViewModel,
                notificationsPlaceholderViewModel = notificationsPlaceholderViewModel,
                host = risingQsStyleViewModel.sceneQsHost,
            )
        }

        val shadeHorizontalPadding =
            if (Flags.unifiedShadeDimensions()) {
                ShadeDimens.QuickSettings.contentPaddingHorizontal
            } else {
                dimensionResource(id = R.dimen.notification_panel_margin_horizontal)
            }

        HeadsUpPlaceholder(
            tag = "QSScene",
            stackScrollView = notificationStackScrollView,
            viewModel = notificationsPlaceholderViewModel,
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .then(
                        if (Flags.unifiedShadeDimensions()) {
                            Modifier.padding(
                                bottom = ShadeDimens.QuickSettings.contentPaddingBottom
                            )
                        } else {
                            Modifier.navigationBarsPadding()
                        }
                    )
                    .padding(horizontal = shadeHorizontalPadding),
        )

        // RisingOS: during a sideways swipe the list belongs to the Shade scene, else it would also
        // move down to its place in this scene.
        val isPanelSwipe by
            remember(layoutState) {
                derivedStateOf {
                    risingQsStyleViewModel.sceneQsHost.isPanelSwipe(layoutState.transitionState)
                }
            }
        if (isAlwaysComposedContentVisible() && !isPanelSwipe) {
            val windowInfo = LocalWindowInfo.current
            val screenHeightDp = windowInfo.containerDpSize.height
            val screenHeightPx = windowInfo.containerSize.height

            /**
             * The minimum possible value for the top of the notification stack. In other words: how
             * high is the notification stack allowed to get when the scene is at rest. It may still
             * be translated farther upwards by a transition animation but, at rest, the top edge of
             * its bounds must be limited to be at or below this value.
             *
             * A 1 pixel is added to compensate for any kind of rounding errors to make sure 100%
             * that the notification stack is entirely "below" the entire screen.
             */
            val minNotificationStackTop = screenHeightPx + 1
            val shadeDimensions =
                if (Flags.unifiedShadeDimensions()) {
                    ShadeDimens.QuickSettings
                } else {
                    null
                }
            val paddingTop =
                shadeDimensions?.contentPaddingTop
                    ?: dimensionResource(id = R.dimen.notification_side_paddings_single)
            val navigationBarsPaddings = WindowInsets.navigationBars.asPaddingValues()
            val paddingBottom: () -> Dp =
                if (shadeDimensions != null) {
                    { shadeDimensions.contentPaddingBottom }
                } else {
                    { navigationBarsPaddings.calculateBottomPadding() }
                }

            ScrollingNotificationPanel(
                tag = "QSScene",
                shadeSession = shadeSession,
                stackScrollView = notificationStackScrollView,
                viewModel = notificationsPlaceholderViewModel,
                jankMonitor = jankMonitor,
                isScrimTinted = isShadeTinted(viewModel.isTransparencyEnabled),
                shouldFillMaxHeight = true,
                stackTopPadding = { paddingTop.roundToPx() },
                stackBottomPadding = { paddingBottom().roundToPx() },
                isActivated = false,
                modifier =
                    Modifier.semantics { hideFromAccessibility() }
                        .fillMaxWidth()
                        // Match the screen height with the scrim, so it covers the whole screen,
                        // when the stack "passes by" during the QS -> Gone transition.
                        .height(screenHeightDp)
                        .offset { IntOffset(x = 0, y = minNotificationStackTop) }
                        .padding(horizontal = shadeHorizontalPadding),
                scrollableContent = {
                    StackPlaceholder(
                        tag = "QSScene",
                        viewModel = notificationsPlaceholderViewModel,
                        stackScrollView = notificationStackScrollView,
                    )
                },
            )
        }
    }
}
