/*
 * Copyright (C) 2023 The Android Open Source Project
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
 *
 */

package com.android.systemui.keyguard.ui.view.layout.sections

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.UserHandle
import android.provider.Settings
import android.view.View
import android.view.View.GONE
import android.view.View.VISIBLE
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.constraintlayout.widget.ConstraintSet
import androidx.constraintlayout.widget.ConstraintSet.BOTTOM
import androidx.constraintlayout.widget.ConstraintSet.END
import androidx.constraintlayout.widget.ConstraintSet.PARENT_ID
import androidx.constraintlayout.widget.ConstraintSet.START
import androidx.constraintlayout.widget.ConstraintSet.TOP
import com.android.systemui.doze.ambientpeek.AmbientPeekController
import com.android.systemui.doze.ambientpeek.AmbientPeekTapView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.android.systemui.keyguard.domain.interactor.KeyguardInteractor
import com.android.systemui.lifecycle.repeatWhenAttached
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import com.android.systemui.common.ui.ConfigurationState
import com.android.systemui.customization.clocks.R as clocksR
import com.android.systemui.keyguard.shared.model.KeyguardSection
import com.android.systemui.keyguard.ui.viewmodel.KeyguardRootViewModel
import com.android.systemui.res.R
import com.android.systemui.shade.ShadeDisplayAware
import com.android.systemui.shade.domain.interactor.ShadeModeInteractor
import com.android.systemui.statusbar.notification.shared.NotificationMinimalism
import com.android.systemui.statusbar.notification.icon.ui.viewbinder.AlwaysOnDisplayNotificationIconViewStore
import com.android.systemui.statusbar.notification.icon.ui.viewbinder.NotificationIconContainerViewBinder
import com.android.systemui.statusbar.notification.icon.ui.viewbinder.StatusBarIconViewBindingFailureTracker
import com.android.systemui.statusbar.notification.icon.ui.viewmodel.NotificationIconContainerAlwaysOnDisplayViewModel
import com.android.systemui.statusbar.phone.NotificationIconContainer
import com.android.systemui.statusbar.ui.SystemBarUtilsState
import com.android.systemui.util.ui.value
import javax.inject.Inject
import kotlinx.coroutines.DisposableHandle

