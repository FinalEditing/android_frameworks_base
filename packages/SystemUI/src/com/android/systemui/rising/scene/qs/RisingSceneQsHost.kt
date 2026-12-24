/*
 * Copyright (C) 2026 RisingOS Revived Android Project
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.rising.scene.qs

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.android.compose.animation.scene.Back
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.Edge
import com.android.compose.animation.scene.SceneKey
import com.android.compose.animation.scene.SceneTransitionLayout
import com.android.compose.animation.scene.SceneTransitionLayoutState
import com.android.compose.animation.scene.Swipe
import com.android.compose.animation.scene.UserAction
import com.android.compose.animation.scene.UserActionResult
import com.android.compose.animation.scene.content.state.TransitionState
import com.android.compose.animation.scene.rememberMutableSceneTransitionLayoutState
import com.android.compose.animation.scene.transitions
import com.android.compose.gesture.effect.OffsetOverscrollEffect
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.deviceentry.domain.interactor.DeviceEntryInteractor
import com.android.systemui.plugins.qs.QS
import com.android.systemui.qs.LunarisQsMotion
import com.android.systemui.qs.composefragment.QSFragmentCompose
import com.android.systemui.qs.composefragment.mist.MistQSFragmentCompose
import com.android.systemui.qs.composefragment.viewmodel.QSFragmentComposeViewModel
import com.android.systemui.qs.flags.MistQsMode
import com.android.systemui.qs.panels.data.repository.AxQsSettingsRepository
import com.android.systemui.qs.panels.shared.model.AxQsPanelMode
import com.android.systemui.rising.scene.shade.LockscreenQuickSettingsInteractor
import com.android.systemui.scene.domain.interactor.SceneBackInteractor
import com.android.systemui.scene.domain.interactor.SceneInteractor
import com.android.systemui.scene.shared.model.SceneFamilies
import com.android.systemui.scene.shared.model.Scenes
import com.android.systemui.scene.shared.model.TransitionKeys
import javax.inject.Inject
import javax.inject.Provider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus

/** The UI of a QS fragment, drawn without attaching the fragment. */
interface RisingSceneQsContent {
    val sceneViewModel: QSFragmentComposeViewModel

    fun attachToScene(scope: CoroutineScope)

    /** Leaves every edit mode, see [com.android.systemui.plugins.qs.QS.closeCustomizer]. */
    fun closeCustomizer()

    /** See [com.android.systemui.plugins.qs.QS.setCollapseExpandAction]. */
    fun setCollapseExpandAction(action: Runnable?)

    /** See [com.android.systemui.plugins.qs.QS.setQsExpansion]. */
    fun setQsExpansion(
        qsExpansionFraction: Float,
        panelExpansionFraction: Float,
        headerTranslation: Float,
        squishinessFraction: Float,
    )

    /** Whether [SceneQs] animates by itself from QQS to QS, following the QS expansion. */
    val animatesQsExpansion: Boolean
        get() = false

    /** Whether the panel opens with the MIUI animation. Backed by snapshot state. */
    val usesMiuiAnimation: Boolean
        get() = false

    /** Whether a finger is moving the panel. */
    fun setPanelTracking(tracking: Boolean) {}

    /** See [com.android.systemui.plugins.qs.QS.setOverScrollAmount]. */
    fun setOverScrollAmount(overScrollAmount: Int)

    @Composable fun SceneQs(modifier: Modifier)

    @Composable fun ContentScope.SceneQqs(modifier: Modifier)
}

/**
 * Shared by the Shade (QQS) and Quick Settings scenes, so there is one QS view model and the media
 * hosts are initialized once.
 */
