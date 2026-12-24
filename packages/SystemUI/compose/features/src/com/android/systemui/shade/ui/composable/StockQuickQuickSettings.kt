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

package com.android.systemui.shade.ui.composable

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.lifecycle.compose.LifecycleStartEffect
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.content.state.TransitionState
import com.android.compose.modifiers.animateContentSizeNoClip
import com.android.compose.modifiers.height
import com.android.compose.modifiers.noOpScrollable
import com.android.compose.modifiers.onUnplaced
import com.android.compose.modifiers.thenIf
import com.android.compose.ui.graphics.ContainerState
import com.android.compose.ui.graphics.drawInContainer
import com.android.systemui.Flags
import com.android.systemui.brightness.ui.compose.ContainerColors
import com.android.systemui.brightness.ui.compose.stock.BrightnessSliderContainer
import com.android.systemui.common.ui.composable.motionDriverOnCoordinates
import com.android.systemui.compose.modifiers.sysuiResTag
import com.android.systemui.headline.shared.StatusBarHeadline
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.media.remedia.ui.compose.Media
import com.android.systemui.media.remedia.ui.compose.MediaPresentationStyle
import com.android.systemui.notifications.ui.composable.rawYSpaceInWindow
import com.android.systemui.notifications.ui.modifier.drawPunchHole
import com.android.systemui.qs.panels.shared.flags.QsLayoutMode
import com.android.systemui.qs.panels.shared.model.QsShadeComponent
import com.android.systemui.qs.panels.shared.model.QsShadeComponentOrdering
import com.android.systemui.qs.panels.ui.compose.stock.QuickQuickSettings
import com.android.systemui.qs.panels.ui.viewmodel.QsShadeComponentsViewModel
import com.android.systemui.qs.shared.ui.QuickSettings
import com.android.systemui.qs.ui.composable.QuickSettingsShade
import com.android.systemui.qs.ui.composable.QuickSettingsShade.systemGestureExclusionInShade
import com.android.systemui.qs.ui.composable.TileRevealFlag
import com.android.systemui.res.R
import com.android.systemui.scene.shared.model.Scenes
import com.android.systemui.shade.ui.viewmodel.ShadeSceneContentViewModel
import com.android.systemui.statusbar.notification.stack.ui.viewmodel.NotificationsPlaceholderViewModel

/**
 * Google's collapsed Quick Settings (QQS) with the media player, above the notifications of the
 * single shade: the "Stock Android" style.
 *
 * @param shadeContainerState the container of the whole shade, in which the media player is drawn
 *   while it is not clipped by the shade.
 * @param visualOffset how far the shade is dragged down past its resting place.
 */
