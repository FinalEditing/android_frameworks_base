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

import androidx.compose.ui.graphics.Color
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandFeatureSettings
import com.android.systemui.statusbar.quickactions.popups.shared.model.SystemEventKind
import com.android.systemui.statusbar.quickactions.shared.model.PopupContentModel
import com.android.systemui.statusbar.quickactions.shared.model.QuickActionChipId
import com.android.systemui.statusbar.quickactions.shared.model.QuickActionChipModel
import kotlin.math.roundToInt

/**
 * Tracks which chip occupies the main pill versus the detached secondary circle, preserving the
 * invariant that both chips stay distinct whenever at least two chips are active.
 */
internal data class SplitIslandState(
    val primaryChipId: QuickActionChipId? = null,
    val secondaryChipId: QuickActionChipId? = null,
    val knownChipIds: List<QuickActionChipId> = emptyList(),
)

/** Which island bubble originated the currently open popup. */
internal enum class IslandPopupOrigin {
    MAIN,
    CIRCLE,
}

/** Pixel placement of the main pill and optional secondary circle inside the island container. */
internal data class SplitIslandPlacement(
    val layoutWidth: Int,
    val layoutHeight: Int,
    val mainX: Int,
    val mainY: Int,
    val circleX: Int,
    val circleY: Int,
    val hasCircle: Boolean,
    val contentLeft: Int,
    val contentRight: Int,
)

internal object SplitIslandStateMachine {

    fun reconcile(
        previous: SplitIslandState,
        chips: List<QuickActionChipModel.PopupChip>,
        splitCircleEnabled: Boolean,
        priorityRule: Int,
    ): SplitIslandState {
        val currentIds = chips.map { it.chipId }
        if (currentIds.isEmpty()) {
            return SplitIslandState(knownChipIds = emptyList())
        }

        val isInitialBatch = previous.knownChipIds.isEmpty()
        val newestId =
            if (isInitialBatch) null else currentIds.lastOrNull { it !in previous.knownChipIds }

        val prevPrimaryValid = previous.primaryChipId?.takeIf { it in currentIds }
        val prevSecondaryValid =
            previous.secondaryChipId?.takeIf { it in currentIds && it != prevPrimaryValid }

        val newPrimary: QuickActionChipId =
            when {
                !splitCircleEnabled ->
                    newestId ?: prevPrimaryValid ?: currentIds.first()
                isInitialBatch || prevPrimaryValid == null ->
                    pickPreferredPrimary(chips, priorityRule) ?: currentIds.first()
                newestId != null ->
                    when (priorityRule) {
                        DynamicIslandFeatureSettings.PRIORITY_KEEP_MAIN_NEWEST_IN_CIRCLE ->
                            prevPrimaryValid
                        DynamicIslandFeatureSettings.PRIORITY_CALL_AND_RECORDING_FIRST -> {
                            val newestChip = chips.firstOrNull { it.chipId == newestId }
                            val currentPrimaryChip =
                                chips.firstOrNull { it.chipId == prevPrimaryValid }
                            if (
                                newestChip.isHighPriorityIslandChip() &&
                                    !currentPrimaryChip.isHighPriorityIslandChip()
                            ) {
                                newestId
                            } else {
                                prevPrimaryValid
                            }
                        }
                        else -> newestId
                    }
                else -> prevPrimaryValid
            }

        if (!splitCircleEnabled || currentIds.size < 2) {
            return SplitIslandState(
                primaryChipId = newPrimary,
                secondaryChipId = null,
                knownChipIds = currentIds,
            )
        }

        val remainingIds = currentIds.filter { it != newPrimary }
        val newSecondary: QuickActionChipId =
            when {
                // New chip arrived and displaced the previous primary -> move displaced primary to circle.
                newestId != null &&
                    newPrimary == newestId &&
                    prevPrimaryValid != null &&
                    prevPrimaryValid in remainingIds -> prevPrimaryValid
                // New chip arrived while primary stayed put -> show the newest chip in the circle.
                newestId != null && newestId in remainingIds -> newestId
                // Preserve existing secondary if it is still distinct from primary.
                prevSecondaryValid != null && prevSecondaryValid in remainingIds -> prevSecondaryValid
                // Fallback to first available chip in remaining pool.
                else -> remainingIds.first()
            }

        return SplitIslandState(
            primaryChipId = newPrimary,
            secondaryChipId = newSecondary,
            knownChipIds = currentIds,
        )
    }

