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

package com.android.systemui.shade.ui.composable

import com.android.systemui.rising.scene.shade.RisingQsHeaderImageLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.ElementKey
import com.android.compose.animation.scene.LowestZIndexContentPicker
import com.android.compose.animation.scene.SceneKey
import com.android.compose.animation.scene.UserAction
import com.android.compose.animation.scene.UserActionResult
import com.android.compose.animation.scene.animateContentDpAsState
import com.android.compose.animation.scene.animateContentFloatAsState
import com.android.compose.animation.scene.rememberMutableSceneTransitionLayoutState
import com.android.compose.animation.scene.transitions
import com.android.compose.gesture.DynamicFlingSpringFlag
import com.android.compose.gesture.effect.ContentOverscrollEffectOptions
import com.android.compose.gesture.effect.OffsetOverscrollEffect
import com.android.compose.gesture.effect.rememberOffsetOverscrollEffect
import com.android.compose.gesture.gesturesDisabled
import com.android.compose.lifecycle.DisposableEffectWithLifecycle
import com.android.compose.lifecycle.LaunchedEffectWithLifecycle
import com.android.compose.modifiers.height
import com.android.compose.modifiers.padding
import com.android.compose.modifiers.thenIf
import com.android.compose.ui.graphics.ContainerState
import com.android.compose.ui.graphics.container
import com.android.internal.jank.InteractionJankMonitor
import com.android.systemui.Flags
import com.android.systemui.Flags.enableShortContentOverscrollUnconditionally
import com.android.systemui.blur.ui.composable.blur
import com.android.systemui.common.ui.compose.windowinsets.CutoutLocation
import com.android.systemui.common.ui.compose.windowinsets.LocalDisplayCutout
import com.android.systemui.compose.modifiers.sysuiResTag
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.headline.shared.StatusBarHeadline
import com.android.systemui.lifecycle.ExclusiveActivatable
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.notifications.intelligence.rules.shared.NotificationRulesUi
import com.android.systemui.notifications.intelligence.rules.ui.viewmodel.NotificationRulesParentViewModel
import com.android.systemui.notifications.ui.composable.AnimatedEmptyNotificationShade
import com.android.systemui.notifications.ui.composable.HeadsUpPlaceholder
import com.android.systemui.notifications.ui.composable.NestedScrollingNotificationPanel
import com.android.systemui.notifications.ui.composable.NotificationRulesEntryPoint
import com.android.systemui.notifications.ui.composable.Notifications
import com.android.systemui.notifications.ui.composable.ScrollingNotificationPanel
import com.android.systemui.notifications.ui.composable.StackPlaceholder
import com.android.systemui.notifications.ui.modifier.drawPunchHole
import com.android.systemui.qs.composefragment.ui.GridAnchor
import com.android.systemui.qs.footer.ui.compose.stock.FooterActionsWithAnimatedVisibility
import com.android.systemui.qs.panels.ui.compose.EditMode
import com.android.systemui.qs.shared.ui.QuickSettings
import com.android.systemui.qs.shared.ui.QuickSettings.Elements.SplitShadeQuickSettings
import com.android.systemui.qs.ui.composable.QuickSettingsContent
import com.android.systemui.qs.ui.composable.TileRevealFlag
import com.android.systemui.res.R
import com.android.systemui.rising.scene.qs.RisingQsStyle
import com.android.systemui.rising.scene.qs.RisingQsStyleViewModel
import com.android.systemui.rising.scene.shade.isShadeTinted
import com.android.systemui.scene.session.ui.composable.SaveableSession
import com.android.systemui.scene.shared.model.Scenes
import com.android.systemui.scene.ui.composable.Scene
import com.android.systemui.scene.ui.composable.ShadeDimens
import com.android.systemui.shade.shared.model.ShadeMode
import com.android.systemui.shade.ui.composable.ShadeScene.Companion.SplitShadeInternalScenes.Edit
import com.android.systemui.shade.ui.composable.ShadeScene.Companion.SplitShadeInternalScenes.QS
import com.android.systemui.shade.ui.composable.ShadeScene.Companion.SplitShadeInternalScenes.transitions
import com.android.systemui.shade.ui.viewmodel.ShadeHeaderViewModel
import com.android.systemui.shade.ui.viewmodel.ShadeSceneContentViewModel
import com.android.systemui.shade.ui.viewmodel.ShadeUserActionsViewModel
import com.android.systemui.statusbar.notification.shared.EmptyShadeInCompose
import com.android.systemui.statusbar.notification.stack.ui.view.NotificationScrollView
import com.android.systemui.statusbar.notification.stack.ui.viewmodel.NotificationsPlaceholderViewModel
import dagger.Lazy
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow

