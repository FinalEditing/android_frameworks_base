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

package com.android.systemui.statusbar.quickactions.ui.compose

import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandConfig
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandFeatureSettings
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandFeatureSettings.observeDynamicIslandColorOSStyle
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandFeatureSettings.observeDynamicIslandConfig
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandFeatureSettings.readDynamicIslandColorOSStyle
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandFeatureSettings.readDynamicIslandConfig
import com.android.systemui.statusbar.quickactions.popups.shared.model.SystemEventKind
import com.android.systemui.statusbar.quickactions.shared.model.PopupContentModel
import com.android.systemui.statusbar.quickactions.shared.model.QuickActionChipId
import com.android.systemui.statusbar.quickactions.shared.model.QuickActionChipModel
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * Dynamic Island container hosting the primary status bar capsule and, when Split Secondary
 * Circle is enabled with 2+ active chips, a detached secondary bubble beside it.
 */
@Composable
fun StatusBarDynamicIslandContainer(
    chips: List<QuickActionChipModel.PopupChip>,
    onMediaControlPopupVisibilityChanged: (Boolean) -> Unit,
    onIslandBoundsChanged: (android.graphics.Rect) -> Unit = {},
    onIslandActiveChanged: (Boolean) -> Unit = {},
    onIslandExpandedChanged: (Boolean) -> Unit = {},
    appHandleBounds: List<android.graphics.Rect> = emptyList(),
    modifier: Modifier = Modifier,
    sideEdge: DynamicIslandCutoutEdge? = null,
) {
    val cutoutSpec =
        if (sideEdge != null) {
            rememberDynamicIslandSideCutoutSpec(sideEdge)
        } else {
            rememberDynamicIslandCutoutSpec()
        }
    // The ColorOS island is drawn on a top camera only; a side-docked pill keeps our own look.
    val cos = sideEdge == null && rememberDynamicIslandColorOSStyle()
    val config = rememberDynamicIslandConfig()

    var splitState by remember { mutableStateOf(SplitIslandState()) }
    val effectiveState =
        remember(chips, splitState, config.splitCircle, config.circlePriorityRule) {
            SplitIslandStateMachine.reconcile(
                previous = splitState,
                chips = chips,
                splitCircleEnabled = config.splitCircle,
                priorityRule = config.circlePriorityRule,
            )
        }
    LaunchedEffect(effectiveState) {
        if (splitState != effectiveState) {
            splitState = effectiveState
        }
    }

    val mainChip = chips.firstOrNull { it.chipId == effectiveState.primaryChipId }
    val circleChip =
        if (config.splitCircle && chips.size >= 2) {
            chips.firstOrNull { it.chipId == effectiveState.secondaryChipId }
        } else {
            null
        }
    val secondaryPool =
        remember(chips, mainChip?.chipId) {
            SplitIslandStateMachine.secondaryPool(chips, mainChip?.chipId)
        }
    val secondaryPoolIndex =
        secondaryPool.indexOfFirst { it.chipId == circleChip?.chipId }.coerceAtLeast(0)

    var popupAnchorChip by remember { mutableStateOf<QuickActionChipModel.PopupChip?>(null) }
    var popupVisible by remember { mutableStateOf(false) }
    var popupOrigin by remember { mutableStateOf(IslandPopupOrigin.MAIN) }
    var mainPillBounds by remember { mutableStateOf<Rect?>(null) }
    var circleBounds by remember { mutableStateOf<Rect?>(null) }
    var circleCycleDirection by remember { mutableIntStateOf(1) }

    val shownChip = chips.firstOrNull { it.isPopupShown }
    val stackChips = remember(chips) { islandCardStack(chips) }
    // Chosen when the popup opens and kept until it closes, so dismissing cards never swaps the
    // stack for the single card while it is open.
    var stacked by remember { mutableStateOf(false) }

    LaunchedEffect(shownChip) {
        if (shownChip != null) {
            val isFromCircle =
                config.splitCircle && circleChip != null && shownChip.chipId == circleChip.chipId
            if (popupAnchorChip == null) {
                popupOrigin = if (isFromCircle) IslandPopupOrigin.CIRCLE else IslandPopupOrigin.MAIN
                stacked =
                    cos &&
                        !config.splitCircle &&
                        stackChips.size >= ISLAND_STACK_MIN_CARDS &&
                        stackChips.any { it.chipId == shownChip.chipId }
            } else {
                popupOrigin = if (isFromCircle) IslandPopupOrigin.CIRCLE else IslandPopupOrigin.MAIN
            }
            if (!config.splitCircle) {
                splitState = splitState.copy(primaryChipId = shownChip.chipId, secondaryChipId = null)
            } else if (!isFromCircle && mainChip?.chipId != shownChip.chipId) {
                // System-initiated popup (e.g. incoming ringing call) that isn't currently shown:
                // promote it into the main pill without losing the previous chip from the circle.
                val prevPrimary = splitState.primaryChipId
                splitState =
                    splitState.copy(
                        primaryChipId = shownChip.chipId,
                        secondaryChipId =
                            prevPrimary?.takeIf {
                                it != shownChip.chipId && chips.any { c -> c.chipId == it }
                            } ?: splitState.secondaryChipId,
                    )
            }
            popupAnchorChip = shownChip
            popupVisible = true
        } else if (popupAnchorChip != null) {
            popupVisible = false
            if (cos) {
                delay(CosCardCloseMillis + 20L)
                popupAnchorChip = null
                stacked = false
            }
        }
    }

    LaunchedEffect(shownChip?.chipId, config.autoCollapseSec) {
        val active = shownChip ?: return@LaunchedEffect
        val isRingingCall = (active.popupContent as? PopupContentModel.SystemEvent)?.isRinging == true
        if (config.autoCollapseSec > 0 && !isRingingCall) {
            delay(config.autoCollapseSec * 1_000L)
            active.hidePopup()
        }
    }

    LaunchedEffect(chips) {
        onMediaControlPopupVisibilityChanged(
            chips.any { it.chipId == QuickActionChipId.MediaControl && it.isPopupShown }
        )
    }

    val isExpanded = shownChip != null
    LaunchedEffect(isExpanded) { onIslandExpandedChanged(isExpanded) }

    val cameraCenterX = if (sideEdge == null) cutoutSpec.cutoutCenterX else null
    val isStartAnchored = sideEdge == null && cutoutSpec.anchor == DynamicIslandAnchor.START
    val spanFullWidth = sideEdge == null && !isStartAnchored
    val avoidAppHandles =
        sideEdge == null && cameraCenterX == null && dynamicIslandAvoidsAppHandles()

    val density = LocalDensity.current
    val gapPx = with(density) { config.circleGapDp.dp.roundToPx() }
    val edgeMarginPx = with(density) { 4.dp.roundToPx() }
    val appHandleGapPx = with(density) { AppHandleGap.toPx() }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val circleOnRight =
        SplitIslandStateMachine.resolveCircleOnRight(config.circleSide, isRtl)

    var unshiftedUnionBounds by remember { mutableStateOf(Rect.Zero) }
    val appHandleShift by
        animateFloatAsState(
            targetValue =
                if (avoidAppHandles) {
                    appHandleClearance(unshiftedUnionBounds, appHandleBounds, appHandleGapPx, isRtl)
                } else {
                    0f
                },
            animationSpec = tween(300, easing = FastOutSlowInEasing),
            label = "islandAppHandleShift",
        )

    fun selectPrimaryRelative(direction: Int) {
        val next =
            SplitIslandStateMachine.cyclePrimary(
                state = effectiveState,
                chips = chips,
                splitCircleEnabled = config.splitCircle,
                direction = direction,
            )
        splitState = next
        if (popupVisible) {
            chips.firstOrNull { it.chipId == next.primaryChipId }?.showPopup()
        }
    }

    fun selectSecondaryRelative(direction: Int) {
        circleCycleDirection = if (direction >= 0) 1 else -1
        val next = SplitIslandStateMachine.cycleSecondary(effectiveState, chips, direction)
        splitState = next
        if (popupVisible && popupOrigin == IslandPopupOrigin.CIRCLE) {
            chips.firstOrNull { it.chipId == next.secondaryChipId }?.showPopup()
        }
    }

    fun swapPrimaryAndCircle() {
        splitState = SplitIslandStateMachine.swapPrimaryAndSecondary(effectiveState, chips)
    }

    // Track ColorOS main pill presence so the container stays active while shrinking into the hole.
    val cosLeaving = remember { arrayOfNulls<QuickActionChipModel.PopupChip>(1) }
    var cosMainPresent by remember { mutableStateOf(false) }
    if (cos && mainChip != null) {
        cosLeaving[0] = mainChip
        SideEffect { cosMainPresent = true }
    } else if (!cos) {
        cosMainPresent = false
        cosLeaving[0] = null
    }
    val hasMainVisible = if (cos) (mainChip != null || cosMainPresent) else (mainChip != null)
    val hasAnyIsland = hasMainVisible || circleChip != null

    LaunchedEffect(hasAnyIsland) { onIslandActiveChanged(hasAnyIsland) }
    LaunchedEffect(hasAnyIsland) {
        if (!hasAnyIsland) {
            onIslandBoundsChanged(android.graphics.Rect())
        }
    }

    val view = LocalView.current
    var latestUnshiftedPlacement by remember { mutableStateOf<SplitIslandPlacement?>(null) }
    var latestShiftedPlacement by remember { mutableStateOf<SplitIslandPlacement?>(null) }

    val outerModifier =
        modifier
            .then(if (spanFullWidth) Modifier.fillMaxWidth() else Modifier)
            .padding(
                start =
                    if (sideEdge != null || isStartAnchored || spanFullWidth) 0.dp else 8.dp,
                end = if (sideEdge != null || spanFullWidth) 0.dp else 8.dp,
            )
            .rotatedLayout(sideEdge?.quarterTurns ?: 0)

    Box(modifier = outerModifier, contentAlignment = Alignment.Center) {
        if (hasAnyIsland) {
            val mainContent: @Composable () -> Unit = {
                if (cos) {
                    val chip = mainChip ?: cosLeaving[0]
                    if (chip != null) {
                        val slopPx = with(density) { 30.dp.toPx() }
                        var dragged by remember { mutableFloatStateOf(0f) }
                        val currentChip by rememberUpdatedState(chip)
                        val currentSelectRelative by
                            rememberUpdatedState { dir: Int -> selectPrimaryRelative(dir) }
                        val mainPopupHidden =
                            popupVisible && popupAnchorChip?.chipId == chip.chipId
                        val defaultCosStroke = CosIsland.StrokeColor
                        val resolvedCosBorder =
                            resolveMainIslandBorder(chip, config, defaultCosStroke)
                        val cosBorderColor =
                            if (config.mainBorderMode == DynamicIslandFeatureSettings.MAIN_BORDER_DEFAULT) {
                                CosIsland.StrokeColor
                            } else {
                                resolvedCosBorder.color
                            }
                        val cosBorderWidth =
                            if (config.mainBorderMode == DynamicIslandFeatureSettings.MAIN_BORDER_DEFAULT) {
                                CosIsland.StrokeWidth
                            } else {
                                resolvedCosBorder.width
                            }
                        CosIslandShell(
                            key = chip.chipId,
                            visible = mainChip != null && !mainPopupHidden,
                            hole = cutoutSpec.holeSize,
                            moons = chips.size > 1 && !config.splitCircle,
                            tall = chip.isCallChip(),
                            borderColor = cosBorderColor,
                            borderWidth = cosBorderWidth,
                            onGone = {
                                cosMainPresent = false
                                cosLeaving[0] = null
                            },
                            modifier =
                                Modifier.then(
                                        if (config.swipeHide) {
                                            Modifier.swipeUpToHide(chip.chipId, slopPx) {
                                                currentChip.hide()
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .pointerInput(chips.size, chip.chipId) {
                                        detectHorizontalDragGestures(
                                            onDragStart = { dragged = 0f },
                                            onDragEnd = {
                                                when {
                                                    chips.size <= 1 &&
                                                        config.swipeHide &&
                                                        abs(dragged) >= slopPx ->
                                                        currentChip.hide()
                                                    dragged <= -slopPx -> currentSelectRelative(1)
                                                    dragged >= slopPx -> currentSelectRelative(-1)
                                                }
                                                dragged = 0f
                                            },
                                            onDragCancel = { dragged = 0f },
                                            onHorizontalDrag = { change, amount ->
                                                dragged += amount
                                                if (chips.size > 1) change.consume()
                                            },
                                        )
                                    },
                        ) {
                            StatusBarDynamicIslandChip(
                                viewModel = chip,
                                pageCount = 1,
                                cutoutSpec = cutoutSpec,
                                onChipBoundsChanged = { bounds -> mainPillBounds = bounds },
                                onTap = {
                                    if (chip.isPopupShown) chip.hidePopup() else chip.showPopup()
                                },
                                cos = true,
                                config = config,
                            )
                        }
                    }
                } else if (mainChip != null) {
                    val mainPageCount =
                        if (config.splitCircle && chips.size >= 2) 1 else chips.size
                    val mainPageIndex =
                        if (mainPageCount <= 1) 0
                        else chips.indexOfFirst { it.chipId == mainChip.chipId }.coerceAtLeast(0)
                    AnimatedContent(
                        targetState = mainChip.chipId,
                        transitionSpec = {
                            if (targetState == initialState) {
                                fadeIn(animationSpec = tween(150)) togetherWith
                                    fadeOut(animationSpec = tween(150))
                            } else {
                                val slideDirection =
                                    if (
                                        chips.indexOfFirst { it.chipId == targetState } >
                                            chips.indexOfFirst { it.chipId == initialState }
                                    ) {
                                        1
                                    } else {
                                        -1
                                    }
                                (slideInHorizontally(
                                    animationSpec = tween(220),
                                    initialOffsetX = { fullWidth -> slideDirection * fullWidth / 2 },
                                ) + fadeIn(animationSpec = tween(180))) togetherWith
                                    (slideOutHorizontally(
                                        animationSpec = tween(200),
                                        targetOffsetX = { fullWidth ->
                                            -slideDirection * fullWidth / 3
                                        },
                                    ) + fadeOut(animationSpec = tween(140)))
                            }
                        },
                        label = "dynamic_island_chip",
                    ) { chipId ->
                        val chip = chips.firstOrNull { it.chipId == chipId } ?: return@AnimatedContent
                        val currentChip by rememberUpdatedState(chip)
                        val currentSelectRelative by
                            rememberUpdatedState { dir: Int -> selectPrimaryRelative(dir) }
                        var horizontalDragPx by
                            remember(chipId, chips.size) { mutableFloatStateOf(0f) }
                        val thresholdPx = with(density) { 36.dp.toPx() }

                        StatusBarDynamicIslandChip(
                            viewModel = chip,
                            pageCount = mainPageCount,
                            pageIndex = mainPageIndex,
                            onNextPage = { selectPrimaryRelative(1) },
                            cutoutSpec = cutoutSpec,
                            onChipBoundsChanged = { bounds -> mainPillBounds = bounds },
                            config = config,
                            modifier =
                                Modifier.then(
                                        if (config.swipeHide) {
                                            Modifier.swipeUpToHide(chip.chipId, thresholdPx) {
                                                currentChip.hide()
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .pointerInput(chips.size, chip.chipId) {
                                        detectHorizontalDragGestures(
                                            onDragEnd = {
                                                when {
                                                    chips.size <= 1 &&
                                                        config.swipeHide &&
                                                        abs(horizontalDragPx) >= thresholdPx ->
                                                        currentChip.hide()
                                                    horizontalDragPx <= -thresholdPx ->
                                                        currentSelectRelative(1)
                                                    horizontalDragPx >= thresholdPx ->
                                                        currentSelectRelative(-1)
                                                }
                                                horizontalDragPx = 0f
                                            },
                                            onDragCancel = { horizontalDragPx = 0f },
                                            onHorizontalDrag = { change, dragAmount ->
                                                horizontalDragPx += dragAmount
                                                if (chips.size > 1 && abs(horizontalDragPx) > 8f) {
                                                    change.consume()
                                                }
                                            },
                                        )
                                    },
                            onTap = {
                                if (chip.isPopupShown) chip.hidePopup() else chip.showPopup()
                            },
                        )
                    }
                }
            }

            val circlePopupHidden =
                cos &&
                    popupVisible &&
                    circleChip != null &&
                    popupAnchorChip?.chipId == circleChip.chipId
            val circleContent: @Composable () -> Unit = {
                SecondaryIslandCircleSlot(
                    chip = circleChip,
                    visible = circleChip != null && !circlePopupHidden,
                    poolSize = secondaryPool.size,
                    poolIndex = secondaryPoolIndex,
                    cycleDirection = circleCycleDirection,
                    circleOnRight = circleOnRight,
                    cutoutSpec = cutoutSpec,
                    cos = cos,
                    config = config,
                    onCircleBoundsChanged = { bounds -> circleBounds = bounds },
                    onTap = { tapped ->
                        when (config.circleTapAction) {
                            DynamicIslandFeatureSettings.CIRCLE_ACTION_CYCLE_NEXT -> {
                                if (secondaryPool.size > 1) {
                                    selectSecondaryRelative(1)
                                } else if (tapped.isPopupShown) {
                                    tapped.hidePopup()
                                } else {
                                    tapped.showPopup()
                                }
                            }
                            DynamicIslandFeatureSettings.CIRCLE_ACTION_SWAP_MAIN ->
                                swapPrimaryAndCircle()
                            else -> {
                                if (tapped.isPopupShown) tapped.hidePopup() else tapped.showPopup()
                            }
                        }
                    },
                    onLongPress = { pressed ->
                        when (config.circleLongPressAction) {
                            DynamicIslandFeatureSettings.CIRCLE_LONG_PRESS_OPEN_POPUP -> {
                                if (pressed.isPopupShown) pressed.hidePopup()
                                else pressed.showPopup()
                            }
                            DynamicIslandFeatureSettings.CIRCLE_LONG_PRESS_OPEN_APP -> {
                                val openApp = pressed.icons.firstOrNull()?.onClick
                                if (openApp != null) openApp() else pressed.showPopup()
                            }
                            DynamicIslandFeatureSettings.CIRCLE_LONG_PRESS_DISMISS ->
                                pressed.hide()
                            else -> swapPrimaryAndCircle()
                        }
                    },
                    onSwipe = { swiped, dir ->
                        when (config.circleSwipeAction) {
                            DynamicIslandFeatureSettings.CIRCLE_SWIPE_CYCLE_ONLY -> {
                                if (secondaryPool.size > 1) selectSecondaryRelative(dir)
                            }
                            DynamicIslandFeatureSettings.CIRCLE_SWIPE_SWAP -> swapPrimaryAndCircle()
                            DynamicIslandFeatureSettings.CIRCLE_SWIPE_DISMISS -> swiped.hide()
                            else -> {
                                if (secondaryPool.size > 1) {
                                    selectSecondaryRelative(dir)
                                } else {
                                    swapPrimaryAndCircle()
                                }
                            }
                        }
                    },
                    onHide = { hidden -> hidden.hide() },
                )
            }

            ProvideDynamicIslandPillTurns(sideEdge?.quarterTurns ?: 0) {
                Layout(
                    content = {
                        Box { mainContent() }
                        Box { circleContent() }
                    },
                    modifier =
                        Modifier.onGloballyPositioned { coordinates ->
                            val b = coordinates.boundsInWindow()
                            if (!hasAnyIsland || b.isEmpty) {
                                unshiftedUnionBounds = Rect.Zero
                                onIslandBoundsChanged(android.graphics.Rect())
                            } else if (!spanFullWidth) {
                                unshiftedUnionBounds = b
                                onIslandBoundsChanged(
                                    android.graphics.Rect(
                                        b.left.toInt(),
                                        b.top.toInt(),
                                        b.right.toInt(),
                                        b.bottom.toInt(),
                                    )
                                )
                            } else {
                                val unshifted = latestUnshiftedPlacement
                                val shifted = latestShiftedPlacement
                                if (unshifted != null && shifted != null) {
                                    unshiftedUnionBounds =
                                        Rect(
                                            b.left + unshifted.contentLeft,
                                            b.top,
                                            b.left + unshifted.contentRight,
                                            b.bottom,
                                        )
                                    val tightLeft = b.left + shifted.contentLeft
                                    val tightRight = b.left + shifted.contentRight
                                    onIslandBoundsChanged(
                                        android.graphics.Rect(
                                            tightLeft.toInt(),
                                            b.top.toInt(),
                                            tightRight.toInt(),
                                            b.bottom.toInt(),
                                        )
                                    )
                                }
                            }
                        },
                ) { measurables, constraints ->
                    val loose = constraints.copy(minWidth = 0, minHeight = 0)
                    val mainPlaceable = measurables[0].measure(loose)
                    val circlePlaceable = measurables[1].measure(loose)
                    val hasCircleMeasured =
                        circlePlaceable.width > 0 && circlePlaceable.height > 0

                    // Subtract composeView's own translationX so user horizontal offset moves
                    // both islands instead of being cancelled out by cameraCenterX alignment.
                    val untranslatedHostLeftPx =
                        (view.parent as? View)?.let { host ->
                            val loc = IntArray(2)
                            host.getLocationInWindow(loc)
                            loc[0].toFloat() - host.translationX
                        } ?: 0f
                    val targetCenterInLocal =
                        cameraCenterX?.let { it - untranslatedHostLeftPx }

                    val placement =
                        SplitIslandStateMachine.computeSplitPlacement(
                            maxWidth = constraints.maxWidth,
                            mainWidth = mainPlaceable.width,
                            mainHeight = mainPlaceable.height,
                            circleWidth = circlePlaceable.width,
                            circleHeight = circlePlaceable.height,
                            gapPx = gapPx,
                            hasCircle = hasCircleMeasured,
                            circleOnRight = circleOnRight,
                            targetMainCenterX = targetCenterInLocal,
                            centerCombinedPair =
                                config.circleAlignment ==
                                    DynamicIslandFeatureSettings.ALIGNMENT_CENTER_PAIR,
                            startAnchored = isStartAnchored,
                            spanFullWidth = spanFullWidth,
                            edgeMarginPx = edgeMarginPx,
                        )
                    val shiftPx = if (avoidAppHandles) appHandleShift.roundToInt() else 0
                    val shiftedPlacement =
                        if (shiftPx != 0) {
                            placement.copy(
                                mainX = placement.mainX + shiftPx,
                                circleX = placement.circleX + shiftPx,
                                contentLeft = placement.contentLeft + shiftPx,
                                contentRight = placement.contentRight + shiftPx,
                            )
                        } else {
                            placement
                        }
                    latestUnshiftedPlacement = placement
                    latestShiftedPlacement = shiftedPlacement

                    layout(shiftedPlacement.layoutWidth, shiftedPlacement.layoutHeight) {
                        mainPlaceable.placeRelative(
                            shiftedPlacement.mainX,
                            shiftedPlacement.mainY,
                        )
                        if (hasCircleMeasured) {
                            circlePlaceable.placeRelative(
                                shiftedPlacement.circleX,
                                shiftedPlacement.circleY,
                            )
                        }
                    }
                }
            }
        }

        popupAnchorChip?.let { anchoredChip ->
            val effectiveAnchorBounds =
                if (popupOrigin == IslandPopupOrigin.CIRCLE) {
                    circleBounds ?: mainPillBounds
                } else {
                    mainPillBounds ?: circleBounds
                }
            val effectiveAnchorCenterX =
                if (popupOrigin == IslandPopupOrigin.CIRCLE) null else cameraCenterX

            StatusBarPopup(
                viewModel = anchoredChip,
                isVisible = popupVisible,
                chipBoundsInScreen = effectiveAnchorBounds,
                anchorCenterX = effectiveAnchorCenterX,
                sideEdge = sideEdge,
                cos = cos,
                stackedChips = if (stacked) stackChips else null,
                onHidden = {
                    if (shownChip == null && !cos) {
                        popupAnchorChip = null
                        stacked = false
                    }
                },
            )
        }
    }
}

/** Whether the island uses the ColorOS style; follows its setting live. */
@Composable
internal fun rememberDynamicIslandColorOSStyle(): Boolean {
    val context = LocalContext.current
    val initial = remember(context) { context.contentResolver.readDynamicIslandColorOSStyle() }
    val flow = remember(context) { observeDynamicIslandColorOSStyle(context) }
    val enabled by flow.collectAsState(initial = initial)
    return enabled
}

/** Live snapshot of all Dynamic Island & Secondary Circle preferences. */
@Composable
internal fun rememberDynamicIslandConfig(): DynamicIslandConfig {
    val context = LocalContext.current
    val initial = remember(context) { context.contentResolver.readDynamicIslandConfig() }
    val flow = remember(context) { observeDynamicIslandConfig(context) }
    val config by flow.collectAsState(initial = initial)
    return config
}

private const val TABLET_MIN_WIDTH_DP = 600
private val AppHandleGap = 8.dp

/** Whether the island steps aside for app handles: tablets only, phones keep their layout. */
@Composable
internal fun dynamicIslandAvoidsAppHandles(): Boolean =
    LocalConfiguration.current.smallestScreenWidthDp >= TABLET_MIN_WIDTH_DP

/**
 * How far to move an island at [island] so it clears every app handle it overlaps, stepping
 * towards the end side and leaving [gapPx] between them. Zero when nothing overlaps.
 */
private fun appHandleClearance(
    island: Rect,
    appHandles: List<android.graphics.Rect>,
    gapPx: Float,
    isRtl: Boolean,
): Float {
    if (island.width <= 0f) return 0f
    var left = island.left
    repeat(appHandles.size) {
        val hit =
            appHandles.firstOrNull {
                !it.isEmpty &&
                    it.left < left + island.width &&
                    it.right > left &&
                    it.top < island.bottom &&
                    it.bottom > island.top
            } ?: return left - island.left
        left = if (isRtl) hit.left - gapPx - island.width else hit.right + gapPx
    }
    return left - island.left
}

internal fun QuickActionChipModel.PopupChip.isCallChip(): Boolean =
    (popupContent as? PopupContentModel.SystemEvent)?.kind == SystemEventKind.Call
