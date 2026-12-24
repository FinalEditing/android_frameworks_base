/*
 * Copyright (C) 2026 The Android Open Source Project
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

import androidx.compose.animation.core.tween
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.clipScrollableContainer
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.window.core.layout.WindowSizeClass
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.SceneKey
import com.android.compose.animation.scene.animateContentFloatAsState
import com.android.compose.animation.scene.content.state.TransitionState
import com.android.compose.animation.scene.rememberMutableSceneTransitionLayoutState
import com.android.compose.animation.scene.transitions
import com.android.compose.lifecycle.DisposableEffectWithLifecycle
import com.android.compose.lifecycle.LaunchedEffectWithLifecycle
import com.android.compose.modifiers.padding
import com.android.compose.modifiers.thenIf
import com.android.compose.windowsizeclass.LocalWindowSizeClass
import com.android.systemui.Flags
import com.android.systemui.common.ui.compose.windowinsets.CutoutLocation
import com.android.systemui.common.ui.compose.windowinsets.LocalDisplayCutout
import com.android.systemui.compose.modifiers.sysuiResTag
import com.android.systemui.notifications.ui.modifier.drawPunchHole
import com.android.systemui.qs.composefragment.ui.GridAnchor
import com.android.systemui.qs.footer.ui.compose.stock.FooterActionsWithAnimatedVisibility
import com.android.systemui.qs.panels.ui.compose.EditMode
import com.android.systemui.qs.shared.ui.QuickSettings
import com.android.systemui.qs.ui.composable.StockQuickSettingsScenes.Edit
import com.android.systemui.qs.ui.composable.StockQuickSettingsScenes.QS
import com.android.systemui.qs.ui.viewmodel.QuickSettingsSceneContentViewModel
import com.android.systemui.res.R
import com.android.systemui.scene.shared.model.Scenes
import com.android.systemui.scene.ui.composable.ShadeDimens
import com.android.systemui.shade.ui.composable.CollapsedShadeHeader
import com.android.systemui.shade.ui.composable.ExpandedShadeHeader
import com.android.systemui.shade.ui.viewmodel.ShadeHeaderViewModel
import com.android.systemui.statusbar.notification.stack.ui.viewmodel.NotificationsPlaceholderViewModel

internal object StockQuickSettingsScenes {
    val QS = SceneKey("QuickSettingsMainPanel")
    val Edit = SceneKey("QuickSettingsEditPanel")

    private const val EDIT_MODE_TIME_MILLIS = 500

    val transitions = transitions {
        from(QS, Edit) {
            spec = tween(durationMillis = EDIT_MODE_TIME_MILLIS)
            fractionRange(start = 0.5f) { fade(Edit.rootElementKey) }
            fractionRange(end = 0.5f) { fade(QS.rootElementKey) }
        }
    }
}

/**
 * Google's expanded Quick Settings and its edit mode, in the Quick Settings scene of the single
 * shade: the "Stock Android" style.
 */
@Composable
internal fun ContentScope.StockQuickSettings(
    viewModel: QuickSettingsSceneContentViewModel,
    headerViewModel: ShadeHeaderViewModel,
    notificationsPlaceholderViewModel: NotificationsPlaceholderViewModel,
) {
    val density = LocalDensity.current
    val isTransitioningFromQuickSettingsToShade: Boolean by
        remember(layoutState) {
            derivedStateOf {
                isTransitioningFromQuickSettingsToShade(
                    layoutState.transitionState,
                    layoutState.currentTransition,
                )
            }
        }

    val sceneState =
        rememberMutableSceneTransitionLayoutState(
            initialScene =
                remember { if (viewModel.qsContainerViewModel.isEditing) Edit else QS },
            transitions = StockQuickSettingsScenes.transitions,
        )

    val coroutineScope = rememberCoroutineScope()

    DisposableEffectWithLifecycle(key1 = viewModel, key2 = sceneState) {
        onDispose {
            viewModel.qsContainerViewModel.editModeViewModel.stopEditing()
            sceneState.snapTo(QS)
        }
    }

    LaunchedEffectWithLifecycle(
        key1 = sceneState,
        key2 = viewModel.qsContainerViewModel.isEditing,
        key3 = coroutineScope,
    ) {
        if (viewModel.qsContainerViewModel.isEditing) {
            sceneState.setTargetScene(Edit, coroutineScope)
        } else {
            sceneState.setTargetScene(QS, coroutineScope)
        }
    }
    val scrimCornerRadiusPx =
        with(density) { dimensionResource(R.dimen.notification_scrim_corner_radius).toPx() }
    NestedSceneTransitionLayout(
        state = sceneState,
        debugName = "QuickSettingsScene",
        modifier =
            Modifier.fillMaxSize().drawPunchHole {
                notificationsPlaceholderViewModel.singleShadeRoundedRect(scrimCornerRadiusPx)
            },
    ) {
        scene(QS) {
            Element(QS.rootElementKey, Modifier) {
                StockQuickSettingsContent(
                    Modifier,
                    viewModel,
                    headerViewModel,
                    this@StockQuickSettings.verticalOverscrollEffect,
                    { isTransitioningFromQuickSettingsToShade },
                )
            }
        }

        scene(Edit) {
            Element(Edit.rootElementKey, Modifier) {
                GridAnchor()
                EditMode(
                    viewModel.qsContainerViewModel.editModeViewModel,
                    Modifier.testTag("edit_mode_scene")
                        // Apply horizontal display cutout padding to cover landscape mode.
                        .windowInsetsPadding(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                        )
                        .padding(horizontal = QuickSettingsShade.Dimensions.HorizontalPadding)
                        .padding(
                            top = with(density) { headerViewModel.statusBarHeightPx.toDp() }
                        ),
                )
            }
        }
    }
}