object Shade {
    object Elements {
        val ShadeHeader = ElementKey("ShadeHeader")
        val BackgroundScrim =
            ElementKey("ShadeBackgroundScrim", contentPicker = LowestZIndexContentPicker)
    }
}

/** The shade scene shows scrolling list of notifications and some of the quick setting tiles. */
@SysUISingleton
class ShadeScene
@Inject
constructor(
    private val shadeSession: SaveableSession,
    private val notificationStackScrollView: Lazy<NotificationScrollView>,
    private val actionsViewModelFactory: ShadeUserActionsViewModel.Factory,
    private val contentViewModelFactory: ShadeSceneContentViewModel.Factory,
    private val notificationsPlaceholderViewModelFactory: NotificationsPlaceholderViewModel.Factory,
    private val notificationRulesParentViewModelFactory: NotificationRulesParentViewModel.Factory,
    private val jankMonitor: InteractionJankMonitor,
    private val risingQsStyleViewModel: RisingQsStyleViewModel,
) : ExclusiveActivatable(), Scene {

    override val key = Scenes.Shade

    private val actionsViewModel: ShadeUserActionsViewModel by lazy {
        actionsViewModelFactory.create()
    }

    override suspend fun onActivated() {
        actionsViewModel.activate()
    }

    override val userActions: Flow<Map<UserAction, UserActionResult>> =
        risingQsStyleViewModel.sceneQsHost.shadeActions(actionsViewModel.actions)
    override val userActionsInitialized = actionsViewModel.actionsInitialized

    override val alwaysCompose: Boolean = true

    @Composable
    override fun ContentScope.Content(modifier: Modifier) {
        val viewModel =
            rememberViewModel("ShadeScene-viewModel") { contentViewModelFactory.create() }
        val headerViewModel =
            rememberViewModel("ShadeScene-headerViewModel") {
                viewModel.shadeHeaderViewModelFactory.create()
            }
        val notificationsPlaceholderViewModel =
            rememberViewModel("ShadeScene-notifPlaceholderViewModel") {
                notificationsPlaceholderViewModelFactory.create(Scenes.Shade)
            }
        val notificationRulesParentViewModel =
            if (NotificationRulesUi.isEnabled) {
                rememberViewModel("ShadeScene-notifRulesParentViewModel") {
                    notificationRulesParentViewModelFactory.create()
                }
            } else {
                null
            }

        val targetBlur by
            remember(layoutState) {
                derivedStateOf { viewModel.calculateBlur(layoutState.transitionState) }
            }
        val animatedBlurRadiusPxState: Float by
            animateFloatAsState(targetValue = targetBlur, label = "Shade-blurRadius")
        ShadeScene(
            notificationStackScrollView.get(),
            viewModel = viewModel,
            headerViewModel = headerViewModel,
            notificationsPlaceholderViewModel = notificationsPlaceholderViewModel,
            notificationRulesParentViewModel = notificationRulesParentViewModel,
            jankMonitor = jankMonitor,
            modifier = modifier.blur("shade-Scene") { animatedBlurRadiusPxState },
            shadeSession = shadeSession,
            risingQsStyleViewModel = risingQsStyleViewModel,
        )
    }

    companion object {
        object SplitShadeInternalScenes {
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
    }
}

@Composable
private fun ContentScope.ShadeScene(
    notificationStackScrollView: NotificationScrollView,
    viewModel: ShadeSceneContentViewModel,
    headerViewModel: ShadeHeaderViewModel,
    notificationsPlaceholderViewModel: NotificationsPlaceholderViewModel,
    notificationRulesParentViewModel: NotificationRulesParentViewModel?,
    jankMonitor: InteractionJankMonitor,
    modifier: Modifier = Modifier,
    shadeSession: SaveableSession,
    risingQsStyleViewModel: RisingQsStyleViewModel,
) {
    if (viewModel.shadeMode is ShadeMode.Split) {
        SplitShade(
            tag = "ShadeScene",
            notificationStackScrollView = notificationStackScrollView,
            viewModel = viewModel,
            headerViewModel = headerViewModel,
            notificationsPlaceholderViewModel = notificationsPlaceholderViewModel,
            notificationRulesParentViewModel = notificationRulesParentViewModel,
            modifier = modifier,
            shadeSession = shadeSession,
            jankMonitor = jankMonitor,
        )
    } else {
        // Compose SingleShade even if we're in Dual shade mode; the view-model will take care of
        // switching scenes.
        SingleShade(
            tag = "ShadeScene",
            notificationStackScrollView = notificationStackScrollView,
            viewModel = viewModel,
            headerViewModel = headerViewModel,
            notificationsPlaceholderViewModel = notificationsPlaceholderViewModel,
            notificationRulesParentViewModel = notificationRulesParentViewModel,
            modifier = modifier,
            shadeSession = shadeSession,
            jankMonitor = jankMonitor,
            risingQsStyleViewModel = risingQsStyleViewModel,
        )
    }
}

@Composable
private fun ContentScope.SingleShade(
    tag: String,
    notificationStackScrollView: NotificationScrollView,
    viewModel: ShadeSceneContentViewModel,
    headerViewModel: ShadeHeaderViewModel,
    notificationsPlaceholderViewModel: NotificationsPlaceholderViewModel,
    notificationRulesParentViewModel: NotificationRulesParentViewModel?,
    jankMonitor: InteractionJankMonitor,
    modifier: Modifier = Modifier,
    shadeSession: SaveableSession,
    risingQsStyleViewModel: RisingQsStyleViewModel,
) {
    val cutoutLocation = LocalDisplayCutout.current().location
    val cutoutInsets = WindowInsets.displayCutout
    val qsStyle = risingQsStyleViewModel.style

    // RisingOS: the Modular style squishes its tiles by itself, from another starting point.
    if (!TileRevealFlag.isEnabledInSingleShade && qsStyle != RisingQsStyle.Modular) {
        val tileSquishiness by
            animateContentFloatAsState(
                value = 1f,
                key = QuickSettings.SharedValues.TilesSquishiness,
                canOverflow = false,
            )
        LaunchedEffectWithLifecycle(Unit) {
            snapshotFlow { tileSquishiness }.collect { viewModel.setTileSquishiness(it) }
        }
    }

    LaunchedEffectWithLifecycle(Unit) { viewModel.detectShadeModeChanges() }

    // RisingOS: QQS can have a brightness slider, which stays alone on screen while it is dragged.
    val brightnessMirrorShowing = risingQsStyleViewModel.sceneQsHost.isBrightnessMirrorShowing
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

    val shadeDimensions = if (Flags.unifiedShadeDimensions()) ShadeDimens.Notifications else null
    val (startMargin, endMargin) =
        if (shadeDimensions != null) {
            with(shadeDimensions.margins) {
                val layoutDirection = LocalLayoutDirection.current
                calculateStartPadding(layoutDirection) to calculateEndPadding(layoutDirection)
            }
        } else {
            val marginHorizontal = dimensionResource(R.dimen.notification_panel_margin_horizontal)
            marginHorizontal to marginHorizontal
        }
    val density = LocalDensity.current
    val paddingTop =
        shadeDimensions?.contentPaddingTop
            ?: dimensionResource(id = R.dimen.notification_side_paddings_single)
    val paddingTopPx: Density.() -> Int = { paddingTop.roundToPx() }
    val systemBarsWindowInsets = WindowInsets.systemBars
    val paddingBottomPx: Density.() -> Int =
        if (shadeDimensions != null) {
            { shadeDimensions.contentPaddingBottom.roundToPx() }
        } else {
            { systemBarsWindowInsets.getBottom(this) }
        }

    val targetScrimCornerRadius = dimensionResource(R.dimen.notification_scrim_corner_radius)
    val animatedScrimCornerRadius by
        animateContentDpAsState(
            value = targetScrimCornerRadius,
            key = Notifications.SharedValues.NotificationScrimCornerRadius,
            canOverflow = false,
        )

    val shadeContainerState = remember { ContainerState() }

    Box(
        modifier
            .thenIf(qsStyle == RisingQsStyle.Stock) { Modifier.container(shadeContainerState) }
            .graphicsLayer { alpha = contentAlpha }
            .thenIf(brightnessMirrorShowing) { Modifier.gesturesDisabled() }
    ) {
        val scrollState =
            shadeSession.rememberSaveableSession(
                saver = ScrollState.Saver,
                key = "NestedScrollState",
            ) {
                ScrollState(initial = 0)
            }
        val scrollingContentOverscrollEffect =
            if (enableShortContentOverscrollUnconditionally()) null
            else rememberOffsetOverscrollEffect()

        val shortContentOverscrollEffectOptions =
            if (enableShortContentOverscrollUnconditionally()) {
                ContentOverscrollEffectOptions(alwaysConsumeFullFling = true)
            } else {
                ContentOverscrollEffectOptions.Defaults
            }
        val shortContentOverscrollEffect =
            rememberOffsetOverscrollEffect(options = shortContentOverscrollEffectOptions)

        // This lambda is automatically remembered by the compiler, staying stable and preventing
        // unnecessary recompositions while still reacting to overscroll changes.
        val visualOffsetProvider: Density.() -> Int =
            if (DynamicFlingSpringFlag.isEnabled) {
                {
                    val scrollEffectValue =
                        scrollingContentOverscrollEffect?.visualDistance?.value ?: 0f
                    val shortEffectValue = shortContentOverscrollEffect.visualDistance.value
                    val sceneOffsetValue =
                        (((verticalOverscrollEffect as? OffsetOverscrollEffect)
                            ?.visualDistance
                            ?.value) ?: 0f)

                    (scrollEffectValue + shortEffectValue + sceneOffsetValue).toInt()
                }
            } else {
                {
                    val totalOverscroll =
                        (scrollingContentOverscrollEffect?.rawDistance?.value ?: 0f) +
                            shortContentOverscrollEffect.rawDistance.value +
                            (((verticalOverscrollEffect as? OffsetOverscrollEffect)
                                ?.rawDistance
                                ?.value) ?: 0f)

                    OffsetOverscrollEffect.computeOffset(density = this, totalOverscroll)
                }
            }

        ShadePanelScrim(viewModel.isTransparencyEnabled)
        RisingQsHeaderImageLayer(
            headerViewModel.risingQsHeaderImageInteractor,
            Modifier.drawPunchHole {
                val scrim =
                    notificationsPlaceholderViewModel.singleShadeRoundedRect(
                        with(density) { animatedScrimCornerRadius.toPx() }
                    )
                // The scrim comes from the top of the screen when the shade opens. The header shows
                // through it from the start, so only cut out where the scrim rests.
                if (
                    layoutState.isTransitioningFromOrTo(Scenes.Shade) &&
                        !layoutState.isTransitioningBetween(Scenes.Shade, Scenes.QuickSettings)
                ) {
                    val restingTop =
                        Notifications.Elements.NotificationScrim.targetOffset(Scenes.Shade)?.y
                    scrim?.copy(top = restingTop ?: scrim.top)
                } else {
                    scrim
                }
            },
        )
        SingleShadeNestedScrollLayout(
            shadeSession = shadeSession,
            viewModel = notificationsPlaceholderViewModel,
            contentScrollState = scrollState,
            jankMonitor = jankMonitor,
            statusBarHeader = {
                CollapsedShadeHeader(
                    viewModel = headerViewModel,
                    isSplitShade = false,
                    modifier = Modifier.element(Shade.Elements.ShadeHeader),
                )
            },
            mediaAndQqsHeader = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (qsStyle == RisingQsStyle.Stock) {
                        StockQuickQuickSettings(
                            viewModel = viewModel,
                            notificationsPlaceholderViewModel = notificationsPlaceholderViewModel,
                            shadeContainerState = shadeContainerState,
                            startMargin = startMargin,
                            scrimCornerRadius = { animatedScrimCornerRadius },
                            visualOffset = visualOffsetProvider,
                        )
                    } else if (viewModel.isQsEnabled) {
                        // RisingOS: the collapsed panel (QQS) of the QS fragment.
                        risingQsStyleViewModel.sceneQsHost.QuickQuickSettings(
                            scope = this@SingleShade,
                            modifier =
                                Modifier.element(QuickSettings.Elements.QuickQuickSettingsAndMedia)
                                    .offset {
                                        // Centering offset when the shade is being dragged down.
                                        val down = visualOffsetProvider().fastCoerceAtLeast(0)
                                        IntOffset(x = 0, y = down / 2)
                                    }
                                    .drawPunchHole {
                                        notificationsPlaceholderViewModel.singleShadeRoundedRect(
                                            with(density) { animatedScrimCornerRadius.toPx() }
                                        )
                                    }
                                    .padding(bottom = 16.dp),
                        )
                    }
                }
            },
            scrollableScrim = { onContentHeightChanged, isScrimAtRest ->
                NestedScrollingNotificationPanel(
                    tag = "$tag.Single",
                    shadeSession = shadeSession,
                    stackScrollView = notificationStackScrollView,
                    viewModel = notificationsPlaceholderViewModel,
                    jankMonitor = jankMonitor,
                    isScrimTinted = isShadeTinted(viewModel.isTransparencyEnabled),
                    shouldContentFillMaxSize = true,
                    shouldScrimBackgroundFillMaxHeight = true,
                    stackTopPadding = paddingTopPx,
                    stackBottomPadding = paddingBottomPx,
                    contentScrollState = scrollState,
                    scrollingContentOverscrollEffect = scrollingContentOverscrollEffect,
                    shortContentOverscrollEffect = shortContentOverscrollEffect,
                    modifier = Modifier.padding(start = startMargin, end = endMargin),
                    allowSwipeToExpandChildren = isScrimAtRest,
                    animatedScrimCornerRadius = { animatedScrimCornerRadius },
                    scrollableContent = {
                        Box(
                            Modifier.onSizeChanged { size ->
                                with(density) {
                                    onContentHeightChanged(
                                        size.height + paddingTopPx() + paddingBottomPx()
                                    )
                                }
                            }
                        ) {
                            StackPlaceholder(
                                tag = "$tag.Single",
                                viewModel = notificationsPlaceholderViewModel,
                                stackScrollView = notificationStackScrollView,
                            )
                        }
                    },
                    fixedContent = {
                        Box(modifier = Modifier.fillMaxSize()) {
                            // In Single Shade, empty shade is placed in fixed content to overlay
                            // and center itself in the available space.
                            if (EmptyShadeInCompose.isEnabled) {
                                AnimatedEmptyNotificationShade(
                                    viewModel = notificationsPlaceholderViewModel,
                                    modifier = Modifier.align(Alignment.Center),
                                )
                            }

                            HeadsUpPlaceholder(
                                tag = "$tag.Single",
                                stackScrollView = notificationStackScrollView,
                                viewModel = notificationsPlaceholderViewModel,
                                modifier = Modifier.padding(top = paddingTop),
                            )

                            if (NotificationRulesUi.isEnabled) {
                                NotificationRulesEntryPoint(
                                    notificationRulesParentViewModel =
                                        notificationRulesParentViewModel,
                                    modifier =
                                        Modifier.fillMaxWidth()
                                            .align(alignment = Alignment.BottomStart),
                                )
                            }
                        }
                    },
                )
            },
            cutoutInsetsProvider = {
                // CollapsedShadeHeader already lays out its content beside a top cutout.
                // Insetting it as well would push it a whole cutout height down.
                if (cutoutLocation == CutoutLocation.NONE) {
                    cutoutInsets
                } else {
                    null
                }
            },
        )
        Spacer(
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .height(paddingBottomPx)
                    // Intercepts touches, prevents the scrollable container behind from scrolling.
                    .clickable(interactionSource = null, indication = null) { /* do nothing */ }
                    .semantics { hideFromAccessibility() }
        )
    }
}

