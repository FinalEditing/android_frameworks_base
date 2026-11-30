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

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.systemui.common.shared.model.Icon as IconModel
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandConfig
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandFeatureSettings
import com.android.systemui.statusbar.quickactions.popups.shared.model.SystemEventKind
import com.android.systemui.statusbar.quickactions.shared.model.PopupContentModel
import com.android.systemui.statusbar.quickactions.shared.model.QuickActionChipModel
import kotlin.math.abs
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Detached secondary circular/squircle island rendered beside the main pill when multiple events
 * are active simultaneously. Handles elastic detach/merge animations, multi-event cycling,
 * live progress arcs, audio waveforms, and ColorOS/Default surface styles.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SecondaryIslandCircleSlot(
    chip: QuickActionChipModel.PopupChip?,
    visible: Boolean,
    poolSize: Int,
    poolIndex: Int,
    cycleDirection: Int,
    circleOnRight: Boolean,
    cutoutSpec: DynamicIslandCutoutSpec,
    cos: Boolean,
    config: DynamicIslandConfig,
    onCircleBoundsChanged: (Rect) -> Unit,
    onTap: (QuickActionChipModel.PopupChip) -> Unit,
    onLongPress: (QuickActionChipModel.PopupChip) -> Unit,
    onSwipe: (QuickActionChipModel.PopupChip, Int) -> Unit,
    onHide: (QuickActionChipModel.PopupChip) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Retain the last displayed chip while the exit animation runs so it merges smoothly.
    val leaving = remember { arrayOfNulls<QuickActionChipModel.PopupChip>(1) }
    var present by remember { mutableStateOf(false) }
    if (chip != null && visible) {
        leaving[0] = chip
        SideEffect { present = true }
    }
    val activeChip = if (visible) chip else leaving[0]
    if (activeChip == null || (!visible && !present)) return

    val (_, heightScale) = rememberDynamicIslandSizeScale()
    val baseDiameter =
        if (cos) {
            CosIsland.height(cutoutSpec.holeSize, heightScale, tall = false)
        } else {
            32.dp * heightScale
        }
    val diameter = (baseDiameter * config.circleSizeScale).coerceIn(24.dp, 48.dp)
    val density = LocalDensity.current
    val detachDistancePx =
        with(density) { (config.circleGapDp.dp + diameter * 0.45f).toPx() }
    val slideDistancePx = with(density) { 12.dp.toPx() }
    val blurPx = with(density) { 6.dp.toPx() }

    val entryScale = remember { Animatable(0.35f) }
    val entryAlpha = remember { Animatable(0f) }
    val entryShiftX =
        remember {
            Animatable(
                when (config.circleAnimationStyle) {
                    DynamicIslandFeatureSettings.ANIM_ELASTIC_DETACH ->
                        if (circleOnRight) -detachDistancePx else detachDistancePx
                    DynamicIslandFeatureSettings.ANIM_SLIDE_FADE ->
                        if (circleOnRight) -slideDistancePx else slideDistancePx
                    else -> 0f
                }
            )
        }
    val entryBlur = remember { Animatable(if (cos) blurPx else 0f) }
    val pressScale = remember { Animatable(1f) }
    val collapseState = rememberDynamicIslandCollapseState(activeChip.isPopupShown && !cos)

    val currentVisible by rememberUpdatedState(visible)
    val currentPopupShown by rememberUpdatedState(activeChip.isPopupShown)
    val currentAnimStyle by rememberUpdatedState(config.circleAnimationStyle)
    val currentCircleOnRight by rememberUpdatedState(circleOnRight)

    LaunchedEffect(Unit) {
        snapshotFlow { currentVisible }
            .collectLatest { shown ->
                val sideSign = if (currentCircleOnRight) -1f else 1f
                if (shown) {
                    when (currentAnimStyle) {
                        DynamicIslandFeatureSettings.ANIM_ELASTIC_DETACH -> {
                            if (entryAlpha.value < 0.05f) {
                                entryShiftX.snapTo(sideSign * detachDistancePx)
                                entryScale.snapTo(0.35f)
                            }
                            coroutineScope {
                                launch {
                                    entryShiftX.animateTo(
                                        0f,
                                        spring(dampingRatio = 0.68f, stiffness = 360f),
                                    )
                                }
                                launch {
                                    entryScale.animateTo(
                                        1f,
                                        spring(dampingRatio = 0.66f, stiffness = 360f),
                                    )
                                }
                                launch { entryAlpha.animateTo(1f, tween(140)) }
                                if (cos) launch { entryBlur.animateTo(0f, tween(180)) }
                            }
                        }
                        DynamicIslandFeatureSettings.ANIM_SCALE_POP -> {
                            entryShiftX.snapTo(0f)
                            if (entryAlpha.value < 0.05f) entryScale.snapTo(0.2f)
                            coroutineScope {
                                launch {
                                    entryScale.animateTo(
                                        1f,
                                        spring(dampingRatio = 0.62f, stiffness = 380f),
                                    )
                                }
                                launch { entryAlpha.animateTo(1f, tween(140)) }
                                if (cos) launch { entryBlur.animateTo(0f, tween(180)) }
                            }
                        }
                        else -> {
                            if (entryAlpha.value < 0.05f) {
                                entryShiftX.snapTo(sideSign * slideDistancePx)
                                entryScale.snapTo(0.92f)
                            }
                            coroutineScope {
                                launch {
                                    entryShiftX.animateTo(
                                        0f,
                                        tween(220, easing = FastOutSlowInEasing),
                                    )
                                }
                                launch {
                                    entryScale.animateTo(
                                        1f,
                                        tween(220, easing = FastOutSlowInEasing),
                                    )
                                }
                                launch { entryAlpha.animateTo(1f, tween(180)) }
                                if (cos) launch { entryBlur.animateTo(0f, tween(180)) }
                            }
                        }
                    }
                } else {
                    if (cos && currentPopupShown) {
                        coroutineScope {
                            launch { entryScale.animateTo(0.05f, tween(130)) }
                            launch { entryAlpha.animateTo(0f, tween(120)) }
                            launch { entryBlur.animateTo(blurPx, tween(120)) }
                        }
                    } else {
                        val exitShift =
                            when (currentAnimStyle) {
                                DynamicIslandFeatureSettings.ANIM_ELASTIC_DETACH ->
                                    sideSign * detachDistancePx
                                DynamicIslandFeatureSettings.ANIM_SLIDE_FADE ->
                                    sideSign * slideDistancePx
                                else -> 0f
                            }
                        coroutineScope {
                            launch {
                                entryShiftX.animateTo(
                                    exitShift,
                                    tween(200, easing = FastOutSlowInEasing),
                                )
                            }
                            launch {
                                entryScale.animateTo(
                                    0.3f,
                                    tween(200, easing = FastOutSlowInEasing),
                                )
                            }
                            launch { entryAlpha.animateTo(0f, tween(160)) }
                            if (cos) launch { entryBlur.animateTo(blurPx, tween(160)) }
                        }
                    }
                    present = false
                    leaving[0] = null
                }
            }
    }

    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val thresholdPx = with(density) { 30.dp.toPx() }
    var horizontalDragPx by remember(activeChip.chipId, poolSize) { mutableFloatStateOf(0f) }

    val currentChip by rememberUpdatedState(activeChip)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val currentOnSwipe by rememberUpdatedState(onSwipe)
    val currentOnHide by rememberUpdatedState(onHide)
    val currentConfig by rememberUpdatedState(config)

    val shape = RoundedCornerShape(percent = config.circleCornerPercent)
    val accent = activeChip.resolveAccentColor(Color.White)
    val bgColor =
        when (config.circleBgMode) {
            DynamicIslandFeatureSettings.BG_MODE_EVENT_TINTED ->
                lerp(Color.Black, accent, 0.22f)
            DynamicIslandFeatureSettings.BG_MODE_CUSTOM -> Color(config.circleBgColor)
            else -> Color.Black
        }
    val defaultOutline =
        activeChip.colors.chipOutline(
            isSelected = activeChip.isPopupShown,
            colorScheme = MaterialTheme.colorScheme,
        )
    val (borderColor, borderWidth) =
        resolveCircleBorder(activeChip, config, cos, defaultOutline, accent)
    val progress = rememberCircleProgress(activeChip, enabled = config.circleProgressRing)

    Box(
        modifier =
            modifier
                .size(diameter)
                .onGloballyPositioned { coordinates ->
                    if (visible) {
                        onCircleBoundsChanged(coordinates.islandBoundsInScreen(view))
                    }
                }
                .graphicsLayer {
                    translationX = entryShiftX.value
                    val combinedScale = entryScale.value * pressScale.value
                    scaleX = combinedScale * collapseState.scale
                    scaleY = combinedScale
                    alpha = entryAlpha.value
                    val blur = entryBlur.value
                    renderEffect =
                        if (blur > 0.5f) BlurEffect(blur, blur, TileMode.Decal) else null
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        scope.launch { CosIsland.press(pressScale, true) }
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                        } while (event.changes.any { it.pressed })
                        scope.launch { CosIsland.press(pressScale, false) }
                    }
                }
                .then(
                    if (config.swipeHide) {
                        Modifier.swipeUpToHide(activeChip.chipId, thresholdPx) {
                            if (currentConfig.hapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            currentOnHide(currentChip)
                        }
                    } else {
                        Modifier
                    }
                )
                .pointerInput(activeChip.chipId, poolSize) {
                    detectHorizontalDragGestures(
                        onDragStart = { horizontalDragPx = 0f },
                        onDragEnd = {
                            val direction =
                                when {
                                    horizontalDragPx <= -thresholdPx -> 1
                                    horizontalDragPx >= thresholdPx -> -1
                                    else -> 0
                                }
                            if (direction != 0) {
                                if (currentConfig.hapticsEnabled) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                                currentOnSwipe(currentChip, direction)
                            }
                            horizontalDragPx = 0f
                        },
                        onDragCancel = { horizontalDragPx = 0f },
                        onHorizontalDrag = { change, amount ->
                            horizontalDragPx += amount
                            if (abs(horizontalDragPx) > 8f) {
                                change.consume()
                            }
                        },
                    )
                }
                .clip(shape)
                .background(bgColor)
                .then(
                    if (borderWidth > 0.dp) {
                        Modifier.border(width = borderWidth, color = borderColor, shape = shape)
                    } else {
                        Modifier
                    }
                )
                .combinedClickable(
                    onClick = {
                        if (currentConfig.hapticsEnabled) {
                            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        }
                        currentOnTap(currentChip)
                    },
                    onLongClick = {
                        if (currentConfig.hapticsEnabled) {
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        }
                        currentOnLongPress(currentChip)
                    },
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (progress != null) {
            SecondaryCircleProgressRing(
                progress = progress,
                accent = accent,
                cornerPercent = config.circleCornerPercent,
                strokeWidth = 2.dp,
            )
        }

        AnimatedContent(
            targetState = activeChip.chipId,
            transitionSpec = {
                if (targetState == initialState) {
                    fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                } else {
                    val dir = if (cycleDirection >= 0) 1 else -1
                    (slideInHorizontally(tween(200)) { it / 2 * dir } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(160)) { -it / 2 * dir } + fadeOut(tween(130)))
                }
            },
            label = "secondary_circle_content",
        ) { _ ->
            Box(
                modifier =
                    Modifier.fillMaxSize().graphicsLayer { alpha = collapseState.contentAlpha },
                contentAlignment = Alignment.Center,
            ) {
                UprightContent {
                    SecondaryCircleBody(
                        chip = activeChip,
                        diameter = diameter,
                        config = config,
                        accent = accent,
                    )
                }
            }
        }

        if (poolSize > 1 && config.circleShowBadge) {
            UprightContent(modifier = Modifier.align(Alignment.BottomCenter)) {
                SecondaryCircleMultiBadge(
                    count = poolSize,
                    index = poolIndex,
                    color = Color.White,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun resolveCircleBorder(
    chip: QuickActionChipModel.PopupChip,
    config: DynamicIslandConfig,
    cos: Boolean,
    defaultOutline: Color,
    accent: Color,
): Pair<Color, Dp> =
    when (config.circleBorderMode) {
        DynamicIslandFeatureSettings.CIRCLE_BORDER_EVENT_ACCENT ->
            accent.copy(alpha = 0.6f) to config.circleBorderWidthDp.dp
        DynamicIslandFeatureSettings.CIRCLE_BORDER_NONE ->
            Color.Transparent to 0.dp
        DynamicIslandFeatureSettings.CIRCLE_BORDER_CUSTOM ->
            Color(config.circleBorderColor) to config.circleBorderWidthDp.dp
        else -> {
            if (cos) {
                CosIsland.StrokeColor to CosIsland.StrokeWidth
            } else {
                val resolved = resolveMainIslandBorder(chip, config, defaultOutline)
                resolved.color to resolved.width
            }
        }
    }

@Composable
private fun SecondaryCircleBody(
    chip: QuickActionChipModel.PopupChip,
    diameter: Dp,
    config: DynamicIslandConfig,
    accent: Color,
) {
    val iconSize = (diameter * 0.50f).coerceIn(14.dp, 22.dp)
    val contentMode = config.circleContentMode
    val content = chip.popupContent

    if (
        content is PopupContentModel.Media &&
            contentMode != DynamicIslandFeatureSettings.CIRCLE_CONTENT_ICON_ONLY
    ) {
        val model = content.model
        val artworkDrawable =
            remember(model.artworkIcon) { (model.artworkIcon as? IconModel.Loaded)?.drawable }
        val artAccent = rememberAlbumArtAccent(artworkDrawable, accent)
        val useArtworkOnly =
            contentMode == DynamicIslandFeatureSettings.CIRCLE_CONTENT_ARTWORK_PRIORITY ||
                !model.isPlaying

        when {
            model.isPlaying &&
                contentMode != DynamicIslandFeatureSettings.CIRCLE_CONTENT_PROGRESS_ICON &&
                config.circleWaveformStyle == DynamicIslandFeatureSettings.WAVEFORM_ARTWORK_OVERLAY &&
                model.artworkIcon != null -> {
                Box(
                    modifier = Modifier.size((diameter * 0.72f)).clip(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        icon = model.artworkIcon,
                        tint = Color.Unspecified,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AudioReactiveBars(
                            isPlaying = true,
                            color = Color.White,
                            artworkDrawable = artworkDrawable,
                            barWidth = 1.8.dp,
                            maxBarHeight = (diameter * 0.36f).coerceIn(9.dp, 14.dp),
                            spacing = 1.2.dp,
                            symmetricWave = true,
                        )
                    }
                }
                return
            }
            model.isPlaying &&
                contentMode != DynamicIslandFeatureSettings.CIRCLE_CONTENT_PROGRESS_ICON &&
                !useArtworkOnly -> {
                val isSymmetric =
                    config.circleWaveformStyle == DynamicIslandFeatureSettings.WAVEFORM_SYMMETRIC
                AudioReactiveBars(
                    isPlaying = true,
                    color = artAccent,
                    artworkDrawable = artworkDrawable,
                    barWidth = 2.dp,
                    maxBarHeight = (diameter * 0.46f).coerceIn(11.dp, 18.dp),
                    spacing = 1.3.dp,
                    symmetricWave = isSymmetric,
                )
                return
            }
            useArtworkOnly && model.artworkIcon != null -> {
                Icon(
                    icon = model.artworkIcon,
                    tint = Color.Unspecified,
                    modifier = Modifier.size((diameter * 0.66f)).clip(CircleShape),
                )
                return
            }
        }
    }

    // Check for Call photo or Bluetooth Fast Pair artwork when artwork priority is active.
    if (
        content is PopupContentModel.SystemEvent &&
            contentMode != DynamicIslandFeatureSettings.CIRCLE_CONTENT_ICON_ONLY
    ) {
        val image = content.image
        if (
            image != null &&
                (contentMode == DynamicIslandFeatureSettings.CIRCLE_CONTENT_ARTWORK_PRIORITY ||
                    content.kind == SystemEventKind.Bluetooth)
        ) {
            Icon(
                icon = image,
                tint = Color.Unspecified,
                modifier = Modifier.size((diameter * 0.66f)).clip(CircleShape),
            )
            return
        }
    }

    val primaryIcon = chip.icons.firstOrNull()?.icon ?: return
    val isArtwork =
        primaryIcon is IconModel.Loaded &&
            (content is PopupContentModel.Media || content is PopupContentModel.LiveScore)
    val iconTint =
        when {
            isArtwork -> Color.Unspecified
            primaryIcon is IconModel.Loaded -> Color.White
            else -> accent
        }

    Icon(
        icon = primaryIcon,
        tint = iconTint,
        modifier =
            Modifier.size(if (isArtwork) (diameter * 0.66f) else iconSize).then(
                if (isArtwork) Modifier.clip(CircleShape) else Modifier
            ),
    )
}

private sealed interface CircleProgressState {
    data class Determinate(val fraction: Float) : CircleProgressState

    data object Indeterminate : CircleProgressState
}

@Composable
private fun rememberCircleProgress(
    chip: QuickActionChipModel.PopupChip,
    enabled: Boolean,
): CircleProgressState? {
    if (!enabled) return null
    return when (val content = chip.popupContent) {
        is PopupContentModel.Charging ->
            CircleProgressState.Determinate((content.model.level / 100f).coerceIn(0f, 1f))
        is PopupContentModel.Media -> {
            val model = content.model
            if (model.durationMs <= 0L) {
                null
            } else {
                val fraction by
                    produceState(
                        initialValue = (model.positionMs.toFloat() / model.durationMs).coerceIn(0f, 1f),
                        model.positionMs,
                        model.durationMs,
                        model.positionUpdatedAtMs,
                        model.isPlaying,
                    ) {
                        fun computeFraction(): Float {
                            val elapsed =
                                if (model.isPlaying && model.positionUpdatedAtMs > 0L) {
                                    (SystemClock.elapsedRealtime() - model.positionUpdatedAtMs)
                                        .coerceAtLeast(0L)
                                } else {
                                    0L
                                }
                            return ((model.positionMs + elapsed).toFloat() / model.durationMs)
                                .coerceIn(0f, 1f)
                        }
                        value = computeFraction()
                        while (model.isPlaying) {
                            delay(1_000L)
                            value = computeFraction()
                        }
                    }
                CircleProgressState.Determinate(fraction)
            }
        }
        is PopupContentModel.SystemEvent ->
            when {
                content.indeterminate -> CircleProgressState.Indeterminate
                content.progress != null ->
                    CircleProgressState.Determinate(content.progress.coerceIn(0f, 1f))
                content.kind == SystemEventKind.Bluetooth -> {
                    val avg =
                        content.bluetoothBatteries
                            .takeIf { it.isNotEmpty() }
                            ?.map { it.level }
                            ?.average()
                            ?.toFloat()
                    avg?.let { CircleProgressState.Determinate((it / 100f).coerceIn(0f, 1f)) }
                }
                else -> null
            }
        else -> null
    }
}

@Composable
private fun SecondaryCircleProgressRing(
    progress: CircleProgressState,
    accent: Color,
    cornerPercent: Int,
    strokeWidth: Dp,
) {
    val indeterminateAngle =
        if (progress is CircleProgressState.Indeterminate) {
            val transition = rememberInfiniteTransition(label = "circle_progress_indeterminate")
            transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(1_200, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                label = "indeterminate_sweep",
            ).value
        } else {
            0f
        }

    val perimeterPath = remember { Path() }
    val segmentPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val strokePx = strokeWidth.toPx()
        val inset = strokePx + 1.dp.toPx()
        val w = (size.width - inset * 2f).coerceAtLeast(1f)
        val h = (size.height - inset * 2f).coerceAtLeast(1f)
        val radius = minOf(w, h) * (cornerPercent / 100f)

        // Track
        drawRoundRect(
            color = accent.copy(alpha = 0.16f),
            topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
            size = androidx.compose.ui.geometry.Size(w, h),
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(width = strokePx),
        )

        if (cornerPercent >= 48) {
            val arcRect =
                androidx.compose.ui.geometry.Size(w, h)
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            when (progress) {
                is CircleProgressState.Determinate -> {
                    drawArc(
                        color = accent,
                        startAngle = -90f,
                        sweepAngle = 360f * progress.fraction,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcRect,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
                is CircleProgressState.Indeterminate -> {
                    drawArc(
                        color = accent,
                        startAngle = -90f + 360f * indeterminateAngle,
                        sweepAngle = 90f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcRect,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
            }
        } else {
            // Squircle perimeter progress via PathMeasure so progress hugs custom corners.
            perimeterPath.reset()
            perimeterPath.addRoundRect(
                RoundRect(
                    left = inset,
                    top = inset,
                    right = inset + w,
                    bottom = inset + h,
                    cornerRadius = CornerRadius(radius, radius),
                )
            )
            pathMeasure.setPath(perimeterPath, false)
            val len = pathMeasure.length
            if (len > 0f) {
                segmentPath.reset()
                when (progress) {
                    is CircleProgressState.Determinate -> {
                        pathMeasure.getSegment(0f, len * progress.fraction, segmentPath, true)
                    }
                    is CircleProgressState.Indeterminate -> {
                        val start = (len * indeterminateAngle) % len
                        val seg = len * 0.28f
                        if (start + seg <= len) {
                            pathMeasure.getSegment(start, start + seg, segmentPath, true)
                        } else {
                            pathMeasure.getSegment(start, len, segmentPath, true)
                            pathMeasure.getSegment(0f, (start + seg) - len, segmentPath, true)
                        }
                    }
                }
                drawPath(
                    path = segmentPath,
                    color = accent,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
    }
}

@Composable
private fun SecondaryCircleMultiBadge(
    count: Int,
    index: Int,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val visible = minOf(count, 3)
    val first = (index - visible / 2).coerceIn(0, (count - visible).coerceAtLeast(0))
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(visible) { slot ->
            val active = first + slot == index
            Box(
                modifier =
                    Modifier.size(width = if (active) 5.dp else 2.5.dp, height = 2.5.dp)
                        .background(
                            color = color.copy(alpha = if (active) 0.92f else 0.42f),
                            shape = CircleShape,
                        )
            )
        }
    }
}

/** Hides the chip on an upward swipe; a downward pull is left to the notification shade. */
internal fun Modifier.swipeUpToHide(key: Any, slopPx: Float, onHide: () -> Unit): Modifier =
    pointerInput(key) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var change = down
            while (change.pressed) {
                change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                val delta = change.position - down.position
                if (-delta.y >= slopPx && -delta.y > abs(delta.x)) {
                    change.consume()
                    onHide()
                    break
                }
            }
        }
    }
