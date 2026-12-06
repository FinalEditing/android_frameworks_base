/*
 * Copyright (C) 2026 RisingOS (revived) Android Project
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

package com.android.systemui.qs.panels.ui.compose

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal fun Modifier.axQsScrollEdgeFade(
    scrollState: ScrollState,
    fadeLength: Dp = 100.dp,
): Modifier =
    this.graphicsLayer {
            compositingStrategy =
                if (scrollState.maxValue > 0) CompositingStrategy.Offscreen
                else CompositingStrategy.Auto
        }
        .drawWithContent {
            drawContent()

            val maxScroll = scrollState.maxValue
            if (maxScroll <= 0) return@drawWithContent

            val scrollY = scrollState.value
            val fadeH = fadeLength.toPx().coerceAtMost(size.height / 2f)
            if (fadeH <= 0f) return@drawWithContent

            if (scrollY > 0) {
                val progress = (scrollY.toFloat() / fadeH).coerceIn(0f, 1f)
                drawRect(
                    brush =
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black),
                            startY = 0f,
                            endY = fadeH * progress,
                        ),
                    size = size.copy(height = fadeH),
                    blendMode = BlendMode.DstIn,
                )
            }

            if (scrollY < maxScroll) {
                val distToBottom = (maxScroll - scrollY).toFloat()
                val progress = (distToBottom / fadeH).coerceIn(0f, 1f)
                drawRect(
                    brush =
                        Brush.verticalGradient(
                            colors = listOf(Color.Black, Color.Transparent),
                            startY = size.height - fadeH * progress,
                            endY = size.height,
                        ),
                    topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - fadeH),
                    size = size.copy(height = fadeH),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
