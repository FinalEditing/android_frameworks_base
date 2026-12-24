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

package com.android.systemui.rising.scene.qs

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.PlatformSliderDefaults
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.content.state.TransitionState
import com.android.compose.gesture.gesturesDisabled
import com.android.compose.lifecycle.DisposableEffectWithLifecycle
import com.android.compose.lifecycle.LaunchedEffectWithLifecycle
import com.android.compose.modifiers.thenIf
import com.android.compose.theme.LocalAndroidColorScheme
import com.android.systemui.Flags
import com.android.systemui.blur.ui.composable.blur
import com.android.systemui.brightness.ui.compose.BrightnessSliderContainer
import com.android.systemui.brightness.ui.compose.ContainerColors
import com.android.systemui.compose.modifiers.sysuiResTag
import com.android.systemui.development.ui.compose.BuildNumber
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.media.remedia.ui.compose.Media
import com.android.systemui.media.remedia.ui.compose.MediaPresentationStyle
import com.android.systemui.notifications.ui.composable.SnoozableHeadsUpPlaceholder
import com.android.systemui.qs.flags.QsDetailedView
import com.android.systemui.qs.panels.ui.compose.TileDetails
import com.android.systemui.qs.panels.ui.compose.toolbar.Toolbar
import com.android.systemui.qs.ui.composable.NightLightButton
import com.android.systemui.qs.ui.composable.QuickSettingsShade
import com.android.systemui.qs.ui.composable.QuickSettingsShade.systemGestureExclusionInShade
import com.android.systemui.qs.ui.composable.VerticalSeparator
import com.android.systemui.qs.ui.viewmodel.QuickSettingsContainerViewModel
import com.android.systemui.qs.ui.viewmodel.QuickSettingsShadeOverlayContentViewModel
import com.android.systemui.res.R
import com.android.systemui.scene.shared.model.Overlays
import com.android.systemui.scene.ui.composable.OverlayPanel
import com.android.systemui.scene.ui.composable.ShadeDimens
import com.android.systemui.shade.ui.composable.ChipHighlightModel
import com.android.systemui.shade.ui.composable.OverlayShadeHeader
import com.android.systemui.shade.ui.composable.QuickSettingsOverlayHeader
import com.android.systemui.shade.ui.composable.QuickSettingsOverlayPrivacyChip
import com.android.systemui.statusbar.notification.stack.shared.model.ShadeScrimBounds
import com.android.systemui.statusbar.notification.stack.shared.model.ShadeScrimShape
import com.android.systemui.statusbar.notification.stack.ui.view.NotificationScrollView
import com.android.systemui.statusbar.notification.stack.ui.viewmodel.NotificationsPlaceholderViewModel
import com.android.systemui.volume.panel.component.volume.ui.composable.VolumeSlider
import com.android.systemui.volume.panel.component.volume.ui.composable.VolumeSliderDimensions
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * The Quick Settings panel of Dual Shade ("split") in the OneUI style: the look of Google's panel
 * (header, toolbar, brightness, volume and media) with the tiles, the icons and the editor of the
 * OneUI style. Google's own panel is in QuickSettingsShadeOverlay.kt and is not used here.
 */