@Composable
private fun ContentScope.SplitShade(
    tag: String,
    notificationStackScrollView: NotificationScrollView,
    viewModel: ShadeSceneContentViewModel,
    headerViewModel: ShadeHeaderViewModel,
    notificationsPlaceholderViewModel: NotificationsPlaceholderViewModel,
    notificationRulesParentViewModel: NotificationRulesParentViewModel?,
    modifier: Modifier = Modifier,
    shadeSession: SaveableSession,
    jankMonitor: InteractionJankMonitor,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val footerActionsViewModel =
        remember(lifecycleOwner, viewModel) { viewModel.getFooterActionsViewModel(lifecycleOwner) }

    val qsContainerViewModel =
        rememberViewModel(traceName = "SplitShade.QSContainerViewModel") {
            viewModel.qsContainerViewModelFactory.create(supportsBrightnessMirroring = true)
        }

    val notificationStackPadding = dimensionResource(id = R.dimen.notification_side_paddings_split)
    val navBarBottomHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val qsDimensions = if (Flags.unifiedShadeDimensions()) ShadeDimens.QuickSettings else null
    val notifsDimensions = if (Flags.unifiedShadeDimensions()) ShadeDimens.Notifications else null
    val brightnessMirrorShowing = qsContainerViewModel.brightnessSliderViewModel.showMirror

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

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = contentAlpha
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .thenIf(brightnessMirrorShowing) { Modifier.gesturesDisabled() }
    ) {
        ShadePanelScrim(viewModel.isTransparencyEnabled)
        RisingQsHeaderImageLayer(headerViewModel.risingQsHeaderImageInteractor)

        Column(modifier = Modifier.fillMaxSize()) {
            CollapsedShadeHeader(
                viewModel = headerViewModel,
                isSplitShade = true,
                modifier =
                    // unfoldTranslationXForStartSide may be updated every frame, so only read value
                    // in the layout phase by using lambda.
                    Modifier.element(Shade.Elements.ShadeHeader)
                        .padding(
                            horizontal = { viewModel.unfoldTranslationXForStartSide.roundToInt() }
                        ),
            )

            Row(
                modifier = Modifier.overscroll(verticalOverscrollEffect).fillMaxWidth().weight(1f)
            ) {
                Box(
                    modifier =
                        Modifier.element(SplitShadeQuickSettings)
                            .sysuiResTag("quick_settings_container")
                            .weight(1f)
                            // unfoldTranslationXForStartSide may be updated every frame, so only
                            // read value in the draw phase.
                            .graphicsLayer {
                                translationX = viewModel.unfoldTranslationXForStartSide
                            }
                            .fillMaxSize()
                            .padding(
                                bottom = qsDimensions?.contentPaddingBottom ?: navBarBottomHeight
                            )
                ) {
                    if (viewModel.isQsEnabled) {
                        val sceneState =
                            rememberMutableSceneTransitionLayoutState(
                                initialScene =
                                    remember { if (qsContainerViewModel.isEditing) Edit else QS },
                                transitions = transitions,
                            )

                        val coroutineScope = rememberCoroutineScope()

                        DisposableEffectWithLifecycle(
                            key1 = qsContainerViewModel,
                            key2 = sceneState,
                        ) {
                            onDispose {
                                qsContainerViewModel.editModeViewModel.stopEditing()
                                sceneState.snapTo(QS)
                            }
                        }

                        LaunchedEffect(sceneState, qsContainerViewModel.isEditing, coroutineScope) {
                            if (qsContainerViewModel.isEditing) {
                                sceneState.setTargetScene(Edit, coroutineScope)
                            } else {
                                sceneState.setTargetScene(QS, coroutineScope)
                            }
                        }

                        NestedSceneTransitionLayout(
                            state = sceneState,
                            debugName = "SplitShade",
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            scene(QS) {
                                val tileSquishiness by
                                    with(this@SplitShade) {
                                        animateContentFloatAsState(
                                            value = 1f,
                                            key = QuickSettings.SharedValues.TilesSquishiness,
                                            canOverflow = false,
                                        )
                                    }

                                if (!TileRevealFlag.isEnabledInSingleShade) {
                                    LaunchedEffectWithLifecycle(Unit) {
                                        snapshotFlow { tileSquishiness }
                                            .collect { viewModel.setTileSquishiness(it) }
                                    }
                                }

                                Element(QS.rootElementKey, Modifier) {
                                    Column {
                                        Box(
                                            Modifier.weight(1f)
                                                .sysuiResTag("expanded_qs_scroll_view")
                                                .verticalScroll(rememberScrollState())
                                                .wrapContentHeight(
                                                    align = Alignment.Top,
                                                    unbounded = true,
                                                )
                                        ) {
                                            QuickSettingsContent(
                                                qsContainerViewModel,
                                                mediaInRow = false,
                                                mediaSquishiness =
                                                    if (TileRevealFlag.isEnabledInSingleShade) {
                                                        { 1f }
                                                    } else {
                                                        { tileSquishiness }
                                                    },
                                                // In Split Shade, the notification scrim does not
                                                // slide down from the top of the screen.
                                                enableRevealEffect = false,
                                            )
                                        }
                                        FooterActionsWithAnimatedVisibility(
                                            viewModel = footerActionsViewModel,
                                            isCustomizing = false,
                                            customizingAnimationDuration = 0,
                                            modifier =
                                                Modifier.align(Alignment.CenterHorizontally)
                                                    .sysuiResTag("qs_footer_actions"),
                                        )
                                    }
                                }
                            }

                            scene(Edit) {
                                Element(Edit.rootElementKey, Modifier) {
                                    GridAnchor()
                                    EditMode(
                                        qsContainerViewModel.editModeViewModel,
                                        Modifier.testTag("edit_mode_scene")
                                            .padding(
                                                horizontal =
                                                    qsDimensions?.contentPaddingHorizontal
                                                        ?: dimensionResource(
                                                            id =
                                                                R.dimen
                                                                    .overlay_qs_layout_horizontal_padding
                                                        )
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }

                ScrollingNotificationPanel(
                    tag = "$tag.Split",
                    shadeSession = shadeSession,
                    stackScrollView = notificationStackScrollView,
                    viewModel = notificationsPlaceholderViewModel,
                    jankMonitor = jankMonitor,
                    isScrimTinted = isShadeTinted(viewModel.isTransparencyEnabled),
                    stackTopPadding = {
                        (notifsDimensions?.contentPaddingTop ?: notificationStackPadding)
                            .roundToPx()
                    },
                    stackBottomPadding = {
                        (notifsDimensions?.contentPaddingBottom ?: notificationStackPadding)
                            .roundToPx()
                    },
                    shouldFillMaxHeight = true,
                    useVerticalOverscrollEffect = false,
                    modifier =
                        Modifier.weight(weight = 1f)
                            .fillMaxHeight()
                            .padding(
                                end =
                                    notifsDimensions
                                        ?.margins
                                        ?.calculateEndPadding(LocalLayoutDirection.current)
                                        ?: dimensionResource(
                                            id = R.dimen.notification_panel_margin_horizontal
                                        ),
                                bottom =
                                    notifsDimensions?.margins?.calculateBottomPadding()
                                        ?: navBarBottomHeight,
                            ),
                    scrollableContent = {
                        StackPlaceholder(
                            tag = "$tag.Split",
                            viewModel = notificationsPlaceholderViewModel,
                            stackScrollView = notificationStackScrollView,
                        )
                    },
                    fixedContent = {
                        Box(modifier = Modifier.fillMaxSize()) {
                            // In Split Shade, empty shade is placed in fixed content to overlay
                            // and center itself in the available space.
                            if (EmptyShadeInCompose.isEnabled) {
                                AnimatedEmptyNotificationShade(
                                    viewModel = notificationsPlaceholderViewModel,
                                    modifier = Modifier.align(Alignment.Center),
                                )
                            }

                            HeadsUpPlaceholder(
                                tag = "$tag.Split",
                                stackScrollView = notificationStackScrollView,
                                viewModel = notificationsPlaceholderViewModel,
                                modifier =
                                    Modifier.padding(
                                        top =
                                            notifsDimensions?.contentPaddingTop
                                                ?: notificationStackPadding
                                    ),
                            )

                            if (NotificationRulesUi.isEnabled) {
                                NotificationRulesEntryPoint(
                                    notificationRulesParentViewModel =
                                        notificationRulesParentViewModel,
                                    modifier =
                                        Modifier.fillMaxWidth()
                                            .align(alignment = Alignment.BottomStart),
                                )
                            }
                        }
                    },
                )
            }
        }
    }
}
