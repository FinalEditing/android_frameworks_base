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

package com.android.systemui.rising.scene.lockscreen

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.animation.scene.ElementContentScope
import com.android.compose.animation.scene.MovableElementContentScope
import com.android.systemui.axdynamicbar.ui.AxDynamicBarKeyguardExpansion
import com.android.systemui.communal.domain.interactor.WidgetTrampolineInteractor
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.lockscreen.ExtraInfoWidgetsController
import com.android.systemui.lockscreen.KeyguardWidgetHostController
import com.android.systemui.lockscreen.LockScreenWidgets
import com.android.systemui.lockscreen.WidgetViewport
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.plugins.FalsingManager
import com.android.systemui.plugins.keyguard.ui.composable.elements.BaseLockscreenElement
import com.android.systemui.plugins.keyguard.ui.composable.elements.BaseLockscreenElement.ElementSource
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElement
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElementProvider
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenScope
import com.android.systemui.plugins.keyguard.ui.composable.elements.MovableLockscreenElement
import com.android.systemui.res.R
import com.android.systemui.rising.scene.RisingLockscreenKeys
import com.android.systemui.settings.UserTracker
import com.android.systemui.shade.ShadeDisplayAware
import com.android.systemui.statusbar.phone.SystemUIDialogFactory
import com.android.systemui.statusbar.policy.KeyguardStateController
import javax.inject.Inject
import org.lunaris.extrainfowidgets.ExtraInfoFreeformView

/**
 * RisingOS lockscreen widgets as lockscreen elements: the AOD style, the info widgets and the lock
 * screen widgets with the app widgets under them. The legacy lockscreen adds the same views in
 * AODStyleSection, InfoWidgetsSection and KeyguardWidgetViewSection; here each one is a lockscreen element that Google's clock regions
 * place.
 */
@SysUISingleton
class RisingLockscreenViewsElementProvider
@Inject
constructor(
    @param:ShadeDisplayAware private val context: Context,
    private val infoWidgetsController: ExtraInfoWidgetsController,
    private val activityStarter: ActivityStarter,
    private val falsingManager: FalsingManager,
    private val userTracker: UserTracker,
    private val keyguardStateController: KeyguardStateController,
    private val trampolineInteractor: WidgetTrampolineInteractor,
    private val dialogFactory: SystemUIDialogFactory,
    private val dynamicBarExpansion: AxDynamicBarKeyguardExpansion,
) : LockscreenElementProvider {
    override val elements: List<BaseLockscreenElement> by lazy {
        listOf(
            AodStyleElement(),
            InfoWidgetsElement(),
            IndependentInfoWidgetsElement(),
            WidgetsElement(),
        )
    }

    /**
     * The independent info widgets. [InfoWidgetsElement] creates the view, whose settings and data
     * come from the info widgets container, and [IndependentInfoWidgetsElement] shows it.
     */
    private var independentInfoWidgets by mutableStateOf<ExtraInfoFreeformView?>(null)

    private inner class AodStyleElement : LockscreenElement {
        override val key = RisingLockscreenKeys.AodStyle
        override val context = this@RisingLockscreenViewsElementProvider.context
        override val source = ElementSource.STANDARD

        @Composable
        override fun LockscreenScope<ElementContentScope>.LockscreenElement() {
            RisingLockscreenAndroidView(
                factory = { context ->
                    // The AOD style binds itself through TunerService and the status bar state.
                    LayoutInflater.from(context)
                        .inflate(R.layout.keyguard_aod_style, FrameLayout(context), false)
                        .apply { id = R.id.aod_ls }
                },
                modifier = Modifier.fillMaxWidth().burnInAware(isClock = true),
            )
        }
    }

    private inner class InfoWidgetsElement : MovableLockscreenElement {
        override val key = RisingLockscreenKeys.InfoWidgets
        override val context = this@RisingLockscreenViewsElementProvider.context
        override val source = ElementSource.STANDARD

        @Composable
        override fun LockscreenScope<MovableElementContentScope>.LockscreenElement() {
            RisingLockscreenAndroidView(
                factory = { context ->
                    val freeform =
                        ExtraInfoFreeformView(context).apply {
                            id = R.id.keyguard_independent_info_widgets
                            contentVisible = false
                        }
                    independentInfoWidgets = freeform
                    infoWidgetsController.createView(context, freeform).apply { tag = freeform }
                },
                onRelease = { view ->
                    if (independentInfoWidgets === view.tag) independentInfoWidgets = null
                },
                modifier = Modifier.fillMaxWidth().burnInAware(isClock = false).nonAuthUI(),
            )
        }
    }

    private inner class IndependentInfoWidgetsElement : LockscreenElement {
        override val key = RisingLockscreenKeys.IndependentInfoWidgets
        override val context = this@RisingLockscreenViewsElementProvider.context
        override val source = ElementSource.STANDARD

        @Composable
        override fun LockscreenScope<ElementContentScope>.LockscreenElement() {
            val widgets = independentInfoWidgets
            // The expanded dynamic bar takes the lock screen over, like on the legacy one.
            val isDynamicBarExpanded by
                dynamicBarExpansion.isExpanded.collectAsStateWithLifecycle()
            AndroidView(
                // Touches outside the widgets are not consumed and reach the lock screen below.
                factory = { context -> FrameLayout(context).apply { clipChildren = false } },
                update = { host ->
                    if (host.getChildAt(0) !== widgets) {
                        host.removeAllViews()
                        if (widgets != null) {
                            (widgets.parent as? ViewGroup)?.removeView(widgets)
                            host.addView(
                                widgets,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                ),
                            )
                        }
                    }
                    widgets?.suppressed = isDynamicBarExpanded
                },
                onRelease = { host -> host.removeAllViews() },
                modifier = Modifier.fillMaxSize().burnInAware(isClock = false).nonAuthUI(),
            )
        }
    }

    private inner class WidgetsElement : MovableLockscreenElement {
        override val key = RisingLockscreenKeys.Widgets
        override val context = this@RisingLockscreenViewsElementProvider.context
        override val source = ElementSource.STANDARD

        @Composable
        override fun LockscreenScope<MovableElementContentScope>.LockscreenElement() {
            RisingLockscreenAndroidView(
                factory = { context -> WidgetsContainer(context) },
                onRelease = { container -> container.release() },
                modifier = Modifier.fillMaxWidth().nonAuthUI(),
            )
        }
    }

    /** [LockScreenWidgets] and the app widgets viewport with its host controller. */
    private inner class WidgetsContainer(context: Context) : LinearLayout(context) {
        private val appWidgets =
            WidgetViewport(context).apply {
                id = R.id.keyguard_app_widgets
                visibility = View.GONE
                val padding = (16 * resources.displayMetrics.density).toInt()
                setPadding(padding, 0, padding, 0)
                clipToPadding = true
            }
        private val controller =
            KeyguardWidgetHostController(
                context,
                appWidgets,
                activityStarter,
                falsingManager,
                userTracker,
                keyguardStateController,
                trampolineInteractor,
                dialogFactory,
            )

        init {
            orientation = VERTICAL
            val parent = FrameLayout(context)
            addView(
                (LayoutInflater.from(context).inflate(R.layout.keyguard_clock_widgets, parent, false)
                        as LockScreenWidgets)
                    .apply { id = R.id.keyguard_widgets }
            )
            addView(appWidgets)
            controller.attach()
        }

        fun release() {
            controller.detach()
        }
    }

}