@Composable
internal fun ContentScope.RisingOneUiQuickSettingsShade(
    contentViewModelFactory: QuickSettingsShadeOverlayContentViewModel.Factory,
    containerViewModelFactory: QuickSettingsContainerViewModel.Factory,
    styleViewModel: RisingQsStyleViewModel,
    notificationStackScrollView: NotificationScrollView,
    notificationsPlaceholderViewModelFactory: NotificationsPlaceholderViewModel.Factory,
    modifier: Modifier = Modifier,
) {
    val coroutineScope = rememberCoroutineScope()
    val contentViewModel =
        rememberViewModel("QuickSettingsShadeOverlayContent", key = coroutineScope) {
            contentViewModelFactory.create(coroutineScope)
        }
    val useBrightnessMirrorInOverlay =
        LocalResources.current.getBoolean(R.bool.config_useBrightnessMirrorInOverlay)
    val quickSettingsContainerViewModel =
        rememberViewModel("QuickSettingsShadeOverlayContainer") {
            containerViewModelFactory.create(
                supportsBrightnessMirroring = useBrightnessMirrorInOverlay
            )
        }
    val hunPlaceholderViewModel =
        rememberViewModel("QuickSettingsShadeOverlayPlaceholder") {
            notificationsPlaceholderViewModelFactory.create(Overlays.QuickSettingsShade)
        }

    val showBrightnessMirror =
        quickSettingsContainerViewModel.brightnessSliderViewModel.showMirror
    val contentAlphaFromBrightnessMirror by
        animateFloatAsState(if (showBrightnessMirror) 0f else 1f)

    val targetBlurRadiusPx: Float by
        remember(layoutState) {
            derivedStateOf {
                contentViewModel.calculateTargetBlurRadius(layoutState.transitionState)
            }
        }
    val animatedBlurRadiusPx: Float by
        animateFloatAsState(targetValue = targetBlurRadiusPx, label = "NSOverlay-blurRadius")

    // Set the bounds to null when the QuickSettings overlay disappears.
    DisposableEffectWithLifecycle(Unit) {
        onDispose {
            contentViewModel.onPanelShapeInWindowChanged(null)
            contentViewModel.onShadeOverlayBoundsChanged(null)
        }
    }

    DisposableEffectWithLifecycle(contentViewModel.isDualShade) {
        // If Dual Shade got disabled while this overlay was shown, the overlay should be
        // replaced. This can happen when the device is folded.
        contentViewModel.replaceOverlayIfStale()

        onDispose {}
    }

    val shadeDimensions =
        if (Flags.unifiedShadeDimensions()) ShadeDimens.QuickSettings else null

    // The editors have no background, so nothing may show through them.
    val isPanelCovered = isRisingOneUiPanelCovered(styleViewModel)
    val panelAlpha by
        animateFloatAsState(
            targetValue = if (isPanelCovered) 0f else 1f,
            label = "RisingOneUiPanelAlpha",
        )
    val coveredPanelModifier =
        Modifier.graphicsLayer { alpha = panelAlpha }
            .thenIf(isPanelCovered) { Modifier.gesturesDisabled() }

    Box(
        modifier =
            modifier
                .graphicsLayer { alpha = contentAlphaFromBrightnessMirror }
                .blur("QS-Overlay") { animatedBlurRadiusPx }
                .thenIf(showBrightnessMirror) { Modifier.gesturesDisabled() }
    ) {
        OverlayPanel(
            panelElement = QuickSettingsShade.Elements.Panel,
            alignmentOnWideScreens = Alignment.End,
            statusBarHeightPx = contentViewModel.statusBarHeightPx,
            dimensions = shadeDimensions,
            enableTransparency = contentViewModel.isTransparencyEnabled,
            addShadow = contentViewModel.addShadow,
            onScrimClicked = contentViewModel::onScrimClicked,
            onBackgroundPlaced = { bounds, topRadius, bottomRadius ->
                contentViewModel.onShadeOverlayBoundsChanged(bounds)
                contentViewModel.onPanelShapeInWindowChanged(
                    ShadeScrimShape(
                        bounds = ShadeScrimBounds(bounds),
                        topRadius = topRadius.roundToInt(),
                        bottomRadius = bottomRadius.roundToInt(),
                    )
                )
            },
            header = {
                if (contentViewModel.showHeader) {
                    val headerViewModel = quickSettingsContainerViewModel.shadeHeaderViewModel
                    OverlayShadeHeader(
                        viewModel = headerViewModel,
                        notificationsHighlight = headerViewModel.inactiveChipHighlight,
                        quickSettingsHighlight = ChipHighlightModel.Strong,
                        showClock = true,
                        modifier =
                            coveredPanelModifier.element(QuickSettingsShade.Elements.StatusBar),
                    )
                }
            },
            panelModifier = coveredPanelModifier,
        ) {
            RisingOneUiShadeContainer(
                contentViewModel = contentViewModel,
                containerViewModel = quickSettingsContainerViewModel,
                styleViewModel = styleViewModel,
            )
        }
        RisingOneUiQuickSettingsEditors(
            containerViewModel = quickSettingsContainerViewModel,
            styleViewModel = styleViewModel,
            modifier = Modifier.disableSwipesWhenScrolling(),
        )
        DisposableEffectWithLifecycle(Unit) { onDispose { styleViewModel.stopEditing() } }
        SnoozableHeadsUpPlaceholder(
            tag = "QSShadeOverlay",
            stackScrollView = notificationStackScrollView,
            viewModel = hunPlaceholderViewModel,
        )
    }
}

