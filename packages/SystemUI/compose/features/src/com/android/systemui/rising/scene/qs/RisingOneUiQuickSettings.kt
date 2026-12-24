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

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.modifiers.thenIf
import com.android.compose.theme.LocalAndroidColorScheme
import com.android.compose.theme.PlatformTheme
import com.android.systemui.Flags.notificationShadeBlur
import com.android.systemui.qs.composefragment.OneUiTileStore
import com.android.systemui.qs.panels.shared.model.QSControl
import com.android.systemui.qs.panels.shared.model.FloatingTile
import com.android.systemui.qs.panels.shared.model.QSLayoutItem
import com.android.systemui.qs.panels.shared.model.SectionType
import com.android.systemui.qs.panels.ui.compose.EditPanelModeTabRow
import com.android.systemui.qs.panels.ui.compose.EditableQuickSettingsLayout
import com.android.systemui.qs.panels.ui.compose.FloatingTileDragState
import com.android.systemui.qs.panels.ui.compose.LocalQSControlRenderer
import com.android.systemui.qs.panels.ui.compose.QSControlContent
import com.android.systemui.qs.panels.ui.compose.QSControlRenderer
import com.android.systemui.qs.panels.ui.compose.bypassesOneUiContainer
import com.android.systemui.qs.panels.ui.compose.qsControlCornerRadius
import com.android.systemui.qs.panels.ui.compose.infinitegrid.FullScreenTilePicker
import com.android.systemui.qs.panels.ui.compose.infinitegrid.LocalCollapsedRows
import com.android.systemui.qs.panels.ui.compose.infinitegrid.LocalQsAppearance
import com.android.systemui.qs.panels.ui.compose.infinitegrid.LocalQSCompactMode
import com.android.systemui.qs.panels.ui.compose.infinitegrid.OneUITileContainer
import com.android.systemui.qs.panels.ui.compose.infinitegrid.OneUiEditScreen
import com.android.systemui.qs.panels.ui.compose.infinitegrid.OneUiInsideTileArea
import com.android.systemui.qs.panels.ui.compose.infinitegrid.QqsEditGrid
import com.android.systemui.qs.panels.ui.compose.infinitegrid.neonGlowModifier
import com.android.systemui.qs.panels.ui.compose.infinitegrid.neonHaloModifier
import com.android.systemui.qs.panels.ui.compose.infinitegrid.rememberCustomLabelColors
import com.android.systemui.qs.pipeline.shared.TileSpec
import com.android.systemui.qs.tiles.BrightnessTileContent
import com.android.systemui.qs.ui.viewmodel.QuickSettingsContainerViewModel
import com.android.systemui.res.R
import kotlinx.coroutines.flow.map

private val OneUiGridSpacing = 20.dp
/** The space the QQS and QS tabs of the tile picker take at the bottom: 56dp, 32dp and a gap. */
private val PickerTabsReserve = 56.dp + 32.dp + 8.dp
private const val OneUiCellSizeScale = 0.93f

/**
 * The OneUI Quick Settings panel (sections, the OneUI tile container and the section editor) for
 * the scene container. It is built from the same composables the RisingOS Quick Settings fragment
 * uses and is driven by Google's [QuickSettingsContainerViewModel], so tiles, brightness and edit
 * mode keep working the Google way.
 *
 * @param isFullyExpanded whether the Quick Settings content is fully shown (idle on its scene or
 *   overlay); the OneUI container only expands then.
 * @param scrollState the scroll state of the scrolling container this panel is placed in.
 */
