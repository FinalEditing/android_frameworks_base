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

package com.android.systemui.statusbar.pipeline.mobile.ui.binder

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.Space
import androidx.core.view.isVisible
import com.android.settingslib.graph.SignalDrawable
import com.android.systemui.common.ui.binder.IconViewBinder
import com.android.systemui.kairos.BuildScope
import com.android.systemui.kairos.BuildSpec
import com.android.systemui.kairos.ConflatedMutableEvents
import com.android.systemui.kairos.KairosNetwork
import com.android.systemui.kairos.MutableState
import com.android.systemui.kairos.combine
import com.android.systemui.kairos.effect
import com.android.systemui.kairos.launchEffect
import com.android.systemui.kairos.util.nameTag
import com.android.systemui.plugins.DarkIconDispatcher
import com.android.systemui.res.R
import com.android.systemui.statusbar.StatusBarIconView
import com.android.systemui.statusbar.core.NewStatusBarIcons
import com.android.systemui.statusbar.pipeline.mobile.domain.model.SignalIconModel
import com.android.systemui.statusbar.pipeline.mobile.ui.MobileViewLogger
import com.android.systemui.statusbar.pipeline.mobile.ui.model.NetworkType
import com.android.systemui.statusbar.pipeline.mobile.ui.SignalIconLoader
import com.android.systemui.statusbar.pipeline.mobile.ui.viewmodel.LocationBasedMobileViewModelKairos
import com.android.systemui.statusbar.pipeline.shared.ui.binder.ModernStatusBarViewBinding
import com.android.systemui.statusbar.pipeline.shared.ui.binder.ModernStatusBarViewVisibilityHelper
import com.android.systemui.util.lifecycle.kairos.repeatWhenAttachedToWindow
import com.android.systemui.util.lifecycle.kairos.repeatWhenWindowIsVisible
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch

object MobileIconBinderKairos {

    private var signalIconLoader: SignalIconLoader? = null

    private fun initSignalIconLoader(context: Context): SignalIconLoader {
        if (signalIconLoader == null) {
            signalIconLoader = SignalIconLoader(context)
        }
        return signalIconLoader!!
    }

    fun bind(
        subId: Int,
        view: ViewGroup,
        viewModel: BuildSpec<LocationBasedMobileViewModelKairos>,
        @StatusBarIconView.VisibleState
        initialVisibilityState: Int = StatusBarIconView.STATE_HIDDEN,
        logger: MobileViewLogger,
        scope: CoroutineScope,
        kairosNetwork: KairosNetwork,
    ): Pair<ModernStatusBarViewBinding, Job> {
        val binding = ModernStatusBarViewBindingKairosImpl(subId, initialVisibilityState)
        val mobileDrawable = SignalDrawable(view.context)
        return binding to
            scope.launch {
                kairosNetwork.activateSpec(
                    nameTag { "MobileIconBinderKairos.bind(subId=$subId)" }
                ) {
                    bind(
                        view = view,
                        mobileDrawable = mobileDrawable,
                        viewModel = viewModel.applySpec(),
                        logger = logger,
                        binding = binding,
                    )
                }
            }
    }

    private class ModernStatusBarViewBindingKairosImpl(subId: Int, initialVisibilityState: Int) :
        ModernStatusBarViewBinding {

        @JvmField var shouldIconBeVisible: Boolean = false
        @JvmField var isCollecting: Boolean = false

        // TODO(b/238425913): We should log this visibility state.
        val visibility =
            MutableState(
                initialVisibilityState,
                nameTag { "ModernStatusBarViewBindingKairosImpl(subId=$subId).visibility" },
            )
        val iconTint =
            MutableState(
                MobileIconColors(
                    tint = DarkIconDispatcher.DEFAULT_ICON_TINT,
                    contrast = DarkIconDispatcher.DEFAULT_INVERSE_ICON_TINT,
                ),
                nameTag { "ModernStatusBarViewBindingKairosImpl(subId=$subId).iconTint" },
            )
        val decorTint =
            MutableState(
                Color.WHITE,
                nameTag { "ModernStatusBarViewBindingKairosImpl(subId=$subId).decorTint" },
            )

        override fun getShouldIconBeVisible(): Boolean = shouldIconBeVisible

        override fun onVisibilityStateChanged(state: Int) {
            visibility.setValue(state)
        }

        override fun onIconTintChanged(newTint: Int, contrastTint: Int) {
            iconTint.setValue(MobileIconColors(tint = newTint, contrast = contrastTint))
        }

        override fun onDecorTintChanged(newTint: Int) {
            decorTint.setValue(newTint)
        }

        override fun isCollecting(): Boolean = isCollecting
    }

