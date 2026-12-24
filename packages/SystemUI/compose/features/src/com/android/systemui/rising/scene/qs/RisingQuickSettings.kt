/*
 * Copyright (C) 2026 RisingOS Revived Android Project
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.rising.scene.qs

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import com.android.compose.animation.scene.ContentScope
import com.android.compose.lifecycle.DisposableEffectWithLifecycle
import com.android.compose.windowsizeclass.LocalWindowSizeClass
import com.android.systemui.notifications.ui.modifier.drawPunchHole
import com.android.systemui.qs.ui.viewmodel.QuickSettingsSceneContentViewModel
import com.android.systemui.res.R
import com.android.systemui.rising.scene.shade.RisingQsHeaderImageLayer
import com.android.systemui.shade.ui.composable.CollapsedShadeHeader
import com.android.systemui.shade.ui.composable.ExpandedShadeHeader
import com.android.systemui.shade.ui.viewmodel.ShadeHeaderViewModel
import com.android.systemui.statusbar.notification.stack.ui.viewmodel.NotificationsPlaceholderViewModel

/**
 * The expanded Quick Settings of the OneUI and Modular styles in the Quick Settings scene of the
 * single shade: the UI of their QS fragment below the shade header.
 */
@Composable
internal fun ContentScope.RisingQuickSettings(
    viewModel: QuickSettingsSceneContentViewModel,
    headerViewModel: ShadeHeaderViewModel,
    notificationsPlaceholderViewModel: NotificationsPlaceholderViewModel,
    host: RisingSceneQsHost,
) {
    RisingQsHeaderImageLayer(headerViewModel.risingQsHeaderImageInteractor)

    val scrimCornerRadiusPx =
        with(LocalDensity.current) {
            dimensionResource(R.dimen.notification_scrim_corner_radius).toPx()
        }

    DisposableEffectWithLifecycle(key1 = viewModel) {
        onDispose { viewModel.qsContainerViewModel.editModeViewModel.stopEditing() }
    }

    Box(
        Modifier.fillMaxSize().drawPunchHole {
            notificationsPlaceholderViewModel.singleShadeRoundedRect(scrimCornerRadiusPx)
        }
    ) {
        host.QuickSettings(
            scope = this@RisingQuickSettings,
            visible = isAlwaysComposedContentVisible(),
            modifier = Modifier.fillMaxSize().disableSwipesWhenScrolling(),
        )
        val isCustomizing by host.isCustomizing.collectAsStateWithLifecycle(initialValue = false)
        if (!viewModel.qsContainerViewModel.isEditing && !isCustomizing) {
            with(LocalWindowSizeClass.current) {
                if (isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)) {
                    CollapsedShadeHeader(viewModel = headerViewModel, isSplitShade = false)
                } else {
                    ExpandedShadeHeader(
                        viewModel = headerViewModel,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }
}