@Composable
fun RisingOneUiQuickSettings(
    containerViewModel: QuickSettingsContainerViewModel,
    styleViewModel: RisingQsStyleViewModel,
    scrollState: ScrollState,
    isFullyExpanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val sections = styleViewModel.sectionEditModeViewModel
    val oneUiTileStore = styleViewModel.oneUiTileStore
    LaunchedEffect(oneUiTileStore) { oneUiTileStore.load() }
    val insideTiles by oneUiTileStore.insideTiles.collectAsStateWithLifecycle()
    val isEditingOneUi by styleViewModel.isEditingOneUi.collectAsStateWithLifecycle()
    val isEditingSections by sections.isEditingSections.collectAsStateWithLifecycle()
    val flatLayout by
        sections.flatLayout.collectAsStateWithLifecycle(initialValue = QSLayoutItem.getDefault())
    val tilesFlow = containerViewModel.tileGridViewModel.tiles
    val allTilesMap by
        remember(tilesFlow) { tilesFlow.map { list -> list.associate { it.spec to it.tile } } }
            .collectAsStateWithLifecycle(initialValue = emptyMap())

    var isTilesExpanded by rememberSaveable { mutableStateOf(false) }
    var containerBounds by remember { mutableStateOf(Rect.Zero) }

    LaunchedEffect(isEditingSections, isFullyExpanded) {
        if (isEditingSections || !isFullyExpanded) isTilesExpanded = false
    }

    val tiles: @Composable () -> Unit = {
        val collapsedRows =
            flatLayout
                .filterIsInstance<QSLayoutItem.SectionHeader>()
                .find { it.type == SectionType.TILES }
                ?.heightScale
                ?.toInt() ?: 2
        val isDropHover by remember {
            derivedStateOf {
                FloatingTileDragState.isDragging &&
                    !FloatingTileDragState.draggingTileSpec.bypassesOneUiContainer() &&
                    containerBounds.contains(FloatingTileDragState.dragPosition)
            }
        }
        val canReorderDrop by remember {
            derivedStateOf { (FloatingTileDragState.ghostFloatingTile?.spanRows ?: 1) <= 1 }
        }
        val containerExpanded = isTilesExpanded && isFullyExpanded

        if (insideTiles.isNotEmpty() || isEditingSections) {
            OneUITileContainer(
                isExpanded = containerExpanded,
                animateSize = isFullyExpanded,
                collapsedRows = collapsedRows,
                onExpandChange = { isTilesExpanded = it },
                onEditClick = styleViewModel::openOneUiEdit,
                isEditMode = isEditingSections,
                isDropHover = isDropHover,
                tileMargin = OneUiGridSpacing,
                cellSizeScale = OneUiCellSizeScale,
                evenEdgeSpacing = true,
                modifier =
                    Modifier.padding(bottom = 2.dp).onGloballyPositioned { coordinates ->
                        val position = coordinates.positionInRoot()
                        containerBounds =
                            Rect(
                                position.x,
                                position.y,
                                position.x + coordinates.size.width,
                                position.y + coordinates.size.height,
                            )
                    },
            ) {
                CompositionLocalProvider(
                    LocalQSCompactMode provides !containerExpanded,
                    LocalCollapsedRows provides collapsedRows,
                ) {
                    OneUiInsideTileArea(
                        insideSpecs = insideTiles,
                        maxVisibleTiles =
                            if (!containerExpanded && !isEditingSections) collapsedRows * 4
                            else null,
                        allTilesMap = allTilesMap,
                        isEditMode = false,
                        isDropTarget =
                            isEditingSections && !isEditingOneUi && isDropHover && canReorderDrop,
                        containerBounds = containerBounds,
                        interactionsEnabled = !isEditingSections,
                        animateSize = isFullyExpanded,
                        onTileClick = { spec, expandable ->
                            containerViewModel.tileGridViewModel.onTileClick(spec, expandable)
                        },
                        onReorder = oneUiTileStore::setTiles,
                        onDragOut = { spec ->
                            oneUiTileStore.removeTile(spec)
                            val spanCols = if (spec.spec == "brightness") 3 else 1
                            sections.addMainQSTile(FloatingTile(spec, SectionType.TILES, spanCols, 1))
                            containerViewModel.editModeViewModel.addTile(spec)
                        },
                        gridSpacing = OneUiGridSpacing,
                        cellSizeScale = OneUiCellSizeScale,
                        evenEdgeSpacing = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    RisingOneUiTheme(containerViewModel) {
        Column(modifier = modifier.fillMaxWidth()) {
            EditableQuickSettingsLayout(
                flatLayout = flatLayout,
                sectionEditModeViewModel = sections,
                isEditMode = isEditingSections,
                isEditingOneUi = isEditingOneUi,
                scrollState = scrollState,
                allTilesFlow = tilesFlow,
                brightness = {},
                tileBrightness = { isVertical ->
                    BrightnessTileContent(
                        viewModel = containerViewModel.brightnessSliderViewModel,
                        isVertical = isVertical,
                        isEditMode = isEditingSections,
                    )
                },
                tiles = tiles,
                // Media is shown by the scene, like Google's Quick Settings content.
                media = {},
                onFloatingTileClick = { spec, expandable ->
                    containerViewModel.tileGridViewModel.onTileClick(spec, expandable)
                },
                onAddTile = { spec -> containerViewModel.editModeViewModel.addTile(spec) },
                onRemoveTileFromSystem = { spec -> containerViewModel.editModeViewModel.removeTile(spec) },
                oneUIContainerBounds = containerBounds,
                onDropInOneUIContainer = { spec, newOrder ->
                    val appendToEnd = (FloatingTileDragState.ghostFloatingTile?.spanRows ?: 1) > 1
                    if (newOrder != null && !appendToEnd) {
                        oneUiTileStore.setTiles(newOrder)
                    } else {
                        oneUiTileStore.addTile(spec)
                    }
                    sections.removeFloatingTile(spec)
                },
            )
        }
    }
}

/**
 * The theme and the hosts the RisingOS Quick Settings fragment gives its OneUI content: dark like
 * the legacy shade, one shared tile appearance, and the renderer for the controls (brightness,
 * volume, media and ringer) placed in the sections.
 */
@Composable
internal fun RisingOneUiTheme(
    containerViewModel: QuickSettingsContainerViewModel,
    content: @Composable () -> Unit,
) {
    PlatformTheme(isDarkTheme = if (notificationShadeBlur()) isSystemInDarkTheme() else true) {
        val appearance = rememberCustomLabelColors()
        val brightnessViewModel = containerViewModel.brightnessSliderViewModel
        val controlRenderer =
            remember(brightnessViewModel) {
                QSControlRenderer(
                    cornerRadius = { control, size -> qsControlCornerRadius(control, size) },
                    content = { control, span, interactive ->
                        QSControlContent(
                            control = control,
                            span = span,
                            interactive = interactive,
                            brightnessViewModel = brightnessViewModel,
                        )
                    },
                )
            }
        CompositionLocalProvider(
            LocalQSControlRenderer provides controlRenderer,
            LocalQsAppearance provides appearance,
            LocalContentColor provides MaterialTheme.colorScheme.onSurface,
        ) {
            content()
        }
    }
}

/**
 * Whether the tile picker or the OneUI tile container editor covers the panel. While a tile is
 * dragged out of the picker, the sections below have to show.
 */
@Composable
internal fun isRisingOneUiPanelCovered(styleViewModel: RisingQsStyleViewModel): Boolean {
    val isEditingOneUi by styleViewModel.isEditingOneUi.collectAsStateWithLifecycle()
    val isTilePickerOpen by styleViewModel.isTilePickerOpen.collectAsStateWithLifecycle()
    return isEditingOneUi || (isTilePickerOpen && !FloatingTileDragState.isExternalDrag)
}

/** The button of the toolbar that starts editing the OneUI sections, styled like the tiles. */
@Composable
internal fun RisingOneUiEditButton(
    containerViewModel: QuickSettingsContainerViewModel,
    styleViewModel: RisingQsStyleViewModel,
    modifier: Modifier = Modifier,
) {
    RisingOneUiTheme(containerViewModel) {
        RisingOneUiEditButton(
            onClick = styleViewModel.sectionEditModeViewModel::startEditingSections,
            modifier = modifier,
        )
    }
}

@Composable
private fun RisingOneUiEditButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = rememberCustomLabelColors()
    val useInactive = colors.inactiveBackground != null
    val color = colors.inactiveBackground ?: colors.activeBackground
    val endColor = if (useInactive) colors.inactiveGradientEnd else colors.activeGradientEnd
    val effect = if (useInactive) colors.inactiveEffect else colors.activeEffect
    val glowIntensity =
        if (useInactive) colors.inactiveGlowIntensity else colors.activeGlowIntensity
    val transparency =
        if (useInactive) colors.inactiveNeonTransparency else colors.activeNeonTransparency
    val neon = color != null && effect in 5..6
    val opacity = (100 - transparency.coerceIn(0, 100)) / 100f
    val shape = RoundedCornerShape(50)
    val halo = neonHaloModifier(effect, color, endColor, glowIntensity, shape)
    val glow = neonGlowModifier(effect, color, endColor, glowIntensity, shape)
    val brush =
        color?.let { start ->
            val first = if (neon) start.copy(alpha = minOf(start.alpha, opacity)) else start
            val end =
                if (neon) endColor?.copy(alpha = minOf(endColor.alpha, opacity)) else endColor
            if (end != null) Brush.horizontalGradient(listOf(first, end)) else SolidColor(first)
        }
    val iconColor =
        color?.let { start ->
            val luminance =
                if (endColor == null) start.luminance()
                else (start.luminance() + endColor.luminance()) / 2f
            if (luminance > 0.5f) Color.Black else Color.White
        }

    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .padding(horizontal = 4.dp)
                .size(40.dp)
                .then(halo)
                .clip(CircleShape)
                .background(
                    brush ?: SolidColor(LocalAndroidColorScheme.current.surfaceEffect1),
                    CircleShape,
                )
                .then(glow)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                ),
    ) {
        Icon(
            imageVector = Icons.Filled.Edit,
            contentDescription = stringResource(R.string.qs_edit_tiles),
            tint = iconColor ?: MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * The OneUI editors that cover the whole Quick Settings content: the section toolbar and the OneUI
 * tile container editor. Place it above the scrolling content.
 */
@Composable
fun RisingOneUiQuickSettingsEditors(
    containerViewModel: QuickSettingsContainerViewModel,
    styleViewModel: RisingQsStyleViewModel,
    modifier: Modifier = Modifier,
) {
    val sections = styleViewModel.sectionEditModeViewModel
    val oneUiTileStore: OneUiTileStore = styleViewModel.oneUiTileStore
    LaunchedEffect(oneUiTileStore) { oneUiTileStore.load() }
    val insideTiles by oneUiTileStore.insideTiles.collectAsStateWithLifecycle()
    val isEditingOneUi by styleViewModel.isEditingOneUi.collectAsStateWithLifecycle()
    val isTilePickerOpen by styleViewModel.isTilePickerOpen.collectAsStateWithLifecycle()
    val isEditingSections by sections.isEditingSections.collectAsStateWithLifecycle()
    val flatLayout by
        sections.flatLayout.collectAsStateWithLifecycle(initialValue = QSLayoutItem.getDefault())
    val tilesFlow = containerViewModel.tileGridViewModel.tiles
    val allTilesMap by
        remember(tilesFlow) { tilesFlow.map { list -> list.associate { it.spec to it.tile } } }
            .collectAsStateWithLifecycle(initialValue = emptyMap())

    BackHandler(enabled = isTilePickerOpen || isEditingOneUi || isEditingSections) {
        when {
            isTilePickerOpen -> styleViewModel.closeTilePicker()
            isEditingOneUi -> styleViewModel.closeOneUiEdit()
            else -> sections.stopEditingSections()
        }
    }

    RisingOneUiTheme(containerViewModel) {
        Box(
            modifier =
                modifier.fillMaxSize().thenIf(isRisingOneUiPanelCovered(styleViewModel)) {
                    // A tap next to the editor must not reach the scrim, which closes the shade.
                    Modifier.pointerInput(Unit) { detectTapGestures() }
                }
        ) {
            // The tile picker has no background of its own, so the section toolbar would show
            // through it.
            if (isEditingSections && !isEditingOneUi && !isTilePickerOpen) {
                val removedSections =
                    flatLayout.filterIsInstance<QSLayoutItem.SectionHeader>().filter {
                        !it.visible && it.type != SectionType.BRIGHTNESS && it.type != SectionType.MEDIA
                    }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 32.dp),
                ) {
                    AnimatedVisibility(
                        visible = removedSections.isNotEmpty(),
                        enter = slideInVertically(tween(220)) { it } + fadeIn(tween(220)),
                        exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(180)),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            removedSections.forEach { header ->
                                Surface(
                                    onClick = {
                                        sections.setFlatLayout(
                                            flatLayout.map {
                                                if (it is QSLayoutItem.SectionHeader && it.type == header.type)
                                                    it.copy(visible = true)
                                                else it
                                            }
                                        )
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    ) {
                                        Text(
                                            text = stringResource(header.type.labelRes),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shadowElevation = 4.dp,
                        modifier = Modifier.height(64.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        ) {
                            IconButton(
                                onClick = styleViewModel::openTilePicker,
                                colors =
                                    IconButtonDefaults.iconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.qs_edit_tiles))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.qs_edit_tiles),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.width(8.dp))
                            IconButton(
                                onClick = sections::stopEditingSections,
                                colors =
                                    IconButtonDefaults.iconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null)
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = isEditingOneUi, enter = fadeIn(), exit = fadeOut()) {
                OneUiEditScreen(
                    insideSpecs = insideTiles,
                    allTilesMap = allTilesMap,
                    onReorder = oneUiTileStore::setTiles,
                    onTileRemoved = { spec ->
                        oneUiTileStore.removeTile(spec)
                        val spanCols = if (spec.spec == "brightness") 3 else 1
                        sections.addMainQSTile(FloatingTile(spec, SectionType.TILES, spanCols, 1))
                        containerViewModel.editModeViewModel.addTile(spec)
                    },
                    onDone = styleViewModel::closeOneUiEdit,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            RisingOneUiTilePicker(
                visible = isTilePickerOpen,
                containerViewModel = containerViewModel,
                styleViewModel = styleViewModel,
                insideTiles = insideTiles,
                flatLayout = flatLayout,
            )
        }
    }
}

/**
 * The RisingOS "add tiles" screen of the OneUI style, as in the RisingOS Quick Settings fragment:
 * tap a tile to add it, or hold a tile or a control and drop it in the sections.
 */
@Composable
private fun RisingOneUiTilePicker(
    visible: Boolean,
    containerViewModel: QuickSettingsContainerViewModel,
    styleViewModel: RisingQsStyleViewModel,
    insideTiles: List<TileSpec>,
    flatLayout: List<QSLayoutItem>,
) {
    val sections = styleViewModel.sectionEditModeViewModel
    val density = LocalDensity.current
    val isExternalDrag = FloatingTileDragState.isExternalDrag
    // The picker stays composed while a tile is dragged out of it, it fades itself out.
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
        exit = if (isExternalDrag) fadeOut(tween(0)) else fadeOut(tween(200)),
        modifier = Modifier.fillMaxSize(),
    ) {
        val availableTiles by
            remember(containerViewModel) { containerViewModel.getTilesForPicker() }
                .collectAsStateWithLifecycle(emptyList())
        val controlRenderer = LocalQSControlRenderer.current
        val editModeViewModel = containerViewModel.editModeViewModel
        var editingQqs by rememberSaveable { mutableStateOf(false) }
        Box(modifier = Modifier.fillMaxSize()) {
            if (editingQqs) {
                // The tiles of the collapsed panel, shown in the shade above the notifications.
                QqsEditGrid(
                    modifier = Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = PickerTabsReserve),
                    allTiles = availableTiles,
                    qqsColumns = 4,
                    qqsTilesInteractor = styleViewModel.qqsTilesInteractor,
                    ensureCurrent = { spec ->
                        if (!availableTiles.any { it.tileSpec == spec && it.isCurrent }) {
                            editModeViewModel.addTile(spec)
                        }
                    },
                    releaseIfUnused = { spec ->
                        val stillInMainQs =
                            insideTiles.contains(spec) ||
                                flatLayout.any { it is QSLayoutItem.TileItem && it.spec == spec }
                        if (!stillInMainQs) editModeViewModel.removeTile(spec)
                    },
                    onStopEditing = styleViewModel::closeTilePicker,
                )
            } else FullScreenTilePicker(
                modifier = Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = PickerTabsReserve),
                allTiles = availableTiles,
                insideSpecs = insideTiles,
                onClose = styleViewModel::closeTilePicker,
                onTileClick = { tile ->
                    FloatingTileDragState.fallbackTiles[tile.tileSpec] = tile
                    val spanCols = if (tile.tileSpec.spec == "brightness") 3 else 1
                    sections.addMainQSTile(FloatingTile(tile.tileSpec, SectionType.TILES, spanCols, 1))
                    containerViewModel.editModeViewModel.addTile(tile.tileSpec)
                    styleViewModel.closeTilePicker()
                },
                controlPreview = { control, span ->
                    if (controlRenderer != null) controlRenderer.content(control, span, false)
                },
                controls = QSControl.entries,
                isControlAdded = { control ->
                    flatLayout.any { it is QSLayoutItem.TileItem && it.spec.spec == control.id }
                },
                onControlDragStart = { control, span, position, size ->
                    sections.startEditingSections()
                    val half =
                        with(density) { Offset(size.width.toPx() / 2, size.height.toPx() / 2) }
                    FloatingTileDragState.startDrag(
                        tile =
                            FloatingTile(
                                TileSpec.create(control.id),
                                SectionType.TILES,
                                span.columns,
                                span.rows,
                            ),
                        position = position - half,
                        size = size,
                        sourceSection = SectionType.TILES,
                    )
                    FloatingTileDragState.isExternalDrag = true
                },
                onTileDragStart = { tile, position ->
                    sections.startEditingSections()
                    val isBrightness = tile.tileSpec.spec == "brightness"
                    val spanCols = if (isBrightness) 3 else 1
                    val defaultSize =
                        if (isBrightness) DpSize(264.dp, 88.dp) else DpSize(88.dp, 88.dp)
                    val offsetPx = with(density) { 44.dp.toPx() }
                    FloatingTileDragState.startDrag(
                        tile = FloatingTile(tile.tileSpec, SectionType.TILES, spanCols, 1),
                        position = position - Offset(offsetPx, offsetPx),
                        size = defaultSize,
                        sourceSection = SectionType.TILES,
                        editTile = tile,
                    )
                    FloatingTileDragState.isExternalDrag = true
                },
                onTileDrag = { dragAmount -> FloatingTileDragState.updateDrag(dragAmount) },
                onTileDragEnd = {
                    FloatingTileDragState.dropRequested = true
                    styleViewModel.closeTilePicker()
                },
            )

            // The QQS and QS tabs, as in the RisingOS Quick Settings fragment.
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                shadowElevation = 4.dp,
                modifier =
                    Modifier.align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 32.dp)
                        .height(56.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EditPanelModeTabRow(
                        editingQqs = editingQqs,
                        onEditQqs = { editingQqs = true },
                        onEditQs = { editingQqs = false },
                        qqsLabel = stringResource(R.string.qs_edit_mode_qqs),
                        qsLabel = stringResource(R.string.qs_edit_mode_qs),
                    )
                }
            }
        }
    }
}
