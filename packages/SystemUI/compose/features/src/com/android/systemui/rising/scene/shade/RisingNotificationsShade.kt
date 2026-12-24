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

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.theme.LocalAndroidColorScheme
import com.android.systemui.res.R
import com.android.systemui.statusbar.notification.stack.ui.view.NotificationScrollView

/**
 * The buttons at the bottom of the OneUI notification panel of Dual Shade, as in OneUI:
 * "Notification settings" on the start side and "Clear" on the end side, shown when there is a
 * notification to clear.
 */
@Composable
fun RisingOneUiNotificationsButtons(
    dependencies: RisingNotificationsShadeDependencies,
    stackScrollView: NotificationScrollView,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val hasClearable by
        dependencies.hasClearableNotifications.collectAsStateWithLifecycle(initialValue = false)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 12.dp),
    ) {
        RisingPanelPill(
            text = stringResource(R.string.rising_notification_panel_settings),
            onClick = { dependencies.openNotificationSettings(view) },
        )
        Spacer(Modifier.weight(1f).width(8.dp))
        if (hasClearable) {
            RisingPanelPill(
                text = stringResource(R.string.rising_notification_panel_clear),
                onClick = { dependencies.clearAllNotifications(stackScrollView) },
            )
        }
    }
}

@Composable
private fun RisingPanelPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = LocalAndroidColorScheme.current.surfaceEffect1,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(PaddingValues(horizontal = 16.dp, vertical = 10.dp)),
        )
    }
}