@SysUISingleton
class RisingSceneQsHost
@Inject
constructor(
    private val oneUi: Provider<QSFragmentCompose>,
    private val mist: Provider<MistQSFragmentCompose>,
    private val sceneInteractor: SceneInteractor,
    private val sceneBackInteractor: SceneBackInteractor,
    private val deviceEntryInteractor: DeviceEntryInteractor,
    private val lockscreenQuickSettingsInteractor: LockscreenQuickSettingsInteractor,
    private val qsSettings: AxQsSettingsRepository,
    @Application private val applicationScope: CoroutineScope,
    @Main private val mainDispatcher: CoroutineDispatcher,
) {
    private val content: RisingSceneQsContent by lazy {
        val fragment: RisingSceneQsContent =
            if (MistQsMode.isEnabled) mist.get() else oneUi.get()
        fragment.attachToScene(applicationScope + mainDispatcher)
        fragment.setCollapseExpandAction { collapseOrExpandQs() }
        attachedViewModel.value = fragment.sceneViewModel
        fragment
    }

    private val attachedViewModel = MutableStateFlow<QSFragmentComposeViewModel?>(null)

    /**
     * Whether anything is being edited: the tiles, the sections, the OneUI tile container or the
     * tile picker. The scene framework only knows about the first one.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val isEditing: Flow<Boolean> =
        attachedViewModel
            .flatMapLatest { viewModel ->
                if (viewModel == null) {
                    flowOf(false)
                } else {
                    combine(
                        viewModel.containerViewModel.editModeViewModel.isEditingFlow,
                        viewModel.sectionEditModeViewModel.isEditingSections,
                        viewModel.isEditingOneUi,
                        viewModel.showTilePicker,
                    ) { tiles, sections, oneUi, picker ->
                        tiles || sections || oneUi || picker
                    }
                }
            }
            .distinctUntilChanged()

    /** Whether a full screen editor or the tile picker covers QS, so the header has to hide. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val isCustomizing: Flow<Boolean> =
        attachedViewModel
            .flatMapLatest { viewModel -> viewModel?.isCustomizingUi ?: flowOf(false) }
            .distinctUntilChanged()

    /** Whether everything but the brightness slider has to hide while the slider is dragged. */
    val isBrightnessMirrorShowing: Boolean
        get() = RisingQsStyle.current != RisingQsStyle.Stock && content.sceneViewModel.showingMirror

    /**
     * The split of the Modular style: notifications (Shade scene) and QS (Quick Settings scene) are
     * separate panels. Like in the legacy shade, only while the device is unlocked.
     */
    private val split: Flow<ModularSplit> =
        combine(
                qsSettings.panelMode,
                qsSettings.panelSwipeEnabled,
                deviceEntryInteractor.isDeviceEntered,
            ) { panelMode, canSwipe, isEntered ->
                val isSplit =
                    MistQsMode.isEnabled && isEntered && panelMode == AxQsPanelMode.SEPARATE
                ModularSplit(isSplit = isSplit, canSwipe = isSplit && canSwipe)
            }
            .distinctUntilChanged()

    private data class ModularSplit(val isSplit: Boolean, val canSwipe: Boolean)

    /** The actions of the Shade scene: in the split, it never leads down to QS. */
    fun shadeActions(
        actions: Flow<Map<UserAction, UserActionResult>>
    ): Flow<Map<UserAction, UserActionResult>> =
        combine(actions, split) { all, split ->
            if (!split.isSplit) return@combine all
            buildMap<UserAction, UserActionResult> {
                putAll(all - Swipe.Down)
                closeToHome()
                if (split.canSwipe && Swipe.Up in all) {
                    put(
                        Swipe.Left,
                        UserActionResult(Scenes.QuickSettings, TransitionKeys.ModularPanelSwipe),
                    )
                }
            }
        }

    /** The actions of the Quick Settings scene: in the split, it never leads up to the shade. */
    fun quickSettingsActions(
        actions: Flow<Map<UserAction, UserActionResult>>
    ): Flow<Map<UserAction, UserActionResult>> =
        combine(actions, split, isEditing) { all, split, isEditing ->
            // "Back" and "swipe up" must not leave QS while editing. Google still closes it with a
            // swipe from the bottom edge, but these editors can't move out with the finger.
            if (isEditing) {
                return@combine all - setOf(Back, Swipe.Up, Swipe.Up(fromSource = Edge.Bottom))
            }
            if (!split.isSplit) return@combine all
            buildMap<UserAction, UserActionResult> {
                putAll(all)
                closeToHome()
                if (split.canSwipe && Swipe.Up in all) {
                    put(
                        Swipe.Right,
                        UserActionResult(Scenes.Shade, TransitionKeys.ModularPanelSwipe),
                    )
                }
            }
        }

    private fun MutableMap<UserAction, UserActionResult>.closeToHome() {
        for (action in listOf(Back, Swipe.Up)) {
            if (action in this) put(action, UserActionResult(SceneFamilies.Home))
        }
    }

    /**
     * How far the notification list is moved out to the left by a swipe between the panels, from 0
     * to 1. The list is a view, so the scenes can't move it.
     */
    val notificationsSwipe = MutableStateFlow(0f)

    /** What the MIUI animation of the notification list follows, like the one of the tiles. */
    val miuiShadeExpansion = MutableStateFlow(MiuiShadeExpansion())

    data class MiuiShadeExpansion(
        val expansion: Float = 0f,
        val enabled: Boolean = false,
        val fromLeft: Boolean = false,
    )

    private val QQS_SCENE = SceneKey("RisingQqs")

    private val SPLIT = 0.4f

    private var qsShown = false
    private var qqsShown = false
    private var panelSwiping = false
    private var pulledFromLeft = false

    /** The state of the scene container, which knows how far the shade is open. */
    private var sceneState: SceneTransitionLayoutState? = null

    @Composable
    fun QuickSettings(
        scope: ContentScope,
        visible: Boolean,
        modifier: Modifier = Modifier,
    ) {
        val fade = with(scope) { shadeQsFade(isQs = true) }
        if (visible) {
            DisposableEffect(Unit) {
                sceneState = scope.layoutState
                latchPullSide()
                qsShown = true
                update()
                onDispose {
                    qsShown = false
                    content.closeCustomizer()
                    update()
                }
            }
            FollowPanelExpansion(scope)
            // QQS is already moved by the Shade scene when it is pulled too far.
            FollowOverscroll(scope)
        }
        content.SceneQs(modifier.then(fade))
    }

    @Composable
    fun QuickQuickSettings(scope: ContentScope, modifier: Modifier = Modifier) {
        with(scope) {
            if (isVisible()) {
                DisposableEffect(Unit) {
                    sceneState = layoutState
                    latchPullSide()
                    qqsShown = true
                    update()
                    onDispose {
                        qqsShown = false
                        update()
                    }
                }
                FollowPanelExpansion(this)
            }
            // Like the fragment, QQS gets its own layout, so its element keys can't collide with
            // the ones of the shade scene.
            val state =
                rememberMutableSceneTransitionLayoutState(
                    initialScene = QQS_SCENE,
                    transitions = transitions {},
                )
            SceneTransitionLayout(
                state = state,
                modifier = modifier.then(shadeQsFade(isQs = false)),
                debugName = "RisingQqs",
            ) {
                scene(QQS_SCENE) { with(content) { SceneQqs(Modifier) } }
            }
        }
    }

    /** Plays the entrance of the Modular style with the finger, like the legacy shade did. */
    @Composable
    private fun FollowPanelExpansion(scope: ContentScope) {
        if (!MistQsMode.isEnabled) return
        val state = scope.layoutState
        LaunchedEffect(state) {
            snapshotFlow {
                    val transitionState = state.transitionState
                    listOf(
                        openFraction(transitionState),
                        qsFraction(transitionState),
                        swipeFraction(transitionState),
                        isTracking(transitionState),
                        content.usesMiuiAnimation,
                    )
                }
                .collect { updateExpansion() }
        }
        LaunchedEffect(state) {
            snapshotFlow { swipeFraction(state.transitionState) }
                .collectLatest { swipe ->
                    if (swipe == null && notificationsSwipe.value > 0.5f) {
                        // QS is open: wait until its scene has moved the list off the screen.
                        repeat(2) { withFrameNanos {} }
                    }
                    notificationsSwipe.value = swipe ?: 0f
                }
        }
    }

    @Composable
    private fun FollowOverscroll(scope: ContentScope) {
        if (!MistQsMode.isEnabled) return
        val effect = scope.verticalOverscrollEffect as? OffsetOverscrollEffect ?: return
        LaunchedEffect(effect) {
            try {
                snapshotFlow { effect.rawDistance.value.toInt().coerceAtLeast(0) }
                    .collect { content.setOverScrollAmount(it) }
            } finally {
                content.setOverScrollAmount(0)
            }
        }
    }

    /** Which half of the screen the shade was pulled from, kept until it is closed again. */
    private fun latchPullSide() {
        if (qsShown || qqsShown) return
        pulledFromLeft = lastTouchFromLeft
        (content as? QS)?.setQsExpansionFromLeft(pulledFromLeft)
    }

    private fun isTracking(state: TransitionState): Boolean =
        state is TransitionState.Transition && state.isUserInputOngoing

    /** How far a sideways swipe is from the notifications to QS, null if there is none. */
    private fun swipeFraction(state: TransitionState): Float? =
        when {
            !isPanelSwipe(state) -> null
            state.isTransitioning(to = Scenes.QuickSettings) ->
                (state as TransitionState.Transition).progress.coerceIn(0f, 1f)
            else -> (1f - (state as TransitionState.Transition).progress).coerceIn(0f, 1f)
        }

    /** Whether the panels of the Modular split are being swiped sideways. */
    fun isPanelSwipe(state: TransitionState): Boolean =
        state is TransitionState.Transition && state.key == TransitionKeys.ModularPanelSwipe

    /** How far QQS is expanded to QS. Only a swipe between both scenes is in between. */
    private fun qsFraction(state: TransitionState): Float =
        when {
            state.isTransitioning(from = Scenes.Shade, to = Scenes.QuickSettings) ->
                (state as TransitionState.Transition).progress.coerceIn(0f, 1f)
            state.isTransitioning(from = Scenes.QuickSettings, to = Scenes.Shade) ->
                (1f - (state as TransitionState.Transition).progress).coerceIn(0f, 1f)
            state is TransitionState.Transition.ChangeScene ->
                if (Scenes.QuickSettings == state.fromScene || Scenes.QuickSettings == state.toScene)
                    1f
                else 0f
            // Idle can be seen before the scene that was left is disposed, so [qsShown] is not
            // enough to tell whether QS is still open.
            else -> if (state.currentScene == Scenes.QuickSettings) 1f else 0f
        }

    /** How far the shade is open: 0 when closed, 1 when open or when moving between its panels. */
    private fun openFraction(state: TransitionState): Float {
        // Another overlay, such as the bouncer, shown over a shade scene doesn't close it.
        if (state !is TransitionState.Transition.ChangeScene) {
            return if (state.currentScene in SHADE_SCENES) 1f else 0f
        }
        val opening = state.toScene in SHADE_SCENES
        val closing = state.fromScene in SHADE_SCENES
        return when {
            opening && closing -> 1f
            opening -> state.progress.coerceIn(0f, 1f)
            closing -> (1f - state.progress).coerceIn(0f, 1f)
            else -> 0f
        }
    }

    @Composable
    private fun ContentScope.isVisible(): Boolean = isAlwaysComposedContentVisible()

    /**
     * Cross-fades QQS and QS with the finger while swiping between the Shade and Quick Settings
     * scenes: QQS is gone by 40% of the way and QS appears after that.
     */
    private fun ContentScope.shadeQsFade(isQs: Boolean): Modifier {
        val outer = layoutState
        return Modifier.graphicsLayer {
            val state = outer.transitionState
            if (state !is TransitionState.Transition) return@graphicsLayer
            if (MistQsMode.isEnabled) {
                val swipe = swipeFraction(state)
                if (swipe != null) {
                    // QS slides in by itself.
                    if (!isQs) {
                        translationX = -size.width * swipe
                        alpha = 1f - LunarisQsMotion.panelSwipeAlpha(swipe)
                    }
                    return@graphicsLayer
                }
                // The Modular style has its own entrance. Only hide the very first frames, in
                // which it may not have received the expansion yet.
                val open = openFraction(state)
                if (open < 1f) {
                    alpha = (open / ENTRANCE_START).coerceIn(0f, 1f)
                    return@graphicsLayer
                }
            }
            // Swiping the shade closed: QQS is gone by the halfway point.
            if (
                !isQs &&
                    (state.isTransitioning(from = Scenes.Shade, to = Scenes.Gone) ||
                        state.isTransitioning(from = Scenes.Shade, to = Scenes.Lockscreen))
            ) {
                alpha = (1f - state.progress * 2f).coerceIn(0f, 1f)
                return@graphicsLayer
            }
            val toQs =
                when {
                    state.isTransitioning(from = Scenes.Shade, to = Scenes.QuickSettings) ->
                        state.progress
                    state.isTransitioning(from = Scenes.QuickSettings, to = Scenes.Shade) ->
                        1f - state.progress
                    else -> return@graphicsLayer
                }
            if (content.animatesQsExpansion) {
                // QS fades and moves by itself. QQS fades with the same curve.
                if (!isQs) {
                    val fraction = ((toQs - FADE_START) / (FADE_END - FADE_START)).coerceIn(0f, 1f)
                    alpha = 1f - FastOutSlowInEasing.transform(fraction)
                }
                return@graphicsLayer
            }
            alpha =
                if (isQs) ((toQs - SPLIT) / (1f - SPLIT)).coerceIn(0f, 1f)
                else (1f - toQs / SPLIT).coerceIn(0f, 1f)
        }
    }

    /** The values the legacy shade used to push into the fragment. */
    private fun update() {
        content.sceneViewModel.apply {
            val visible = qsShown || qqsShown
            isQsVisible = visible
            isPanelExpanded = visible
            isQsExpanded = qsShown
            isSmallScreen = true
        }
        updateExpansion()
    }

    private fun updateExpansion() {
        if (MistQsMode.isEnabled) {
            val shown = qsShown || qqsShown
            val state = sceneState?.transitionState
            val open = state?.let(::openFraction) ?: 1f
            content.setPanelTracking(shown && state != null && isTracking(state))
            content.setQsExpansion(
                qsExpansionFraction = if (qsShown) state?.let(::qsFraction) ?: 1f else 0f,
                panelExpansionFraction = if (shown) open else 0f,
                headerTranslation = 0f,
                // Starts halfway, like in the legacy shade. Shared with the tiles of the other
                // panels, so it has to be 1 when closed.
                squishinessFraction = if (shown) 0.5f + 0.5f * open else 1f,
            )
            miuiShadeExpansion.value =
                MiuiShadeExpansion(
                    expansion = if (shown) open else 0f,
                    // An unlocked lockscreen switches the status bar state when the finger is
                    // lifted, which would start or stop the animation halfway.
                    enabled =
                        content.usesMiuiAnimation &&
                            state?.isTransitioningFromOrTo(Scenes.Lockscreen) != true,
                    fromLeft = pulledFromLeft,
                )
            val swipe = if (shown) state?.let(::swipeFraction) else null
            if (swipe != null || panelSwiping) {
                panelSwiping = swipe != null
                (content as? QS)?.setPanelSwipeProgress(swipe ?: -1f)
            }
            if (!shown) notificationsSwipe.value = 0f
        } else {
            content.sceneViewModel.apply {
                setQsExpansionValue(if (qsShown) 1f else 0f)
                panelExpansionFraction = 1f
                squishinessFraction = 1f
            }
        }
    }

    /** What the legacy shade did for the fragment's swipe back and accessibility action. */
    private fun collapseOrExpandQs() {
        if (sceneInteractor.currentSceneAsState == Scenes.QuickSettings) {
            applicationScope.launch(mainDispatcher) {
                // The same destination as swiping up.
                if (split.first().isSplit) {
                    sceneInteractor.changeScene(SceneFamilies.Home, "RisingSceneQsHost collapse")
                    return@launch
                }
                val backScene =
                    sceneBackInteractor.backScene.first()?.takeIf { it != Scenes.QuickSettings }
                sceneInteractor.changeScene(backScene ?: Scenes.Shade, "RisingSceneQsHost collapse")
            }
        } else if (
            deviceEntryInteractor.isDeviceEntered.value ||
                lockscreenQuickSettingsInteractor.isAllowed.value
        ) {
            sceneInteractor.changeScene(Scenes.QuickSettings, "RisingSceneQsHost expand")
        }
    }

    companion object {
        /** Whether the last touch on the scene window started on its left half. */
        @JvmStatic var lastTouchFromLeft = false

        private const val ENTRANCE_START = 0.05f

        // See axFromQuickQuickSettingsToQuickSettings.
        private const val FADE_START = 0.15f
        private const val FADE_END = 0.85f
        private val SHADE_SCENES = setOf(Scenes.Shade, Scenes.QuickSettings)
    }
}
