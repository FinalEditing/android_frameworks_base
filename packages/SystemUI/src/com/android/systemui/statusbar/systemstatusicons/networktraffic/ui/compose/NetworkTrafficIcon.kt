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

package com.android.systemui.statusbar.systemstatusicons.networktraffic.ui.compose

import android.content.res.Configuration
import android.graphics.Typeface
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.android.systemui.statusbar.systemstatusicons.ui.viewmodel.SystemStatusIconViewModel

/**
 * The network traffic monitor: the speed over its unit, next to the arrows. It renders nothing while
 * there is no traffic to show. The width is fixed so that the other icons don't move with the speed.
 */
@Composable
fun NetworkTrafficIcon(
    viewModel: SystemStatusIconViewModel.NetworkTraffic,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    DisposableEffect(viewModel, view) {
        val handle =
            viewModel.addHost { view.isShown && view.windowVisibility == View.VISIBLE }
        onDispose { handle.dispose() }
    }

    val traffic = viewModel.traffic ?: return
    val fontFamily = rememberTrafficFontFamily()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .width(if (traffic.arrowsRes == null) 18.dp else 30.dp)
                .height(dimensionResource(com.android.internal.R.dimen.status_bar_icon_size_sp)),
    ) {
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
            TrafficText(traffic.speed, size = 7.dp, fontFamily)
            TrafficText(traffic.unit, size = 6.dp, fontFamily)
        }
        if (traffic.arrowsRes != null) {
            Icon(painter = painterResource(traffic.arrowsRes), contentDescription = null)
        }
    }
}

/** A line of text whose [size] does not follow the font scale, as it has to fit in the status bar. */
@Composable
private fun TrafficText(text: String, size: Dp, fontFamily: FontFamily) {
    Text(
        text = text,
        style =
            TextStyle(
                fontFamily = fontFamily,
                fontSize = with(LocalDensity.current) { size.toSp() },
                lineHeight = LINE_HEIGHT,
                lineHeightStyle =
                    LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.None,
                    ),
            ),
        maxLines = 1,
        softWrap = false,
        // A text that is too wide grows away from the arrows.
        modifier = Modifier.wrapContentWidth(Alignment.End, unbounded = true),
    )
}

/** The bold body font of the system, which follows the "Bold text" setting. */
@Composable
private fun rememberTrafficFontFamily(): FontFamily {
    val name = stringResource(com.android.internal.R.string.config_bodyFontFamily)
    val weightAdjustment = LocalConfiguration.current.fontWeightAdjustment
    return remember(name, weightAdjustment) {
        val weight =
            if (weightAdjustment == Configuration.FONT_WEIGHT_ADJUSTMENT_UNDEFINED) {
                FONT_WEIGHT
            } else {
                (FONT_WEIGHT + weightAdjustment).coerceIn(1, 1000)
            }
        FontFamily(Typeface.create(Typeface.create(name, Typeface.NORMAL), weight, false))
    }
}

private const val FONT_WEIGHT = 700

/** Close to the 0.95 line spacing of the font that the monitor has in the legacy status bar. */
private val LINE_HEIGHT = 1.1.em