@Composable
private fun ContentScope.StockQuickSettingsContent(
    modifier: Modifier = Modifier,
    viewModel: QuickSettingsSceneContentViewModel,
    headerViewModel: ShadeHeaderViewModel,
    verticalOverscrollEffect: OverscrollEffect,
    isTransitioningFromQuickSettingsToShade: () -> Boolean,
) {
    val cutoutLocation = LocalDisplayCutout.current().location

    val shadeHorizontalPadding =
        if (Flags.unifiedShadeDimensions()) {
            ShadeDimens.QuickSettings.contentPaddingHorizontal
        } else {
            dimensionResource(id = R.dimen.notification_panel_margin_horizontal)
        }

    val shadeDimensions =
        if (Flags.unifiedShadeDimensions()) {
            ShadeDimens.QuickSettings
        } else {
            null
        }
    val navigationBarsPaddings = WindowInsets.navigationBars.asPaddingValues()
    val paddingBottomPx: Density.() -> Int =
        if (shadeDimensions != null) {
            { shadeDimensions.contentPaddingBottom.roundToPx() }
        } else {
            { navigationBarsPaddings.calculateBottomPadding().roundToPx() }
        }

    Box(
        modifier =
            modifier.fillMaxSize().thenIf(cutoutLocation != CutoutLocation.CENTER) {
                Modifier.displayCutoutPadding()
            }
    ) {
        val lifecycleOwner = LocalLifecycleOwner.current
        val footerActionsViewModel =
            remember(lifecycleOwner, viewModel) {
                viewModel.getFooterActionsViewModel(lifecycleOwner)
            }
        animateContentFloatAsState(value = 1f, key = QuickSettings.SharedValues.TilesSquishiness)

        // ############## SCROLLING ################

        val scrollState = rememberScrollState()
        // When animating into the scene, we don't want it to be able to scroll, as it could mess
        // up with the expansion animation.
        val isScrollable by remember {
            derivedStateOf {
                layoutState.isIdle(Scenes.QuickSettings) ||
                    layoutState.isTransitioning(from = Scenes.QuickSettings)
            }
        }

        LaunchedEffectWithLifecycle(isScrollable) {
            if (!isScrollable) {
                scrollState.scrollTo(0)
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier =
                Modifier.fillMaxSize()
                    .overscroll(verticalOverscrollEffect)
                    .padding(bottom = paddingBottomPx),
        ) {
            Box(modifier = Modifier.fillMaxSize().weight(1f)) {
                Column(
                    modifier =
                        Modifier.disableSwipesWhenScrolling()
                            .verticalScroll(scrollState, enabled = isScrollable)
                            .clipScrollableContainer(Orientation.Horizontal)
                            .fillMaxWidth()
                            .wrapContentHeight(unbounded = true)
                            .align(Alignment.TopCenter)
                            .sysuiResTag("expanded_qs_scroll_view")
                ) {
                    with(LocalWindowSizeClass.current) {
                        when {
                            isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND) ->
                                CollapsedShadeHeader(
                                    viewModel = headerViewModel,
                                    isSplitShade = false,
                                )
                            else ->
                                ExpandedShadeHeader(
                                    viewModel = headerViewModel,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    QuickSettingsContent(
                        viewModel = viewModel.qsContainerViewModel,
                        mediaInRow = viewModel.qsContainerViewModel.showMediaInRow,
                        isTransitioningFromQuickSettingsToShade =
                            isTransitioningFromQuickSettingsToShade,
                        modifier = Modifier.padding(horizontal = shadeHorizontalPadding),
                    )
                }
            }

            FooterActionsWithAnimatedVisibility(
                viewModel = footerActionsViewModel,
                isCustomizing = false,
                customizingAnimationDuration = 0,
                modifier =
                    Modifier.align(Alignment.CenterHorizontally)
                        .sysuiResTag("qs_footer_actions")
                        .padding(horizontal = shadeHorizontalPadding),
            )
        }
    }
}

private fun isTransitioningFromQuickSettingsToShade(
    transitionState: TransitionState,
    currentTransition: TransitionState.Transition?,
): Boolean {
    return transitionState.isTransitioning(from = Scenes.QuickSettings, to = Scenes.Shade) &&
        currentTransition?.progress?.let { it in 0f..0.5f } == true
}