@Composable
private fun ContentScope.RisingOneUiShadeContainer(
    contentViewModel: QuickSettingsShadeOverlayContentViewModel,
    containerViewModel: QuickSettingsContainerViewModel,
    styleViewModel: RisingQsStyleViewModel,
    modifier: Modifier = Modifier,
) {
    val tileDetails =
        if (QsDetailedView.isEnabled) {
            containerViewModel.detailsViewModel.activeTileDetails
        } else {
            null
        }

    val accessibilityTitle =
        tileDetails?.title ?: stringResource(R.string.accessibility_desc_quick_settings)

    val focusRequester = remember { FocusRequester() }

    LaunchedEffectWithLifecycle(focusRequester) {
        // Request focus on the content container without user interaction so that the user
        // can press the tab key once to enter the quick settings area. Without this line, the
        // user has to tab through unrelated views of the higher view hierarchy level.
        focusRequester.requestFocus()
    }

    var currentHeight by remember { mutableIntStateOf(0) }

    val showTileDetails = tileDetails != null

    LaunchedEffectWithLifecycle(Unit) { contentViewModel.detectIsShadeTouchable() }

    val fadeInDelay =
        LocalResources.current.getInteger(
            R.integer.quick_settings_shade_overlay_content_transition_fade_in_delay
        )
    val fadeInDuration =
        LocalResources.current.getInteger(
            R.integer.quick_settings_shade_overlay_content_transition_fade_in_duration
        )
    val fadeOutDuration =
        LocalResources.current.getInteger(
            R.integer.quick_settings_shade_overlay_content_transition_fade_out_duration
        )

    val animatedTransitionState = remember { SeekableTransitionState(showTileDetails) }
    val contentTransition =
        rememberTransition(animatedTransitionState, "QuickSettingsContentTransition")
    LaunchedEffectWithLifecycle(showTileDetails) {
        animatedTransitionState.animateTo(showTileDetails)
    }

    val coroutineScope = rememberCoroutineScope()
    DisposableEffectWithLifecycle(Unit) {
        // Since the content is always composed, reset any pending animations when this content
        // becomes invisible. Otherwise, the animation may get paused and resumed when this overlay
        // becomes visible again.
        onDispose {
            coroutineScope.launch { animatedTransitionState.snapTo(false) }
        }
    }

    contentTransition.AnimatedContent(
        modifier =
            modifier
                .focusRequester(focusRequester)
                .focusable()
                .onLayoutRectChanged { currentHeight = it.height }
                .semantics { paneTitle = accessibilityTitle }
                .sysuiResTag("quick_settings_container"),
        transitionSpec = {
            fadeIn(tween(fadeInDuration, delayMillis = fadeInDelay)) togetherWith
                fadeOut(tween(fadeOutDuration))
        },
    ) { isShowingTileDetails ->
        if (isShowingTileDetails) {
            TileDetails(
                modifier = Modifier,
                containerViewModel.detailsViewModel,
                initialHeight = { currentHeight },
            )
        } else {
            RisingOneUiShadeLayout(
                containerViewModel = containerViewModel,
                contentViewModel = contentViewModel,
                styleViewModel = styleViewModel,
                modifier = Modifier.sysuiResTag("quick_settings_panel"),
            )
        }
    }
}