@Composable
internal fun ContentScope.StockQuickQuickSettings(
    viewModel: ShadeSceneContentViewModel,
    notificationsPlaceholderViewModel: NotificationsPlaceholderViewModel,
    shadeContainerState: ContainerState,
    startMargin: Dp,
    scrimCornerRadius: () -> Dp,
    visualOffset: Density.() -> Int,
) {
    val density = LocalDensity.current
    val mediaInRow = viewModel.showMediaInRow

    // Create the QsShadeComponentsViewModel only if layout mode is enabled
    val shadeComponentsViewModel: QsShadeComponentsViewModel? =
        if (QsLayoutMode.isEnabled) {
            rememberViewModel("SingleShade") {
                viewModel.shadeComponentsViewModelFactory.create(isDualShade = false)
            }
        } else {
            null
        }

    val qqsLayoutPaddingBottom = 16.dp
    val qqsHorizontalMargin =
        startMargin + dimensionResource(id = R.dimen.qs_horizontal_margin)
    val drawMediaInContainer by
        remember(layoutState, notificationsPlaceholderViewModel) {
            derivedStateOf {
                val isTransitioning =
                    layoutState.isTransitioning(from = Scenes.Gone, to = Scenes.Shade)
                val isMediaHunActive =
                    StatusBarHeadline.isEnabled &&
                        notificationsPlaceholderViewModel.headsUpMediaAlertViewModel !=
                            null
                isTransitioning && isMediaHunActive
            }
        }
    val qqsViewModel =
        rememberViewModel(traceName = "shade_scene_qqs") {
            viewModel.quickQuickSettingsViewModel.create()
        }
    MediaAndQqsLayout(
        modifier =
            Modifier.element(QuickSettings.Elements.QuickQuickSettingsAndMedia)
                .offset {
                    // Centering offset when the shade is being dragged down.
                    val down = visualOffset().fastCoerceAtLeast(0)
                    IntOffset(x = 0, y = down / 2)
                }
                .padding(bottom = qqsLayoutPaddingBottom)
                .padding(horizontal = qqsHorizontalMargin),
        tiles =
            @Composable {
                // Because the ShadeScene is always composed, we need to manually tell
                // the tiles when they're actually visible and should be listening, just
                // like in the [QuickSettingsContent] Composable.
                var listening by remember { mutableStateOf(false) }
                LifecycleStartEffect(Unit) {
                    listening = true

                    onStopOrDispose { listening = false }
                }
                Box(
                    Modifier.drawPunchHole {
                            notificationsPlaceholderViewModel.singleShadeRoundedRect(
                                with(density) { scrimCornerRadius().toPx() }
                            )
                        }
                        // This no-op scrollable is added here for an odd reason. It's
                        // here plainly to "mark" this compose node as a "scrollable
                        // container" such that child elements within its subtree delay
                        // the appearance of their pressed visual indication. This is
                        // the background highlight and/or "ripple" effect that shows up
                        // when certain elements like buttons or QS tiles are pressed
                        // on. The delay is just long enough to make sure that the user
                        // has enough time to drag down on the shade scene but not so
                        // long that it makes the pressed elements feel unresponsive.
                        .noOpScrollable(orientation = Orientation.Vertical)
                ) {
                    if (viewModel.isQsEnabled) {
                        val enableRevealEffect = TileRevealFlag.isEnabledInSingleShade
                        val revealModifier =
                            if (enableRevealEffect) {
                                val marginBottom =
                                    with(LocalDensity.current) {
                                        QuickSettingsShade.Dimensions.VerticalPadding
                                            .toPx()
                                    }

                                Modifier.motionDriverOnCoordinates("QQSArea") {
                                    val scrimOffset =
                                        viewModel.scrimViewModel.scrimOffset(it)?.y
                                            ?: return@motionDriverOnCoordinates it
                                                .findRootCoordinates()
                                                .size
                                                .height
                                                .toFloat()

                                    scrimOffset - marginBottom
                                }
                            } else {
                                Modifier
                            }

                        QuickQuickSettings(
                            qqsViewModel,
                            listening = { listening },
                            modifier =
                                Modifier.sysuiResTag("quick_qs_panel")
                                    .then(revealModifier),
                            enableRevealEffect = enableRevealEffect,
                        )
                    }
                }
            },
        media = {
            if (isAlwaysComposedContentVisible()) {
                if (viewModel.isQsEnabled && viewModel.showMedia) {
                    val expansion = {
                        if (Flags.mediaComposeCompressedDefaultTransition()) {
                            val state = layoutState.transitionState
                            if (state !is TransitionState.Transition.ChangeScene) {
                                0f
                            } else {
                                when {
                                    state.toScene == Scenes.Shade &&
                                        state.fromScene == Scenes.QuickSettings ->
                                        1f - state.progress

                                    state.fromScene == Scenes.Shade &&
                                        state.toScene == Scenes.QuickSettings ->
                                        state.progress

                                    else -> 0f
                                }
                            }
                        } else {
                            0f
                        }
                    }
                    val mediaModifier =
                        Modifier.thenIf(
                                Flags.mediaComposeCompressedDefaultTransition() &&
                                    mediaInRow
                            ) {
                                Modifier.height {
                                    lerp(
                                            Media.COMPRESSED_HEIGHT,
                                            Media.DEFAULT_HEIGHT,
                                            expansion(),
                                        )
                                        .roundToPx()
                                }
                            }
                            .drawInContainer(
                                state = shadeContainerState,
                                enabled = { drawMediaInContainer },
                            )
                            .drawPunchHole {
                                if (drawMediaInContainer) {
                                    null
                                } else {
                                    notificationsPlaceholderViewModel
                                        .singleShadeRoundedRect(
                                            with(density) {
                                                scrimCornerRadius().toPx()
                                            }
                                        )
                                }
                            }
                            .thenIf(StatusBarHeadline.isEnabled) {
                                Modifier.onPlaced { coordinates ->
                                        if (
                                            notificationsPlaceholderViewModel
                                                .headsUpMediaAlertViewModel != null
                                        ) {
                                            notificationsPlaceholderViewModel
                                                .setShadeMediaBounds(
                                                    coordinates.rawYSpaceInWindow()
                                                )
                                        }
                                    }
                                    .onUnplaced {
                                        notificationsPlaceholderViewModel
                                            .resetShadeMediaBounds()
                                    }
                            }

                    if (StatusBarHeadline.isEnabled) {
                        val isMediaHunActive by
                            remember(notificationsPlaceholderViewModel) {
                                derivedStateOf {
                                    notificationsPlaceholderViewModel
                                        .headsUpMediaAlertViewModel != null
                                }
                            }
                        // Separate width animation from vertical swipe progress.
                        val carouselExpansionTarget by
                            remember(layoutState) {
                                derivedStateOf {
                                    viewModel.carouselExpansionTarget(
                                        transitionState = layoutState.transitionState,
                                        isMediaHunActive = isMediaHunActive,
                                    )
                                }
                            }

                        val carouselExpansionAmount by
                            animateFloatAsState(
                                targetValue = carouselExpansionTarget,
                                label = "MediaCarouselWidthAnimation",
                            )
                        Media(
                            viewModelFactory = viewModel.mediaViewModelFactory,
                            presentationStyle =
                                if (mediaInRow) {
                                    MediaPresentationStyle.Compressed
                                } else {
                                    MediaPresentationStyle.Default
                                },
                            behavior = ShadeSceneContentViewModel.qqsMediaUiBehavior,
                            onDismissed = viewModel::onMediaSwipeToDismiss,
                            modifier = mediaModifier,
                            location = Media.Location.SHADE,
                            expansion = expansion,
                            carouselExpansion = {
                                if (isMediaHunActive) carouselExpansionAmount else 1f
                            },
                            canShowMediaSettings = { false },
                        )
                    } else { // StatusBarHeadline.isEnabled is false
                        Element(
                            key = Media.Elements.MediaCarousel,
                            modifier = mediaModifier,
                        ) {
                            Media(
                                viewModelFactory = viewModel.mediaViewModelFactory,
                                presentationStyle =
                                    if (mediaInRow) {
                                        MediaPresentationStyle.Compressed
                                    } else {
                                        MediaPresentationStyle.Default
                                    },
                                behavior =
                                    ShadeSceneContentViewModel.qqsMediaUiBehavior,
                                onDismissed = viewModel::onMediaSwipeToDismiss,
                                location = Media.Location.SHADE,
                                expansion = expansion,
                                canShowMediaSettings = { false },
                            )
                        }
                    }
                }
            } else { // isAlwaysComposedContentVisible() is false
                // Add an empty box when QQS content is not visible to keep the same
                // number of elements.
                Box(modifier = Modifier)
            }
        },
        brightness =
            @Composable {
                if (viewModel.isQsEnabled && qqsViewModel.isBrightnessSliderVisible) {
                    // Shared with the QS slider so that it morphs with the shade.
                    Element(
                        key = QuickSettings.Elements.BrightnessSlider,
                        modifier = Modifier,
                    ) {
                        Box(
                            Modifier.systemGestureExclusionInShade(
                                enabled = {
                                    layoutState.transitionState is TransitionState.Idle
                                }
                            )
                        ) {
                            BrightnessSliderContainer(
                                viewModel = qqsViewModel.brightnessSliderViewModel,
                                containerColors =
                                    ContainerColors(
                                        Color.Transparent,
                                        ContainerColors.defaultContainerColor,
                                    ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
        ordering = shadeComponentsViewModel?.qsShadeComponents,
        mediaInRow = mediaInRow,
        isBrightnessAtBottom = qqsViewModel.isBrightnessSliderAtBottom,
    )
}

@Composable
private fun MediaAndQqsLayout(
    tiles: @Composable () -> Unit,
    media: @Composable () -> Unit,
    brightness: @Composable () -> Unit,
    ordering: QsShadeComponentOrdering?,
    mediaInRow: Boolean,
    isBrightnessAtBottom: Boolean,
    modifier: Modifier = Modifier,
) {
    val modifierAnimated =
        modifier.animateContentSizeNoClip(MaterialTheme.motionScheme.defaultSpatialSpec())
    Column(modifier = modifierAnimated, verticalArrangement = spacedBy(16.dp)) {
        // ordering is null if layout mode is off
        if (!mediaInRow && ordering != null) {
            ordering.elements.forEach {
                when (it) {
                    QsShadeComponent.MEDIA -> media()
                    QsShadeComponent.TILES_GRID -> tiles()
                    QsShadeComponent.BRIGHTNESS -> brightness()
                }
            }
        } else {
            if (!isBrightnessAtBottom) {
                brightness()
            }
            if (mediaInRow) {
                Row(
                    horizontalArrangement =
                        if (Flags.mediaComposeCompressedDefaultTransition()) {
                            spacedBy(QuickSettingsShade.Dimensions.HorizontalPadding)
                        } else {
                            spacedBy(dimensionResource(R.dimen.qs_stock_tile_margin))
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) { tiles() }
                    Box(modifier = Modifier.weight(1f)) { media() }
                }
            } else {
                tiles()
                media()
            }
            if (isBrightnessAtBottom) {
                brightness()
            }
        }
    }
}