    fun cyclePrimary(
        state: SplitIslandState,
        chips: List<QuickActionChipModel.PopupChip>,
        splitCircleEnabled: Boolean,
        direction: Int,
    ): SplitIslandState {
        if (chips.size <= 1) return state
        val currentIdx = chips.indexOfFirst { it.chipId == state.primaryChipId }.coerceAtLeast(0)
        val nextPrimary = chips[(currentIdx + direction).mod(chips.size)].chipId
        if (!splitCircleEnabled) {
            return state.copy(primaryChipId = nextPrimary, secondaryChipId = null)
        }
        val nextSecondary =
            if (nextPrimary == state.secondaryChipId) {
                state.primaryChipId?.takeIf { it != nextPrimary && chips.any { c -> c.chipId == it } }
                    ?: chips.firstOrNull { it.chipId != nextPrimary }?.chipId
            } else {
                state.secondaryChipId?.takeIf { it != nextPrimary && chips.any { c -> c.chipId == it } }
                    ?: chips.firstOrNull { it.chipId != nextPrimary }?.chipId
            }
        return state.copy(primaryChipId = nextPrimary, secondaryChipId = nextSecondary)
    }

    fun cycleSecondary(
        state: SplitIslandState,
        chips: List<QuickActionChipModel.PopupChip>,
        direction: Int,
    ): SplitIslandState {
        val pool = secondaryPool(chips, state.primaryChipId)
        if (pool.size <= 1) return state
        val currentIdx = pool.indexOfFirst { it.chipId == state.secondaryChipId }.coerceAtLeast(0)
        val nextSecondary = pool[(currentIdx + direction).mod(pool.size)].chipId
        return state.copy(secondaryChipId = nextSecondary)
    }

    fun swapPrimaryAndSecondary(
        state: SplitIslandState,
        chips: List<QuickActionChipModel.PopupChip>,
    ): SplitIslandState {
        val primary = state.primaryChipId ?: return state
        val secondary = state.secondaryChipId ?: return state
        if (primary == secondary) return state
        if (chips.none { it.chipId == primary } || chips.none { it.chipId == secondary }) {
            return state
        }
        return state.copy(primaryChipId = secondary, secondaryChipId = primary)
    }

    fun secondaryPool(
        chips: List<QuickActionChipModel.PopupChip>,
        primaryChipId: QuickActionChipId?,
    ): List<QuickActionChipModel.PopupChip> =
        if (primaryChipId == null) emptyList() else chips.filter { it.chipId != primaryChipId }

    fun resolveCircleOnRight(circleSideSetting: Int, isRtl: Boolean): Boolean =
        when (circleSideSetting) {
            DynamicIslandFeatureSettings.CIRCLE_SIDE_LEFT -> false
            DynamicIslandFeatureSettings.CIRCLE_SIDE_RIGHT -> true
            else -> !isRtl
        }

