/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.systemui.statusbar.pipeline.shared.ui.composable

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.android.systemui.common.ui.compose.load
import com.android.systemui.res.R
import com.android.systemui.statusbar.pipeline.mobile.ui.compose.TextIcon
import com.android.systemui.statusbar.pipeline.mobile.ui.SignalIconLoader
import com.android.systemui.statusbar.pipeline.mobile.ui.SignalIconLoader.DotShapeStyle
import com.android.systemui.statusbar.pipeline.mobile.ui.model.DualSim
import com.android.systemui.statusbar.pipeline.mobile.ui.model.NetworkType
import com.android.systemui.statusbar.pipeline.mobile.ui.viewmodel.StackedMobileIconViewModel
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.BarBaseHeightFiveBarsSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.BarBaseHeightFourBarsSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.BarsLevelIncrementSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.BarsVerticalPaddingSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.ExclamationCutoutRadiusSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.ExclamationDiameterSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.ExclamationHeightSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.ExclamationHorizontalOffset
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.ExclamationVerticalSpacing
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.HdCallingBadgePaddingSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.HorizontalPaddingFiveBarsSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.HorizontalPaddingFourBarsSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.IconHeightSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.IconSpacingSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.IconWidthFiveBarsSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.IconWidthFourBarsSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.RatIndicatorPaddingSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.RoamingIconHeightSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.RoamingIconPaddingTopSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.SecondaryBarHeightSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.ThemedDotHeightSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.ThemedIconHeightSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.ThemedIconWidthSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.ThemedPrimaryMaxHeightSp
import com.android.systemui.statusbar.pipeline.shared.ui.composable.StackedMobileIconDimensions.ThemedVerticalGapSp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The dual sim icon that shows both connections stacked vertically with the active data connection
 * on top, or side-by-side trimmed theme icons when a custom signal/icon pack overlay is enabled.
 */
@Composable
fun StackedMobileIcon(viewModel: StackedMobileIconViewModel, modifier: Modifier = Modifier) {
    val dualSim = viewModel.dualSim ?: return

    val contentColor = LocalContentColor.current
    val horizontalArrangement = with(LocalDensity.current) { spacedBy(IconSpacingSp.toDp()) }

    Row(
        horizontalArrangement = horizontalArrangement,
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier.clearAndSetSemantics {
                viewModel.contentDescription?.let { contentDescription = it }
            },
    ) {
        viewModel.hdCallingBadge?.let {
            val height = with(LocalDensity.current) { IconHeightSp.toDp() }
            val paddingEnd = with(LocalDensity.current) { HdCallingBadgePaddingSp.toDp() }
            Image(
                painter = painterResource(it.resId),
                contentDescription = it.contentDescription?.load(),
                modifier = Modifier.padding(end = paddingEnd).height(height),
                colorFilter = ColorFilter.tint(contentColor, BlendMode.SrcIn),
                contentScale = ContentScale.FillHeight,
            )
        }

        if (viewModel.activityContainerVisible) {
            ActivityIndicators(
                isActivityInVisible = viewModel.activityInVisible,
                isActivityOutVisible = viewModel.activityOutVisible,
                color = contentColor,
            )
        }

        viewModel.networkTypeIcon?.let {
            // Provide the RAT context needed for the resource overlays
            val ratContext = viewModel.mobileContext ?: LocalContext.current
            key(ratContext) {
                CompositionLocalProvider(LocalContext provides ratContext) {
                    val height = with(LocalDensity.current) { IconHeightSp.toDp() }
                    val paddingEnd = with(LocalDensity.current) { RatIndicatorPaddingSp.toDp() }
                    when (it) {
                        is NetworkType.Drawable -> {
                            Image(
                                painter = painterResource(it.wrapped.resId),
                                contentDescription = null, // content description is set above
                                modifier =
                                    Modifier.height(height)
                                        .padding(end = paddingEnd)
                                        .clearAndSetSemantics {},
                                colorFilter = ColorFilter.tint(contentColor, BlendMode.SrcIn),
                                contentScale = ContentScale.FillHeight,
                            )
                        }

                        is NetworkType.Text -> {
                            it.text.load()?.let { text ->
                                TextIcon(text = text, modifier = Modifier.padding(end = paddingEnd))
                            }
                        }
                    }
                }
            }
        }

        if (viewModel.useCustomOverlays) {
            if (viewModel.useStackedThemedOverlays) {
                ThemedStackedMobileIcon(
                    viewModel = dualSim,
                    dotShapeStyle = viewModel.dotShapeStyle,
                    overlayVersion = viewModel.overlayVersion,
                    color = contentColor,
                    contentDescription = viewModel.contentDescription,
                )
            } else {
                StackedMobileIconOverlay(
                    viewModel = dualSim,
                    overlayVersion = viewModel.overlayVersion,
                    color = contentColor,
                    contentDescription = viewModel.contentDescription,
                )
            }
        } else {
            StackedMobileIconCanvas(
                viewModel = dualSim,
                color = contentColor,
                contentDescription = viewModel.contentDescription,
            )
        }

        if (viewModel.isRoamingVisible) {
            val height = with(LocalDensity.current) { RoamingIconHeightSp.toDp() }
            val paddingTop = with(LocalDensity.current) { RoamingIconPaddingTopSp.toDp() }
            Image(
                painter = painterResource(R.drawable.stat_sys_roaming_updated),
                contentDescription = null, // set on the top level Row
                modifier = Modifier.height(height).offset(y = paddingTop).clearAndSetSemantics {},
                colorFilter = ColorFilter.tint(contentColor, BlendMode.SrcIn),
                contentScale = ContentScale.FillHeight,
            )
        }
    }
}

