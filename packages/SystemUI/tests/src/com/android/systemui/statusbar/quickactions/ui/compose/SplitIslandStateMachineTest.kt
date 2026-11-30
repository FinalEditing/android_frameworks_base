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

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.systemui.SysuiTestCase
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandFeatureSettings
import com.android.systemui.statusbar.quickactions.popups.shared.model.SystemEventKind
import com.android.systemui.statusbar.quickactions.screenrecord.shared.model.ScreenRecordPopupModel
import com.android.systemui.statusbar.quickactions.shared.model.PopupContentModel
import com.android.systemui.statusbar.quickactions.shared.model.QuickActionChipId
import com.android.systemui.statusbar.quickactions.shared.model.QuickActionChipModel
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith

@SmallTest
@RunWith(AndroidJUnit4::class)
class SplitIslandStateMachineTest : SysuiTestCase() {

    private fun chip(
        id: QuickActionChipId,
        content: PopupContentModel = PopupContentModel.None,
    ): QuickActionChipModel.PopupChip =
        QuickActionChipModel.PopupChip(
            chipId = id,
            icons = emptyList(),
            popupContent = content,
        )

    private fun callChip(id: String = "call:1"): QuickActionChipModel.PopupChip =
        chip(
            QuickActionChipId.SystemEvent(id),
            PopupContentModel.SystemEvent(
                kind = SystemEventKind.Call,
                title = "Caller",
                text = "",
                actions = emptyList(),
            ),
        )

    private fun screenRecordChip(): QuickActionChipModel.PopupChip =
        chip(
            QuickActionChipId.ScreenRecord,
            PopupContentModel.ScreenRecord(ScreenRecordPopupModel.Starting(3L)),
        )

    @Test
    fun reconcile_newestInMain_movesDisplacedPrimaryToCircle() {
        val media = chip(QuickActionChipId.MediaControl)
        val stopwatch = chip(QuickActionChipId.Stopwatch)

        val s1 =
            SplitIslandStateMachine.reconcile(
                previous = SplitIslandState(),
                chips = listOf(media),
                splitCircleEnabled = true,
                priorityRule = DynamicIslandFeatureSettings.PRIORITY_NEWEST_IN_MAIN,
            )
        assertThat(s1.primaryChipId).isEqualTo(QuickActionChipId.MediaControl)
        assertThat(s1.secondaryChipId).isNull()

        val s2 =
            SplitIslandStateMachine.reconcile(
                previous = s1,
                chips = listOf(media, stopwatch),
                splitCircleEnabled = true,
                priorityRule = DynamicIslandFeatureSettings.PRIORITY_NEWEST_IN_MAIN,
            )
        assertThat(s2.primaryChipId).isEqualTo(QuickActionChipId.Stopwatch)
        assertThat(s2.secondaryChipId).isEqualTo(QuickActionChipId.MediaControl)
    }

    @Test
    fun reconcile_keepMain_placesNewestInCircle() {
        val media = chip(QuickActionChipId.MediaControl)
        val stopwatch = chip(QuickActionChipId.Stopwatch)

        val s1 =
            SplitIslandStateMachine.reconcile(
                previous = SplitIslandState(),
                chips = listOf(media),
                splitCircleEnabled = true,
                priorityRule = DynamicIslandFeatureSettings.PRIORITY_KEEP_MAIN_NEWEST_IN_CIRCLE,
            )
        val s2 =
            SplitIslandStateMachine.reconcile(
                previous = s1,
                chips = listOf(media, stopwatch),
                splitCircleEnabled = true,
                priorityRule = DynamicIslandFeatureSettings.PRIORITY_KEEP_MAIN_NEWEST_IN_CIRCLE,
            )
        assertThat(s2.primaryChipId).isEqualTo(QuickActionChipId.MediaControl)
        assertThat(s2.secondaryChipId).isEqualTo(QuickActionChipId.Stopwatch)
    }

    @Test
    fun reconcile_priorityOrder_keepsCallOrRecordingInMain() {
        val media = chip(QuickActionChipId.MediaControl)
        val call = callChip()
        val flashlight = chip(QuickActionChipId.Flashlight)

        val s1 =
            SplitIslandStateMachine.reconcile(
                previous = SplitIslandState(),
                chips = listOf(media),
                splitCircleEnabled = true,
                priorityRule = DynamicIslandFeatureSettings.PRIORITY_CALL_AND_RECORDING_FIRST,
            )
        val s2 =
            SplitIslandStateMachine.reconcile(
                previous = s1,
                chips = listOf(media, call),
                splitCircleEnabled = true,
                priorityRule = DynamicIslandFeatureSettings.PRIORITY_CALL_AND_RECORDING_FIRST,
            )
        assertThat(s2.primaryChipId).isEqualTo(call.chipId)
        assertThat(s2.secondaryChipId).isEqualTo(QuickActionChipId.MediaControl)

        // Flashlight arriving after Call must not displace Call from main pill.
        val s3 =
            SplitIslandStateMachine.reconcile(
                previous = s2,
                chips = listOf(media, call, flashlight),
                splitCircleEnabled = true,
                priorityRule = DynamicIslandFeatureSettings.PRIORITY_CALL_AND_RECORDING_FIRST,
            )
        assertThat(s3.primaryChipId).isEqualTo(call.chipId)
        assertThat(s3.secondaryChipId).isEqualTo(QuickActionChipId.Flashlight)
    }