    fun computeSplitPlacement(
        maxWidth: Int,
        mainWidth: Int,
        mainHeight: Int,
        circleWidth: Int,
        circleHeight: Int,
        gapPx: Int,
        hasCircle: Boolean,
        circleOnRight: Boolean,
        targetMainCenterX: Float?,
        centerCombinedPair: Boolean,
        startAnchored: Boolean,
        spanFullWidth: Boolean,
        edgeMarginPx: Int,
    ): SplitIslandPlacement {
        val layoutHeight = if (hasCircle) maxOf(mainHeight, circleHeight) else mainHeight
        val mainY = (layoutHeight - mainHeight) / 2
        val circleY = (layoutHeight - circleHeight) / 2

        if (!hasCircle) {
            val mainX =
                when {
                    startAnchored || !spanFullWidth -> 0
                    targetMainCenterX != null ->
                        (targetMainCenterX - mainWidth / 2f)
                            .roundToInt()
                            .coerceIn(
                                edgeMarginPx,
                                (maxWidth - mainWidth - edgeMarginPx).coerceAtLeast(edgeMarginPx),
                            )
                    else -> ((maxWidth - mainWidth) / 2f).roundToInt().coerceAtLeast(0)
                }
            val width = if (spanFullWidth) maxWidth.coerceAtLeast(mainWidth) else mainWidth
            return SplitIslandPlacement(
                layoutWidth = width,
                layoutHeight = layoutHeight,
                mainX = mainX,
                mainY = mainY,
                circleX = 0,
                circleY = 0,
                hasCircle = false,
                contentLeft = mainX,
                contentRight = mainX + mainWidth,
            )
        }

        val combinedWidth = mainWidth + gapPx + circleWidth
        if (startAnchored || !spanFullWidth) {
            val mainX = if (circleOnRight || startAnchored) 0 else circleWidth + gapPx
            val circleX = if (circleOnRight || startAnchored) mainWidth + gapPx else 0
            return SplitIslandPlacement(
                layoutWidth = combinedWidth,
                layoutHeight = layoutHeight,
                mainX = mainX,
                mainY = mainY,
                circleX = circleX,
                circleY = circleY,
                hasCircle = true,
                contentLeft = 0,
                contentRight = combinedWidth,
            )
        }

        val rawMainX: Int =
            if (targetMainCenterX != null && !centerCombinedPair) {
                (targetMainCenterX - mainWidth / 2f).roundToInt()
            } else {
                val pairCenterX = targetMainCenterX ?: (maxWidth / 2f)
                val pairLeft = (pairCenterX - combinedWidth / 2f).roundToInt()
                if (circleOnRight) pairLeft else pairLeft + circleWidth + gapPx
            }

        val minMainX =
            if (circleOnRight) edgeMarginPx else edgeMarginPx + circleWidth + gapPx
        val maxMainX =
            if (circleOnRight) {
                (maxWidth - edgeMarginPx - mainWidth - gapPx - circleWidth).coerceAtLeast(minMainX)
            } else {
                (maxWidth - edgeMarginPx - mainWidth).coerceAtLeast(minMainX)
            }
        val mainX = rawMainX.coerceIn(minMainX, maxMainX)
        val circleX = if (circleOnRight) mainX + mainWidth + gapPx else mainX - gapPx - circleWidth
        val contentLeft = minOf(mainX, circleX)
        val contentRight = maxOf(mainX + mainWidth, circleX + circleWidth)

        return SplitIslandPlacement(
            layoutWidth = maxWidth.coerceAtLeast(combinedWidth),
            layoutHeight = layoutHeight,
            mainX = mainX,
            mainY = mainY,
            circleX = circleX,
            circleY = circleY,
            hasCircle = true,
            contentLeft = contentLeft,
            contentRight = contentRight,
        )
    }

    private fun pickPreferredPrimary(
        chips: List<QuickActionChipModel.PopupChip>,
        priorityRule: Int,
    ): QuickActionChipId? {
        if (priorityRule == DynamicIslandFeatureSettings.PRIORITY_CALL_AND_RECORDING_FIRST) {
            chips.firstOrNull { it.isHighPriorityIslandChip() }?.let { return it.chipId }
        }
        return chips.firstOrNull()?.chipId
    }

    private fun QuickActionChipModel.PopupChip?.isHighPriorityIslandChip(): Boolean {
        if (this == null) return false
        return when (val content = popupContent) {
            is PopupContentModel.ScreenRecord -> true
            is PopupContentModel.SystemEvent -> content.kind == SystemEventKind.Call
            else -> false
        }
    }
}

/** Shared semantic accent color for any dynamic island chip. */
internal fun QuickActionChipModel.PopupChip.resolveAccentColor(
    fallback: Color = Color.White,
): Color =
    contentTint
        ?: when (val content = popupContent) {
            is PopupContentModel.Media -> IslandAccents.Music
            is PopupContentModel.ScreenRecord -> IslandAccents.Recording
            is PopupContentModel.Stopwatch -> IslandAccents.Stopwatch
            is PopupContentModel.Alarm -> IslandAccents.Alarm
            is PopupContentModel.Flashlight -> IslandAccents.Flashlight
            is PopupContentModel.Charging -> IslandAccents.Battery
            is PopupContentModel.LiveScore -> IslandAccents.Score
            is PopupContentModel.SystemEvent ->
                content.accent
                    ?: when (content.kind) {
                        SystemEventKind.Call -> IslandAccents.Calls
                        SystemEventKind.Bluetooth,
                        SystemEventKind.Hotspot,
                        SystemEventKind.Vpn -> IslandAccents.Connectivity
                        SystemEventKind.LiveUpdate -> IslandAccents.Notifications
                    }
            PopupContentModel.None -> fallback
        }