@Composable
private fun rememberThemedSignalBitmap(
    loader: SignalIconLoader,
    level: Int,
    numberOfLevels: Int,
    overlayVersion: Int,
    targetHeightPx: Int,
): ImageBitmap? =
    remember(level, numberOfLevels, overlayVersion, targetHeightPx) {
        loader.loadThemedSignalBitmap(
            level = level,
            numberOfLevels = numberOfLevels,
            targetHeightPx = targetHeightPx,
        )?.asImageBitmap()
    }

@Composable
private fun StackedMobileIconOverlay(
    viewModel: DualSim,
    overlayVersion: Int,
    color: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val iconHeight = with(density) { IconHeightSp.toDp() }
    val targetHeightPx = with(density) { IconHeightSp.roundToPx() }
    val loader = remember(context) { SignalIconLoader.getInstance(context) }

    val primaryBitmap = rememberThemedSignalBitmap(
        loader = loader,
        level = viewModel.primary.level,
        numberOfLevels = viewModel.primary.numberOfLevels,
        overlayVersion = overlayVersion,
        targetHeightPx = targetHeightPx,
    )
    val secondaryBitmap = rememberThemedSignalBitmap(
        loader = loader,
        level = viewModel.secondary.level,
        numberOfLevels = viewModel.secondary.numberOfLevels,
        overlayVersion = overlayVersion,
        targetHeightPx = targetHeightPx,
    )

    if (primaryBitmap == null || secondaryBitmap == null) {
        StackedMobileIconCanvas(viewModel, color, contentDescription, modifier)
        return
    }

    val spacing = with(density) { spacedBy(IconSpacingSp.toDp()) }

    Row(
        horizontalArrangement = spacing,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Image(
            bitmap = primaryBitmap,
            contentDescription = contentDescription,
            modifier = Modifier.height(iconHeight),
            colorFilter = ColorFilter.tint(color, BlendMode.SrcIn),
            contentScale = ContentScale.FillHeight,
        )
        Image(
            bitmap = secondaryBitmap,
            contentDescription = null,
            modifier = Modifier.height(iconHeight),
            colorFilter = ColorFilter.tint(color, BlendMode.SrcIn),
            contentScale = ContentScale.FillHeight,
        )
    }
}

