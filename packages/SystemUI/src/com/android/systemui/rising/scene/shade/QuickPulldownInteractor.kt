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

package com.android.systemui.rising.scene.shade

import androidx.compose.ui.unit.LayoutDirection
import com.android.compose.animation.scene.Edge
import com.android.compose.animation.scene.Swipe
import com.android.compose.animation.scene.SwipeSource
import com.android.compose.animation.scene.UserAction
import com.android.compose.animation.scene.UserActionResult
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.qs.flags.MistQsMode
import com.android.systemui.qs.panels.data.repository.AxQsSettingsRepository
import com.android.systemui.qs.panels.shared.model.AxQsPanelMode
import com.android.systemui.scene.shared.model.Scenes
import com.android.systemui.scene.ui.viewmodel.SceneContainerArea
import com.android.systemui.shade.shared.model.ShadeMode
import com.android.systemui.util.settings.repository.LineageSystemSettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import lineageos.providers.LineageSettings

/**
 * Quick pulldown for the scene container: a one finger swipe down on the status bar opens Quick
 * Settings directly instead of the notification shade.
 *
 * The side options need the scene container to tell two areas of the display apart, like it does for
 * Dual Shade. [QuickPulldownMode.splitRatio] says where one ends and the other starts.
 */
@SysUISingleton
class QuickPulldownInteractor
@Inject
constructor(
    @Application applicationScope: CoroutineScope,
    lineageSystemSettingsRepository: LineageSystemSettingsRepository,
    qsSettings: AxQsSettingsRepository,
) {
    val mode: StateFlow<QuickPulldownMode> =
        combine(
                lineageSystemSettingsRepository.intSetting(
                    LineageSettings.System.STATUS_BAR_QUICK_QS_PULLDOWN,
                    0,
                ),
                qsSettings.panelMode,
                qsSettings.quickPanelOnLeft,
            ) { setting, panelMode, isQsOnLeft ->
                when {
                    // The split of the Modular style: each half opens its own panel.
                    !MistQsMode.isEnabled || panelMode != AxQsPanelMode.SEPARATE ->
                        QuickPulldownMode.fromSetting(setting)
                    isQsOnLeft -> QuickPulldownMode.LeftHalf
                    else -> QuickPulldownMode.RightHalf
                }
            }
            .stateIn(applicationScope, SharingStarted.Eagerly, QuickPulldownMode.Off)

    /**
     * Extra user actions for the scenes the shade is pulled from while the device is unlocked
     * ([Scenes.Gone] and the occluded scene). Only the single shade has a separate Quick Settings
     * scene, so the other shade modes get nothing.
     */
    fun actions(
        shadeMode: ShadeMode,
        mode: QuickPulldownMode,
    ): List<Pair<UserAction, UserActionResult>> {
        if (shadeMode !is ShadeMode.Single) return emptyList()
        val toQs = UserActionResult(Scenes.QuickSettings)
        val areas =
            when (mode) {
                QuickPulldownMode.Off -> return emptyList()
                QuickPulldownMode.End ->
                    listOf(SceneContainerArea.EndHalf, SceneContainerArea.TopEdgeEndHalf)
                QuickPulldownMode.Start ->
                    listOf(SceneContainerArea.StartHalf, SceneContainerArea.TopEdgeStartHalf)
                QuickPulldownMode.LeftHalf ->
                    listOf(
                        PhysicalArea(SceneContainerArea.Resolved.LeftHalf),
                        PhysicalArea(SceneContainerArea.Resolved.TopEdgeLeftHalf),
                    )
                QuickPulldownMode.RightHalf ->
                    listOf(
                        PhysicalArea(SceneContainerArea.Resolved.RightHalf),
                        PhysicalArea(SceneContainerArea.Resolved.TopEdgeRightHalf),
                    )
                QuickPulldownMode.Anywhere ->
                    return listOf(Swipe.Down to toQs, Swipe.Down(fromSource = Edge.Top) to toQs)
            }
        return areas.map { area -> Swipe.Down(fromSource = area) to toQs } +
            // The split areas replace Edge.Top, which two fingers open Quick Settings from.
            listOf(SceneContainerArea.TopEdgeStartHalf, SceneContainerArea.TopEdgeEndHalf).map {
                Swipe.Down(fromSource = it, pointerCount = 2) to toQs
            }
    }

    /** An area on a fixed side of the display, also in right-to-left languages. */
    private data class PhysicalArea(private val area: SceneContainerArea.Resolved) : SwipeSource {
        override fun resolve(layoutDirection: LayoutDirection) = area
    }
}

/**
 * Values of [LineageSettings.System.STATUS_BAR_QUICK_QS_PULLDOWN] and the split of the Modular
 * style.
 *
 * @param splitRatio where the display is split into two areas, as a fraction of its width from the
 *   start side, or null if one finger does the same everywhere.
 */
enum class QuickPulldownMode(val splitRatio: Float? = null) {
    Off,
    /** "Right" in the setting: the last quarter, mirrored in RTL like the legacy shade. */
    End(splitRatio = 0.75f),
    /** "Left" in the setting: the first quarter. */
    Start(splitRatio = 0.25f),
    Anywhere,
    /** The Modular split with Quick Settings on the left, in any layout direction. */
    LeftHalf(splitRatio = 0.5f),
    /** The Modular split with Quick Settings on the right, in any layout direction. */
    RightHalf(splitRatio = 0.5f);

    companion object {
        fun fromSetting(value: Int): QuickPulldownMode =
            when (value) {
                1 -> End
                2 -> Start
                3 -> Anywhere
                else -> Off
            }
    }
}