    @Test
    fun reconcile_splitDisabled_leavesSecondaryNull() {
        val chips = listOf(chip(QuickActionChipId.MediaControl), chip(QuickActionChipId.Alarm))
        val state =
            SplitIslandStateMachine.reconcile(
                previous = SplitIslandState(),
                chips = chips,
                splitCircleEnabled = false,
                priorityRule = DynamicIslandFeatureSettings.PRIORITY_NEWEST_IN_MAIN,
            )
        assertThat(state.primaryChipId).isEqualTo(QuickActionChipId.MediaControl)
        assertThat(state.secondaryChipId).isNull()
    }

    @Test
    fun cycleSecondary_threeOrMoreEvents_cyclesOnlyRemainingPool() {
        val media = chip(QuickActionChipId.MediaControl)
        val stopwatch = chip(QuickActionChipId.Stopwatch)
        val charging = chip(QuickActionChipId.Charging)
        val chips = listOf(media, stopwatch, charging)

        val initial =
            SplitIslandState(
                primaryChipId = media.chipId,
                secondaryChipId = stopwatch.chipId,
                knownChipIds = chips.map { it.chipId },
            )

        val next = SplitIslandStateMachine.cycleSecondary(initial, chips, direction = 1)
        assertThat(next.primaryChipId).isEqualTo(media.chipId)
        assertThat(next.secondaryChipId).isEqualTo(charging.chipId)

        val wrapped = SplitIslandStateMachine.cycleSecondary(next, chips, direction = 1)
        assertThat(wrapped.primaryChipId).isEqualTo(media.chipId)
        assertThat(wrapped.secondaryChipId).isEqualTo(stopwatch.chipId)
    }

    @Test
    fun cyclePrimary_neverCollidesWithSecondary() {
        val media = chip(QuickActionChipId.MediaControl)
        val stopwatch = chip(QuickActionChipId.Stopwatch)
        val chips = listOf(media, stopwatch)
        val initial =
            SplitIslandState(
                primaryChipId = media.chipId,
                secondaryChipId = stopwatch.chipId,
                knownChipIds = chips.map { it.chipId },
            )

        val cycled =
            SplitIslandStateMachine.cyclePrimary(
                state = initial,
                chips = chips,
                splitCircleEnabled = true,
                direction = 1,
            )
        assertThat(cycled.primaryChipId).isEqualTo(stopwatch.chipId)
        assertThat(cycled.secondaryChipId).isEqualTo(media.chipId)
    }

    @Test
    fun swapPrimaryAndSecondary_swapsBothChips() {
        val rec = screenRecordChip()
        val media = chip(QuickActionChipId.MediaControl)
        val chips = listOf(rec, media)
        val state =
            SplitIslandState(
                primaryChipId = rec.chipId,
                secondaryChipId = media.chipId,
                knownChipIds = chips.map { it.chipId },
            )

        val swapped = SplitIslandStateMachine.swapPrimaryAndSecondary(state, chips)
        assertThat(swapped.primaryChipId).isEqualTo(media.chipId)
        assertThat(swapped.secondaryChipId).isEqualTo(rec.chipId)
    }

    @Test
    fun resolveCircleOnRight_respectsSettingAndLayoutDirection() {
        assertThat(
                SplitIslandStateMachine.resolveCircleOnRight(
                    DynamicIslandFeatureSettings.CIRCLE_SIDE_AUTO,
                    isRtl = false,
                )
            )
            .isTrue()
        assertThat(
                SplitIslandStateMachine.resolveCircleOnRight(
                    DynamicIslandFeatureSettings.CIRCLE_SIDE_AUTO,
                    isRtl = true,
                )
            )
            .isFalse()
        assertThat(
                SplitIslandStateMachine.resolveCircleOnRight(
                    DynamicIslandFeatureSettings.CIRCLE_SIDE_LEFT,
                    isRtl = false,
                )
            )
            .isFalse()
        assertThat(
                SplitIslandStateMachine.resolveCircleOnRight(
                    DynamicIslandFeatureSettings.CIRCLE_SIDE_RIGHT,
                    isRtl = true,
                )
            )
            .isTrue()
    }

    @Test
    fun computeSplitPlacement_keepsMainOnCenterCameraAndPlacesCircleBeside() {
        val placement =
            SplitIslandStateMachine.computeSplitPlacement(
                maxWidth = 1080,
                mainWidth = 300,
                mainHeight = 96,
                circleWidth = 96,
                circleHeight = 96,
                gapPx = 18,
                hasCircle = true,
                circleOnRight = true,
                targetMainCenterX = 540f,
                centerCombinedPair = false,
                startAnchored = false,
                spanFullWidth = true,
                edgeMarginPx = 12,
            )

        assertThat(placement.mainX).isEqualTo(390)
        assertThat(placement.circleX).isEqualTo(708)
        assertThat(placement.contentLeft).isEqualTo(390)
        assertThat(placement.contentRight).isEqualTo(804)
    }

    @Test
    fun computeSplitPlacement_centerCombinedPair_balancesAroundCenter() {
        val placement =
            SplitIslandStateMachine.computeSplitPlacement(
                maxWidth = 1080,
                mainWidth = 300,
                mainHeight = 96,
                circleWidth = 96,
                circleHeight = 96,
                gapPx = 18,
                hasCircle = true,
                circleOnRight = true,
                targetMainCenterX = 540f,
                centerCombinedPair = true,
                startAnchored = false,
                spanFullWidth = true,
                edgeMarginPx = 12,
            )

        val totalWidth = 300 + 18 + 96
        val expectedLeft = 540 - totalWidth / 2
        assertThat(placement.mainX).isEqualTo(expectedLeft)
        assertThat(placement.circleX).isEqualTo(expectedLeft + 300 + 18)
    }
}