@Composable
private fun ThemedStackedMobileIcon(
    viewModel: DualSim,
    dotShapeStyle: DotShapeStyle,
    overlayVersion: Int,
    color: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val loader = remember(context) { SignalIconLoader.getInstance(context) }

    val primaryLevels = viewModel.primary.numberOfLevels
    val primaryLevel = viewModel.primary.level
    val secondaryBars = max(1, viewModel.secondary.numberOfLevels - 1)
    val dotCount = max(1, primaryLevels - 1)
    val normalizedSecondaryLevel =
        normalizeBarLevel(viewModel.secondary.level, secondaryBars, dotCount)

    val targetHeightPx = with(density) { ThemedPrimaryMaxHeightSp.roundToPx().coerceAtLeast(16) }
    val primaryBitmap = rememberThemedSignalBitmap(
        loader = loader,
        level = primaryLevel,
        numberOfLevels = primaryLevels,
        overlayVersion = overlayVersion,
        targetHeightPx = targetHeightPx,
    )

    if (primaryBitmap == null) {
        StackedMobileIconCanvas(
            viewModel = viewModel,
            color = color,
            contentDescription = contentDescription,
            modifier = modifier,
        )
        return
    }

    val iconSize = with(density) { ThemedIconWidthSp.toDp() to ThemedIconHeightSp.toDp() }
    val tintFilter = remember(color) { ColorFilter.tint(color, BlendMode.SrcIn) }

    Canvas(
        modifier
            .width(iconSize.first)
            .height(iconSize.second)
            .semantics { contentDescription?.let { this.contentDescription = it } }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    ) {
        val rtl = layoutDirection == LayoutDirection.Rtl
        scale(if (rtl) -1f else 1f, 1f) {
            val dotHeightPx = ThemedDotHeightSp.toPx()
            val verticalGapPx = ThemedVerticalGapSp.toPx()
            val maxPrimaryHeightPx = size.height - dotHeightPx - verticalGapPx

            // Scale trimmed primary themed icon proportionally inside upper area
            val srcW = primaryBitmap.width.toFloat().coerceAtLeast(1f)
            val srcH = primaryBitmap.height.toFloat().coerceAtLeast(1f)
            val scaleFactor = min(size.width / srcW, maxPrimaryHeightPx / srcH)
            val dstW = (srcW * scaleFactor).roundToInt().coerceAtLeast(1)
            val dstH = (srcH * scaleFactor).roundToInt().coerceAtLeast(1)
            val dstX = ((size.width - dstW) / 2f).roundToInt()
            val dstY = (maxPrimaryHeightPx - dstH).roundToInt().coerceAtLeast(0)

            drawImage(
                image = primaryBitmap,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(primaryBitmap.width, primaryBitmap.height),
                dstOffset = IntOffset(dstX, dstY),
                dstSize = IntSize(dstW, dstH),
                colorFilter = tintFilter,
            )

            // Secondary SIM dots aligned underneath the primary themed icon
            val dotGapPx = if (dotCount >= 5) 1.5.sp.toPx() else 2.sp.toPx()
            val totalDotsGapPx = dotGapPx * (dotCount - 1)
            val dotWidthPx = (size.width - totalDotsGapPx) / dotCount
            val dotYOffsetPx = size.height - dotHeightPx

            var xOffsetPx = 0f
            for (bar in 1..dotCount) {
                val dotColor =
                    if (normalizedSecondaryLevel >= bar) color else color.copy(alpha = 0.3f)
                when (dotShapeStyle) {
                    DotShapeStyle.CIRCLE -> {
                        val radius = min(dotWidthPx, dotHeightPx) / 2f
                        drawCircle(
                            color = dotColor,
                            radius = radius,
                            center = Offset(xOffsetPx + dotWidthPx / 2f, dotYOffsetPx + dotHeightPx / 2f),
                        )
                    }
                    DotShapeStyle.SHARP -> {
                        drawRoundRect(
                            color = dotColor,
                            topLeft = Offset(xOffsetPx, dotYOffsetPx),
                            size = Size(dotWidthPx, dotHeightPx),
                            cornerRadius = CornerRadius(0.5.sp.toPx()),
                        )
                    }
                    DotShapeStyle.PILL -> {
                        val corner = min(dotWidthPx, dotHeightPx) / 2f
                        drawRoundRect(
                            color = dotColor,
                            topLeft = Offset(xOffsetPx, dotYOffsetPx),
                            size = Size(dotWidthPx, dotHeightPx),
                            cornerRadius = CornerRadius(corner),
                        )
                    }
                }
                xOffsetPx += dotWidthPx + dotGapPx
            }

            if (viewModel.primary.showExclamationMark) {
                drawExclamationCutout(color)
            }
        }
    }
}