class AodNotificationIconsSection
@Inject
constructor(
    @ShadeDisplayAware private val context: Context,
    @ShadeDisplayAware private val configurationState: ConfigurationState,
    private val iconBindingFailureTracker: StatusBarIconViewBindingFailureTracker,
    private val nicAodViewModel: NotificationIconContainerAlwaysOnDisplayViewModel,
    private val nicAodIconViewStore: AlwaysOnDisplayNotificationIconViewStore,
    @ShadeDisplayAware private val systemBarUtilsState: SystemBarUtilsState,
    private val rootViewModel: KeyguardRootViewModel,
    private val shadeModeInteractor: ShadeModeInteractor,
    private val ambientPeekController: AmbientPeekController,
    private val keyguardInteractor: KeyguardInteractor,
) : KeyguardSection() {

    private var nicBindingDisposable: DisposableHandle? = null
    private var ambientPeekDisposable: DisposableHandle? = null
    private val nicId = R.id.aod_notification_icon_container
    private lateinit var nic: NotificationIconContainer
    private lateinit var ambientPeekView: AmbientPeekTapView
    private val ambientPeekId = View.generateViewId()
    private var ambientPeekReady = false
    private var suppressAodIcons = false
    private var centerIconsObserver: ContentObserver? = null

    override fun addViews(constraintLayout: ConstraintLayout) {
        nic =
            NotificationIconContainer(context, null).apply {
                id = nicId
                setPaddingRelative(
                    resources.getDimensionPixelSize(R.dimen.below_clock_padding_start_icons),
                    0,
                    resources.getDimensionPixelOffset(R.dimen.shelf_icon_container_padding),
                    0,
                )
                setVisibility(View.INVISIBLE)
            }

        constraintLayout.addView(nic)
        ambientPeekView = AmbientPeekTapView(context).apply {
            id = ambientPeekId
            visibility = GONE
            isClickable = false
        }
        constraintLayout.addView(ambientPeekView)
        ambientPeekView.setClockAnchor(nic)
        registerCenterIconsObserver(constraintLayout)
    }

    override fun bindData(constraintLayout: ConstraintLayout) {
        nicBindingDisposable?.dispose()
        nicBindingDisposable =
            NotificationIconContainerViewBinder.bindWhileAttached(
                nic,
                nicAodViewModel,
                configurationState,
                systemBarUtilsState,
                iconBindingFailureTracker,
                nicAodIconViewStore,
            )
        ambientPeekView.setReadyListener { ready ->
            ambientPeekReady = ready
            updateAodIconVisibility()
        }
        ambientPeekController.setAodIconSuppressionListener { suppress ->
            suppressAodIcons = suppress
            updateAodIconVisibility()
        }
        ambientPeekController.attach(ambientPeekView)
        ambientPeekDisposable?.dispose()
        ambientPeekDisposable = ambientPeekView.repeatWhenAttached {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                launch {
                    combine(keyguardInteractor.primaryBouncerShowing,
                        keyguardInteractor.alternateBouncerShowing) { primary, alternate ->
                        primary || alternate
                    }.collect { ambientPeekController.setBouncerShowing(it) }
                }
            }
        }
        applyCenterAlignment()
    }

    override fun applyConstraints(constraintSet: ConstraintSet) {
        val bottomMargin =
            context.resources.getDimensionPixelSize(R.dimen.keyguard_status_view_bottom_margin)
        val horizontalMargin =
            context.resources.getDimensionPixelSize(clocksR.dimen.status_view_margin_horizontal)
        val height = context.resources.getDimensionPixelSize(R.dimen.notification_shelf_height)
        val isVisible = rootViewModel.isNotifIconContainerVisible.value
        val isFullWidthShade = shadeModeInteractor.isFullWidthShade.value
        val offsetYPx = getVerticalOffsetPx()
        // Blueprint constraints can be requested before this section adds its views,
        // including during a configuration change such as device rotation.
        val peekVisibility = if (::ambientPeekView.isInitialized) ambientPeekView.visibility else GONE

        constraintSet.apply {
            val topMargin = (bottomMargin + offsetYPx).coerceAtLeast(0)
            connect(nicId, TOP, AodPromotedNotificationSection.viewId, BOTTOM, topMargin)

            setGoneMargin(nicId, BOTTOM, bottomMargin)
            setVisibility(nicId, if (suppressAodIcons || ambientPeekReady) View.INVISIBLE else if (isVisible.value) VISIBLE else GONE)

            connect(ambientPeekId, TOP, PARENT_ID, TOP)
            connect(ambientPeekId, BOTTOM, PARENT_ID, BOTTOM)
            connect(ambientPeekId, START, PARENT_ID, START)
            connect(ambientPeekId, END, PARENT_ID, END)
            constrainWidth(ambientPeekId, ConstraintSet.MATCH_CONSTRAINT)
            constrainHeight(ambientPeekId, ConstraintSet.MATCH_CONSTRAINT)
            setVisibility(ambientPeekId, peekVisibility)

            if (NotificationMinimalism.isEnabled || isFullWidthShade) {
                connect(nicId, START, PARENT_ID, START, horizontalMargin)
                connect(nicId, END, PARENT_ID, END, horizontalMargin)
            } else {
                // Don't create a start constraint, so the icons can hopefully right-align.
            }

            constrainHeight(nicId, height)
        }
        applyCenterAlignment()
    }

    override fun removeViews(constraintLayout: ConstraintLayout) {
        unregisterCenterIconsObserver()
        ambientPeekDisposable?.dispose()
        ambientPeekDisposable = null
        ambientPeekController.setAodIconSuppressionListener(null)
        ambientPeekController.detach(ambientPeekView)
        ambientPeekView.setReadyListener(null)
        suppressAodIcons = false
        ambientPeekReady = false
        constraintLayout.removeView(ambientPeekView)
        constraintLayout.removeView(nicId)
        nicBindingDisposable?.dispose()
    }

    private fun updateAodIconVisibility() {
        nic.visibility = if (suppressAodIcons || ambientPeekReady) View.INVISIBLE
            else if (rootViewModel.isNotifIconContainerVisible.value.value) VISIBLE else GONE
    }

    private fun getHorizontalAlignment(): Int {
        if (!NotificationMinimalism.isEnabled) return NotificationIconContainer.ALIGN_LEFT
        val raw = Settings.System.getIntForUser(
            context.contentResolver,
            Settings.System.LOCKSCREEN_NOTIF_ICONS_ALIGNMENT,
            -1,
            UserHandle.USER_CURRENT,
        )
        if (raw < 0) {
            val legacyCenter = Settings.System.getIntForUser(
                context.contentResolver,
                Settings.System.NOTIFICATION_ICONS_CENTER_ALIGNED,
                0,
                UserHandle.USER_CURRENT,
            ) == 1
            return if (legacyCenter) NotificationIconContainer.ALIGN_CENTER
            else NotificationIconContainer.ALIGN_LEFT
        }
        return raw.coerceIn(
            NotificationIconContainer.ALIGN_LEFT,
            NotificationIconContainer.ALIGN_RIGHT,
        )
    }

    private fun getHorizontalEdgeInsetPx(): Int {
        if (!NotificationMinimalism.isEnabled) return 0
        val marginDp = Settings.System.getIntForUser(
            context.contentResolver,
            Settings.System.LOCKSCREEN_NOTIF_ICONS_MARGIN_X,
            0,
            UserHandle.USER_CURRENT,
        ).coerceIn(0, 64)
        return (marginDp * context.resources.displayMetrics.density).toInt()
    }

    private fun getVerticalOffsetPx(): Int {
        if (!NotificationMinimalism.isEnabled) return 0
        val offsetDp = Settings.System.getIntForUser(
            context.contentResolver,
            Settings.System.LOCKSCREEN_NOTIF_ICONS_OFFSET_Y,
            0,
            UserHandle.USER_CURRENT,
        ).coerceIn(-120, 180)
        return (offsetDp * context.resources.displayMetrics.density).toInt()
    }

    private fun applyCenterAlignment() {
        if (!::nic.isInitialized) return
        nic.setHorizontalAlignment(getHorizontalAlignment())
        nic.setHorizontalEdgeInset(getHorizontalEdgeInsetPx())
    }

    private fun registerCenterIconsObserver(constraintLayout: ConstraintLayout) {
        if (!NotificationMinimalism.isEnabled) return
        centerIconsObserver = object : ContentObserver(Handler(context.mainLooper)) {
            override fun onChange(selfChange: Boolean) {
                applyCenterAlignment()
                val cs = ConstraintSet()
                cs.clone(constraintLayout)
                applyConstraints(cs)
                cs.applyTo(constraintLayout)
            }
        }
        val observer = centerIconsObserver!!
        val keys = listOf(
            Settings.System.NOTIFICATION_ICONS_CENTER_ALIGNED,
            Settings.System.LOCKSCREEN_NOTIF_ICONS_ALIGNMENT,
            Settings.System.LOCKSCREEN_NOTIF_ICONS_MARGIN_X,
            Settings.System.LOCKSCREEN_NOTIF_ICONS_OFFSET_Y,
        )
        for (key in keys) {
            context.contentResolver.registerContentObserver(
                Settings.System.getUriFor(key),
                false,
                observer,
                UserHandle.USER_ALL,
            )
        }
    }

    private fun unregisterCenterIconsObserver() {
        centerIconsObserver?.let {
            context.contentResolver.unregisterContentObserver(it)
            centerIconsObserver = null
        }
    }
}