    private fun BuildScope.bind(
        view: ViewGroup,
        mobileDrawable: SignalDrawable,
        viewModel: LocationBasedMobileViewModelKairos,
        logger: MobileViewLogger,
        binding: ModernStatusBarViewBindingKairosImpl,
    ) {
        viewModel.isVisible.observe(
            name = nameTag("MobileIconBinderKairos.bindingShouldIconBeVisible")
        ) {
            binding.shouldIconBeVisible = it
        }

        val mobileGroupView = view.requireViewById<ViewGroup>(R.id.mobile_group)
        val activityContainer = view.requireViewById<View>(R.id.inout_container)
        val activityIn = view.requireViewById<ImageView>(R.id.mobile_in)
        val activityOut = view.requireViewById<ImageView>(R.id.mobile_out)
        val networkTypeView = view.requireViewById<ImageView>(R.id.mobile_type)
        val networkTypeContainer = view.requireViewById<FrameLayout>(R.id.mobile_type_container)
        val iconView = view.requireViewById<ImageView>(R.id.mobile_signal)
        val roamingView = view.requireViewById<ImageView>(R.id.mobile_roaming)
        val roamingSpace = view.requireViewById<Space>(R.id.mobile_roaming_space)
        val dotView = view.requireViewById<StatusBarIconView>(R.id.status_bar_dot)

        val isVisible = viewModel.isVisible.sample()
        effect(name = nameTag("MobileIconBinderKairos.viewIsVisibleInitEffect")) {
            view.isVisible = isVisible
            iconView.isVisible = true
        }

        repeatWhenAttachedToWindow(
            view,
            nameTag { "MobileIconBinderKairos.repeatWhenAttachedToWindow" },
        ) {
            // isVisible controls the visibility state of the outer group, and thus it needs
            // to run in the CREATED lifecycle so it can continue to watch while invisible
            // See (b/291031862) for details
            viewModel.isVisible.observe(name = nameTag { "MobileIconBinderKairos.isVisible" }) {
                isVisible ->
                viewModel.verboseLogger?.logBinderReceivedVisibility(
                    view,
                    viewModel.subscriptionId,
                    isVisible,
                )
                view.isVisible = isVisible
                // [StatusIconContainer] can get out of sync sometimes. Make sure to
                // request another layout when this changes.
                view.requestLayout()
            }
        }

        repeatWhenWindowIsVisible(
            view,
            nameTag { "MobileIconBinderKairos.repeatWhenWindowIsVisible" },
        ) {
            logger.logCollectionStarted(view, viewModel)
            binding.isCollecting = true
            launchEffect(name = nameTag { "MobileIconBinderKairos.bindingIsCollectingEffect" }) {
                try {
                    awaitCancellation()
                } finally {
                    binding.isCollecting = false
                    logger.logCollectionStopped(view, viewModel)
                }
            }

            binding.visibility.observe(
                name = nameTag { "MobileIconBinderKairos.setVisibilityState" }
            ) { state ->
                ModernStatusBarViewVisibilityHelper.setVisibilityState(
                    state,
                    mobileGroupView,
                    dotView,
                )
                view.requestLayout()
            }

            // Set the icon for the triangle
            val loader = initSignalIconLoader(view.context)
            var currentIcon: SignalIconModel? = null

            fun drawIcon(newIcon: SignalIconModel, forceRequestLayout: Boolean) {
                val oldIcon = currentIcon
                currentIcon = newIcon
                val shouldRequestLayout =
                    forceRequestLayout ||
                        when {
                            oldIcon == null -> true
                            oldIcon::class != newIcon::class &&
                                (oldIcon is SignalIconModel.Satellite ||
                                    newIcon is SignalIconModel.Satellite) -> true
                            oldIcon is SignalIconModel.CellularTypeIconModel &&
                                newIcon is SignalIconModel.CellularTypeIconModel -> {
                                oldIcon.numberOfLevels != newIcon.numberOfLevels
                            }
                            else -> false
                        }
                var layoutHeightChanged = false
                if (newIcon is SignalIconModel.CellularTypeIconModel) {
                    val packedSignalDrawableState = newIcon.toSignalDrawableState()
                    viewModel.verboseLogger?.logBinderReceivedSignalCellularTypeIcon(
                        parentView = view,
                        subId = viewModel.subscriptionId,
                        icon = newIcon,
                        packedSignalDrawableState = packedSignalDrawableState,
                        shouldRequestLayout = shouldRequestLayout,
                    )

                    val overlayDrawable =
                        if (
                            newIcon is SignalIconModel.CellularTypeIconModel.Cellular &&
                                loader.hasOverlayIcons()
                        ) {
                            val targetSize =
                                if (NewStatusBarIcons.isEnabled) {
                                    view.context.resources.getDimensionPixelSize(
                                        R.dimen.status_bar_mobile_signal_size
                                    )
                                } else {
                                    mobileDrawable.intrinsicWidth.takeIf { it > 0 }
                                }
                            loader.loadSignalIcon(newIcon.level, newIcon.numberOfLevels, targetSize)
                        } else {
                            null
                        }

                    if (overlayDrawable != null) {
                        iconView.setImageDrawable(overlayDrawable)
                        if (NewStatusBarIcons.isEnabled) {
                            val targetHeight =
                                view.context.resources.getDimensionPixelSize(
                                    R.dimen.status_bar_mobile_signal_size
                                )
                            if (iconView.layoutParams.height != targetHeight) {
                                iconView.layoutParams.height = targetHeight
                                layoutHeightChanged = true
                            }
                        }
                    } else {
                        iconView.setImageDrawable(mobileDrawable)
                        mobileDrawable.level = packedSignalDrawableState
                        if (NewStatusBarIcons.isEnabled) {
                            val targetHeight =
                                view.context.resources.getDimensionPixelSize(
                                    R.dimen.status_bar_mobile_signal_size_updated
                                )
                            if (iconView.layoutParams.height != targetHeight) {
                                iconView.layoutParams.height = targetHeight
                                layoutHeightChanged = true
                            }
                        }
                    }
                    viewModel.verboseLogger?.logBinderSignalIconResult(
                        parentView = view,
                        subId = viewModel.subscriptionId,
                        unpackedLevel = mobileDrawable.unpackLevel(),
                    )
                } else if (newIcon is SignalIconModel.Satellite) {
                    viewModel.verboseLogger?.logBinderReceivedSignalSatelliteIcon(
                        parentView = view,
                        subId = viewModel.subscriptionId,
                        icon = newIcon,
                    )
                    IconViewBinder.bind(newIcon.icon, iconView)
                }
                if (shouldRequestLayout || layoutHeightChanged) {
                    iconView.requestLayout()
                }
            }

            viewModel.icon.observe(name = nameTag { "MobileIconBinderKairos.setIcon" }) { newIcon
                ->
                drawIcon(newIcon, forceRequestLayout = false)
            }

            // Bridge SignalIconLoader's external reload callback (fired when the user toggles the
            // custom-overlay setting) into the Kairos graph, so the icon is redrawn immediately
            // instead of waiting for the next unrelated icon-model emission.
            val reloadTrigger =
                ConflatedMutableEvents<Unit>(nameTag { "MobileIconBinderKairos.reload" })
            launchEffect(name = nameTag { "MobileIconBinderKairos.reloadCallbackEffect" }) {
                val reloadCallback: () -> Unit = { reloadTrigger.emit(Unit) }
                loader.addReloadCallback(reloadCallback)
                try {
                    awaitCancellation()
                } finally {
                    loader.removeReloadCallback(reloadCallback)
                }
            }
            reloadTrigger.observe(name = nameTag { "MobileIconBinderKairos.applyReload" }) {
                currentIcon?.let { drawIcon(it, forceRequestLayout = true) }
            }

            viewModel.contentDescription.observe(
                name = nameTag { "MobileIconBinderKairos.bindContentDescription" }
            ) {
                MobileContentDescriptionViewBinder.bind(it, view)
            }

            // Set the network type icon
            viewModel.networkTypeIcon.observe(
                name = nameTag { "MobileIconBinderKairos.networkTypeIcon" }
            ) { networkType ->
                viewModel.verboseLogger?.logBinderReceivedNetworkTypeIcon(
                    view,
                    viewModel.subscriptionId,
                    networkType as NetworkType?,
                )
                val dataTypeId = (networkType as? NetworkType.Drawable)?.wrapped
                dataTypeId?.let { IconViewBinder.bind(dataTypeId, networkTypeView) }
                val prevVis = networkTypeContainer.visibility
                networkTypeContainer.visibility =
                    if (dataTypeId != null) View.VISIBLE else View.GONE

                if (prevVis != networkTypeContainer.visibility) {
                    view.requestLayout()
                }
            }

            // Set the network type background and tint
            viewModel.networkTypeBackground.observe(
                name = nameTag { "MobileIconBinderKairos.networkTypeBackground" }
            ) { background ->
                networkTypeContainer.setBackgroundResource(background?.resId ?: 0)
            }

            combine(viewModel.networkTypeBackground, binding.iconTint) { background, colors ->
                    Pair(background != null, colors)
                }
                .observe(name = nameTag { "MobileIconBinderKairos.networkTypeTint" }) {
                    (hasBackground, colors) ->
                    val tint = ColorStateList.valueOf(colors.tint)
                    val contrast = ColorStateList.valueOf(colors.contrast)
                    iconView.imageTintList = tint
                    // Tint will invert when this bit changes
                    if (hasBackground) {
                        networkTypeContainer.backgroundTintList = tint
                        networkTypeView.imageTintList = contrast
                    } else {
                        networkTypeView.imageTintList = tint
                    }
                    roamingView.imageTintList = tint
                    activityIn.imageTintList = tint
                    activityOut.imageTintList = tint
                    dotView.setDecorColor(colors.tint)
                }

            // Set the roaming indicator
            viewModel.roaming.observe(name = nameTag { "MobileIconBinderKairos.roaming" }) {
                isRoaming ->
                roamingView.isVisible = isRoaming
                roamingSpace.isVisible = isRoaming
            }

            // Set the activity indicators
            viewModel.activityInVisible.observe(
                name = nameTag { "MobileIconBinderKairos.activityInVisible" }
            ) {
                activityIn.isVisible = it
            }
            viewModel.activityOutVisible.observe(
                name = nameTag { "MobileIconBinderKairos.activityOutVisible" }
            ) {
                activityOut.isVisible = it
            }

            viewModel.activityContainerVisible.observe(
                name = nameTag { "MobileIconBinderKairos.activityContainerVisible" }
            ) {
                activityContainer.isVisible = it
            }

            binding.decorTint.observe(name = nameTag { "MobileIconBinderKairos.decorTint" }) { tint
                ->
                dotView.setDecorColor(tint)
            }
        }
    }
}