@Composable
private fun StackedMobileIconCanvas(
    viewModel: DualSim,
    color: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    // Removing 1 to get the real number of bars
    val primaryBars = max(1, viewModel.primary.numberOfLevels - 1)
    val secondaryBars = max(1, viewModel.secondary.numberOfLevels - 1)
    val numberOfBars = max(primaryBars, secondaryBars)
    val normalizedSecondaryLevel =
        normalizeBarLevel(viewModel.secondary.level, secondaryBars, numberOfBars)
    val normalizedPrimaryLevel =
        normalizeBarLevel(viewModel.primary.level, primaryBars, numberOfBars)

    val dimensions = if (numberOfBars >= 5) FiveBarsDimensions else FourBarsDimensions
    val iconSize =
        with(LocalDensity.current) { dimensions.totalWidth.toDp() to IconHeightSp.toDp() }

    Canvas(
        modifier.width(iconSize.first).height(iconSize.second).graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
        val rtl = layoutDirection == LayoutDirection.Rtl
        scale(if (rtl) -1f else 1f, 1f) {
            val verticalPaddingPx = BarsVerticalPaddingSp.roundToPx()
            val horizontalPaddingPx = dimensions.barsHorizontalPadding.roundToPx()
            val totalPaddingWidthPx = horizontalPaddingPx * (numberOfBars - 1)

            val barWidthPx = (size.width - totalPaddingWidthPx) / numberOfBars
            val dotHeightPx = SecondaryBarHeightSp.toPx()
            val baseBarHeightPx = dimensions.barBaseHeight.toPx()

            var xOffsetPx = 0f
            val dotYOffsetPx = size.height - dotHeightPx
            for (bar in 1..numberOfBars) {
                // Bottom pill dots representing secondary sim
                drawMobileIconBar(
                    level = normalizedSecondaryLevel,
                    bar = bar,
                    topLeft = Offset(xOffsetPx, dotYOffsetPx),
                    size = Size(barWidthPx, dotHeightPx),
                    activeColor = color,
                )

                // Top ascending pill bars representing primary (active data) sim
                val barHeightPx = baseBarHeightPx + (BarsLevelIncrementSp.toPx() * (bar - 1))
                val barYOffsetPx = dotYOffsetPx - verticalPaddingPx - barHeightPx
                drawMobileIconBar(
                    level = normalizedPrimaryLevel,
                    bar = bar,
                    topLeft = Offset(xOffsetPx, barYOffsetPx),
                    size = Size(barWidthPx, barHeightPx),
                    activeColor = color,
                )

                xOffsetPx += barWidthPx + horizontalPaddingPx
            }

            if (viewModel.primary.showExclamationMark) {
                drawExclamationCutout(color)
            }
        }
    }
}

private fun normalizeBarLevel(level: Int, sourceBars: Int, targetBars: Int): Int {
    if (level <= 0) return 0
    if (sourceBars == targetBars) return level.coerceIn(0, targetBars)
    return Math.round(level.toFloat() * targetBars.toFloat() / sourceBars.toFloat())
        .coerceIn(1, targetBars)
}

private fun DrawScope.drawMobileIconBar(
    level: Int,
    bar: Int,
    topLeft: Offset,
    size: Size,
    activeColor: Color,
    inactiveColor: Color = activeColor.copy(alpha = .3f),
    cornerRadius: CornerRadius = CornerRadius(min(size.width, size.height) / 2),
) {
    drawRoundRect(
        color = if (level >= bar) activeColor else inactiveColor,
        topLeft = topLeft,
        size = size,
        cornerRadius = cornerRadius,
    )
}