@Composable
private fun ContentScope.RisingOneUiShadeLayout(
    containerViewModel: QuickSettingsContainerViewModel,
    contentViewModel: QuickSettingsShadeOverlayContentViewModel,
    styleViewModel: RisingQsStyleViewModel,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = QuickSettingsShade.Dimensions.HorizontalPadding),
    ) {
        if (ShadeDimens.IsFullWidth) {
            QuickSettingsOverlayPrivacyChip(containerViewModel.shadeHeaderViewModel)
            VerticalSeparator(QuickSettingsShade.Dimensions.ShortPadding)
            QuickSettingsOverlayHeader(
                viewModel = containerViewModel.shadeHeaderViewModel,
                modifier = Modifier.element(QuickSettingsShade.Elements.Header),
            )

            VerticalSeparator(QuickSettingsShade.Dimensions.ShortPadding)
        } else {
            VerticalSeparator(QuickSettingsShade.Dimensions.VerticalPadding)
            QuickSettingsOverlayPrivacyChip(
                containerViewModel.shadeHeaderViewModel,
                modifier = Modifier.padding(bottom = QuickSettingsShade.Dimensions.ShortPadding),
            )
        }

        val toolbarViewModel =
            rememberViewModel("RisingOneUiShade.Toolbar") {
                contentViewModel.toolbarViewModelFactory.create()
            }

        Toolbar(
            modifier =
                Modifier.sysuiResTag("quick_settings_toolbar")
                    .element(QuickSettingsShade.Elements.Toolbar)
                    .fillMaxWidth()
                    .requiredHeight(QuickSettingsShade.Dimensions.ToolbarHeight),
            viewModel = toolbarViewModel,
            isFullyVisible = { layoutState.isIdle(contentKey) },
            editButton = { RisingOneUiEditButton(containerViewModel, styleViewModel) },
        )

        VerticalSeparator(QuickSettingsShade.Dimensions.ToolbarBottomPadding)

        val buildNumberViewModel =
            rememberViewModel("RisingOneUiShade.BuildNumber") {
                contentViewModel.buildNumberViewModelFactory.create()
            }
        val scrollState = rememberScrollState()
        LaunchedEffectWithLifecycle(Unit) { scrollState.scrollTo(0) }

        Column(modifier = Modifier.fillMaxWidth().verticalScroll(scrollState)) {
            if (containerViewModel.showMedia) {
                Media(
                    viewModelFactory = containerViewModel.mediaViewModelFactory,
                    presentationStyle = MediaPresentationStyle.Compact,
                    behavior = QuickSettingsContainerViewModel.mediaUiBehavior,
                    onDismissed = containerViewModel::onMediaSwipeToDismiss,
                    modifier = Modifier,
                    location = Media.Location.QS,
                )
                VerticalSeparator(QuickSettingsShade.Dimensions.VerticalPadding)
            }

            val isBrightnessAtBottom = containerViewModel.isBrightnessSliderAtBottom
            if (containerViewModel.isBrightnessSliderVisible && !isBrightnessAtBottom) {
                BrightnessRow(containerViewModel, contentViewModel)
            }

            VolumeRow(containerViewModel, contentViewModel)

            VerticalSeparator(QuickSettingsShade.Dimensions.VerticalPadding)

            RisingOneUiQuickSettings(
                containerViewModel = containerViewModel,
                styleViewModel = styleViewModel,
                scrollState = scrollState,
                isFullyExpanded = layoutState.transitionState is TransitionState.Idle,
                modifier = Modifier.fillMaxWidth(),
            )

            if (containerViewModel.isBrightnessSliderVisible && isBrightnessAtBottom) {
                VerticalSeparator(QuickSettingsShade.Dimensions.VerticalPadding)
                BrightnessRow(containerViewModel, contentViewModel)
            }

            if (buildNumberViewModel.buildNumber != null) {
                VerticalSeparator(QuickSettingsShade.Dimensions.ShortPadding)
                BuildNumber(
                    viewModel = buildNumberViewModel,
                    modifier =
                        Modifier.align(Alignment.Start)
                            .padding(start = QuickSettingsShade.Dimensions.HorizontalPadding),
                )
            }

            VerticalSeparator(QuickSettingsShade.Dimensions.VerticalPadding)
        }
    }
}

