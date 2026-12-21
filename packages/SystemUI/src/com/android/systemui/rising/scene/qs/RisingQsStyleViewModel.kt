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

package com.android.systemui.rising.scene.qs

import android.content.Context
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.qs.composefragment.OneUiTileStore
import com.android.systemui.qs.flags.MistQsMode
import com.android.systemui.qs.panels.ui.viewmodel.SectionEditModeViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The RisingOS Quick Settings styles. */
enum class RisingQsStyle {
    /** The RisingOS default: the OneUI layout with sections and the OneUI tile container. */
    OneUi,
    /** The Modular (Mist) style, selected with MistQsMode. */
    Modular;

    companion object {
        /** The style SystemUI was started with (MistQsMode restarts SystemUI when it changes). */
        val current: RisingQsStyle
            get() = if (MistQsMode.isEnabled) Modular else OneUi
    }
}

/**
 * State the RisingOS Quick Settings styles need inside the scene container Quick Settings content,
 * on top of Google's QuickSettingsContainerViewModel: the OneUI section layout and whether the
 * OneUI tile container is being edited. One instance belongs to one Quick Settings content (the
 * Quick Settings scene or the Dual Shade Quick Settings overlay).
 */
class RisingQsStyleViewModel
@Inject
constructor(
    @Application context: Context,
    val sectionEditModeViewModel: SectionEditModeViewModel,
    /** For the Modular style, see [RisingModularQsDependencies]. */
    val modular: RisingModularQsDependencies,
) {
    /**
     * The tiles inside the OneUI tile container, stored in the same preferences as the RisingOS
     * Quick Settings fragment uses. Composables call [OneUiTileStore.load] when they appear.
     */
    val oneUiTileStore =
        OneUiTileStore(context.getSharedPreferences(ONE_UI_PREFS, Context.MODE_PRIVATE))

    val style: RisingQsStyle
        get() = RisingQsStyle.current

    private val _isEditingOneUi = MutableStateFlow(false)
    val isEditingOneUi: StateFlow<Boolean> = _isEditingOneUi.asStateFlow()

    fun openOneUiEdit() {
        _isEditingOneUi.value = true
    }

    fun closeOneUiEdit() {
        _isEditingOneUi.value = false
    }

    private companion object {
        const val ONE_UI_PREFS = "qs_oneui_layout"
    }

    /** Leaves every RisingOS edit mode, for example when the Quick Settings content goes away. */
    fun stopEditing() {
        _isEditingOneUi.value = false
        sectionEditModeViewModel.stopEditingSections()
    }
}