private fun DrawScope.drawExclamationCutout(color: Color) {
    // Exclamation mark is bottom aligned with the canvas
    val exclamationDiameterPx = ExclamationDiameterSp.toPx()
    val exclamationRadiusPx = ExclamationDiameterSp.toPx() / 2
    val exclamationTotalHeight =
        ExclamationHeightSp.toPx() + ExclamationVerticalSpacing.toPx() + exclamationDiameterPx
    val exclamationDotCenter =
        Offset(size.width - ExclamationHorizontalOffset.toPx(), size.height - exclamationRadiusPx)
    val exclamationMarkTopLeft =
        Offset(exclamationDotCenter.x - exclamationRadiusPx, size.height - exclamationTotalHeight)
    val exclamationCornerRadius = CornerRadius(exclamationRadiusPx)
    val cutoutCenter = Offset(exclamationDotCenter.x, size.height - (exclamationTotalHeight / 2))

    // Transparent cutout
    drawCircle(
        color = Color.Transparent,
        radius = ExclamationCutoutRadiusSp.toPx(),
        center = cutoutCenter,
        blendMode = BlendMode.SrcIn,
    )

    // Top bar for the exclamation mark
    drawRoundRect(
        color = color,
        topLeft = exclamationMarkTopLeft,
        size = Size(exclamationDiameterPx, ExclamationHeightSp.toPx()),
        cornerRadius = exclamationCornerRadius,
    )

    // Bottom circle for the exclamation mark
    drawCircle(color = color, center = exclamationDotCenter, radius = exclamationRadiusPx)
}

private abstract class BarsDependentDimensions(
    val totalWidth: TextUnit,
    val barsHorizontalPadding: TextUnit,
    val barBaseHeight: TextUnit,
)

private object FourBarsDimensions :
    BarsDependentDimensions(
        IconWidthFourBarsSp,
        HorizontalPaddingFourBarsSp,
        BarBaseHeightFourBarsSp,
    )

private object FiveBarsDimensions :
    BarsDependentDimensions(
        IconWidthFiveBarsSp,
        HorizontalPaddingFiveBarsSp,
        BarBaseHeightFiveBarsSp,
    )

private object StackedMobileIconDimensions {
    // Common dimensions matching Lunaris-AOSP & NewStatusBarIcons baseline
    val IconHeightSp = 12.sp
    val IconSpacingSp = 2.sp
    val BarsVerticalPaddingSp = 1.5.sp
    val BarsLevelIncrementSp = 1.sp
    val SecondaryBarHeightSp = 3.sp
    val RatIndicatorPaddingSp = 4.sp // 6.sp total between RAT and bars
    val HdCallingBadgePaddingSp = 4.sp // 6.sp total after the HD calling badge
    val RoamingIconHeightSp = 10.sp
    val RoamingIconPaddingTopSp = 1.sp

    // Optional stacked themed icon dimensions
    val ThemedIconHeightSp = 14.sp
    val ThemedIconWidthSp = 16.5.sp
    val ThemedDotHeightSp = 2.75.sp
    val ThemedVerticalGapSp = 1.5.sp
    val ThemedPrimaryMaxHeightSp = 9.75.sp

    // Exclamation cutout dimensions
    val ExclamationCutoutRadiusSp = 5.sp
    val ExclamationDiameterSp = 1.5.sp
    val ExclamationHeightSp = 4.5.sp
    val ExclamationVerticalSpacing = 1.sp
    val ExclamationHorizontalOffset = 1.sp

    // Dimensions dependent on the number of total bars
    val IconWidthFiveBarsSp = 18.5.sp
    val IconWidthFourBarsSp = 16.sp
    val HorizontalPaddingFiveBarsSp = 1.5.sp
    val HorizontalPaddingFourBarsSp = 2.sp
    val BarBaseHeightFiveBarsSp = 3.5.sp
    val BarBaseHeightFourBarsSp = 4.5.sp
}