/** The brightness slider and the night light button. */
@Composable
private fun ContentScope.BrightnessRow(
    containerViewModel: QuickSettingsContainerViewModel,
    contentViewModel: QuickSettingsShadeOverlayContentViewModel,
) {
    Box(
        Modifier.systemGestureExclusionInShade(
            enabled = { layoutState.transitionState is TransitionState.Idle }
        )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            BrightnessSliderContainer(
                viewModel = containerViewModel.brightnessSliderViewModel,
                containerColors =
                    ContainerColors(
                        idleColor = Color.Transparent,
                        mirrorColor =
                            OverlayPanel.Colors.panelBackground(
                                contentViewModel.isTransparencyEnabled
                            ),
                    ),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                dimensions =
                    QuickSettingsShade.Dimensions.brightnessSliderDimensions,
            )
            if (contentViewModel.isNightLightButtonVisible) {
                Spacer(Modifier.width(8.dp))
                NightLightButton(viewModel = contentViewModel)
            }
        }
    }
}

/** The volume slider and the button that opens the volume settings. */
@Composable
private fun ContentScope.VolumeRow(
    containerViewModel: QuickSettingsContainerViewModel,
    contentViewModel: QuickSettingsShadeOverlayContentViewModel,
) {
    val volumeSliderViewModel = contentViewModel.volumeSliderViewModel ?: return
    val volumeSliderState by
        volumeSliderViewModel.slider.collectAsStateWithLifecycle()

    VerticalSeparator(QuickSettingsShade.Dimensions.VolumeSliderExtraPadding)
    Box(
        Modifier.systemGestureExclusionInShade(
            enabled = { layoutState.transitionState is TransitionState.Idle }
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VolumeSlider(
                modifier = Modifier.weight(1f),
                showLabel = false,
                state = volumeSliderState,
                onValueChange = { newValue: Float ->
                    volumeSliderViewModel.onValueChanged(
                        volumeSliderState,
                        newValue,
                    )
                },
                onValueChangeFinished = {
                    volumeSliderViewModel.onValueChangeFinished()
                },
                onIconTapped = {
                    volumeSliderViewModel.toggleMuted(volumeSliderState)
                },
                sliderColors = PlatformSliderDefaults.defaultPlatformSliderColors(),
                hapticsViewModelFactory =
                    volumeSliderViewModel.getSliderHapticsViewModelFactory(),
                dimensions = QuickSettingsShade.Dimensions.VolumeSliderDimensions,
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                modifier =
                    Modifier.size(
                        QuickSettingsShade.Dimensions.VolumeSliderDimensions
                            .trackHeight
                    ),
                colors =
                    IconButtonDefaults.iconButtonColors(
                        containerColor =
                            LocalAndroidColorScheme.current.surfaceEffect1,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                onClick = {
                    containerViewModel.detailsViewModel
                        .onVolumeSettingsButtonClicked(
                            contentViewModel.audioDetailsViewModelFactory.create()
                        )
                },
            ) {
                Icon(
                    painterResource(R.drawable.ic_tuner),
                    contentDescription = stringResource(R.string.volume_settings),
                    modifier =
                        Modifier.size(
                            QuickSettingsShade.Dimensions.VolumeSliderDimensions
                                .iconSize
                        ),
                )
            }
        }
    }
}
