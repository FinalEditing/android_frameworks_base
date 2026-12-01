/*
 * Copyright (C) 2025-2026 RisingOS (Revived) Android Project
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

package com.android.systemui.statusbar.pipeline.mobile.ui

import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.om.IOverlayManager
import android.content.res.Resources
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PatternMatcher
import android.os.ServiceManager
import android.os.UserHandle
import android.provider.Settings
import android.util.Log
import com.android.systemui.dagger.SysUISingleton
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@SysUISingleton
class SignalIconLoader @Inject constructor(
    private val context: Context
) {
    enum class DotShapeStyle {
        PILL,
        CIRCLE,
        SHARP,
    }

    @Volatile private var useOverlayIcons: Boolean = false
    @Volatile private var useLevelList: Boolean = false
    @Volatile private var overlayResourceIds4Bar: IntArray? = null
    @Volatile private var overlayResourceIds5Bar: IntArray? = null
    @Volatile private var numberOfLevels: Int = 0
    @Volatile private var iconSize: Int = 0
    @Volatile private var userPreferenceEnabled: Boolean = false
    @Volatile var activeOverlayPackage: String? = null
        private set
    @Volatile var dotShapeStyle: DotShapeStyle = DotShapeStyle.PILL
        private set

    private val contentResolver: ContentResolver = context.contentResolver
    private val reloadCallbacks = CopyOnWriteArrayList<() -> Unit>()
    private val contentBoundsCache = ConcurrentHashMap<Int, RectF>()

    private val _reloadVersion = MutableStateFlow(0)
    val reloadVersion: StateFlow<Int> = _reloadVersion.asStateFlow()

    private val _hasOverlaysFlow = MutableStateFlow(false)
    val hasOverlaysFlow: StateFlow<Boolean> = _hasOverlaysFlow.asStateFlow()

    private val settingsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            super.onChange(selfChange, uri)
            reloadAndNotify()
        }
    }

    private val broadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_RELOAD_MOBILE_ICONS,
                Intent.ACTION_OVERLAY_CHANGED -> {
                    reloadAndNotify()
                }
            }
        }
    }

    init {
        reload()

        try {
            val reloadFilter = IntentFilter(ACTION_RELOAD_MOBILE_ICONS)
            context.registerReceiver(broadcastReceiver, reloadFilter, Context.RECEIVER_EXPORTED)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register reload broadcast receiver", e)
        }

        try {
            val overlayFilter = IntentFilter(Intent.ACTION_OVERLAY_CHANGED).apply {
                addDataScheme("package")
                addDataSchemeSpecificPart("android", PatternMatcher.PATTERN_LITERAL)
            }
            context.registerReceiver(broadcastReceiver, overlayFilter, Context.RECEIVER_EXPORTED)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register overlay broadcast receiver", e)
        }

        try {
            contentResolver.registerContentObserver(
                Settings.System.getUriFor(SETTING_KEY),
                false,
                settingsObserver
            )
            contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.THEME_CUSTOMIZATION_OVERLAY_PACKAGES),
                false,
                settingsObserver
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register settings observers", e)
        }
    }

    private fun reloadAndNotify() {
        reload()
        notifyReloadCallbacks()
    }

    private fun determineIconSize() {
        val resources = context.resources
        try {
            val id = resources.getIdentifier(
                "status_bar_mobile_signal_size",
                "dimen",
                context.packageName
            )
            if (id != 0) {
                iconSize = resources.getDimensionPixelSize(id)
                return
            }
        } catch (e: Exception) {
        }

        iconSize = (24 * resources.displayMetrics.density).toInt()
    }

    private fun resolveActiveOverlayPackage(): String? {
        return try {
            val overlayManager = IOverlayManager.Stub.asInterface(
                ServiceManager.getService(Context.OVERLAY_SERVICE)
            ) ?: return null
            val infos = overlayManager.getOverlayInfosForTarget("android", UserHandle.USER_SYSTEM)
                ?: return null

            val signalOverlay = infos.firstOrNull {
                it.isEnabled && CATEGORY_SIGNAL_ICON == it.category
            }?.packageName
            if (signalOverlay != null) {
                return signalOverlay
            }

            val iconPackOverlay = infos.firstOrNull {
                it.isEnabled && CATEGORY_ICON_PACK_ANDROID == it.category
            }?.packageName
            if (iconPackOverlay != null && packageProvidesSignalDrawables(iconPackOverlay)) {
                return iconPackOverlay
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    private fun packageProvidesSignalDrawables(pkg: String): Boolean {
        return try {
            val res = context.packageManager.getResourcesForApplication(pkg)
            res.getIdentifier("ic_signal_cellular_0_4_bar", "drawable", pkg) != 0 ||
                res.getIdentifier("ic_signal_cellular_0_5_bar", "drawable", pkg) != 0
        } catch (e: Exception) {
            false
        }
    }

    private fun loadUserPreference(detectedOverlayPkg: String?) {
        userPreferenceEnabled = try {
            val setting = Settings.System.getIntForUser(
                contentResolver,
                SETTING_KEY,
                SETTING_UNSET,
                UserHandle.USER_CURRENT
            )
            when (setting) {
                0 -> false
                1 -> true
                else -> detectedOverlayPkg != null || DEFAULT_USE_OVERLAYS
            }
        } catch (e: Exception) {
            detectedOverlayPkg != null || DEFAULT_USE_OVERLAYS
        }
    }

    private fun classifyDotShapeStyle(pkg: String?): DotShapeStyle {
        val normalized = pkg?.lowercase() ?: return DotShapeStyle.PILL
        return when {
            normalized.contains("dotted") ||
                normalized.contains("nothingdot") ||
                normalized.contains("circle") ||
                normalized.contains("circular") ||
                normalized.contains("linedot") ||
                normalized.contains("dec") ||
                normalized.contains("faintui") -> DotShapeStyle.CIRCLE

            normalized.contains("sharp") ||
                normalized.contains("windows") ||
                normalized.contains("rog") ||
                normalized.contains("equal") ||
                normalized.contains("waffle") ||
                normalized.contains("scale") ||
                normalized.contains("stack") -> DotShapeStyle.SHARP

            else -> DotShapeStyle.PILL
        }
    }

    private fun detectOverlayIcons() {
        try {
            val resources = context.resources

            val levelListId = resources.getIdentifier(
                "ic_mobile_level_list",
                "drawable",
                "android"
            )

            if (levelListId != 0) {
                useOverlayIcons = true
                useLevelList = true
                return
            }

            val ids5 = tryLoadIndividualIcons(5)
            val ids4 = tryLoadIndividualIcons(4)
            overlayResourceIds5Bar = ids5
            overlayResourceIds4Bar = ids4

            if (ids5 != null || ids4 != null) {
                useOverlayIcons = true
                useLevelList = false
                numberOfLevels = if (ids5 != null) 5 else 4
                return
            }

            useOverlayIcons = false
        } catch (e: Exception) {
            useOverlayIcons = false
        }
    }

    private fun tryLoadIndividualIcons(barCount: Int): IntArray? {
        val resources = context.resources
        val iconIds = IntArray(barCount + 1) { level ->
            val name = "ic_signal_cellular_${level}_${barCount}_bar"
            resources.getIdentifier(name, "drawable", "android")
        }

        return if (iconIds.all { it != 0 }) iconIds else null
    }

    fun hasOverlayIcons(): Boolean {
        return userPreferenceEnabled && useOverlayIcons
    }

    fun usesLevelList(): Boolean {
        return useLevelList
    }

    fun getOverlayLevelCount(): Int {
        return numberOfLevels
    }

    fun getContentBoundsFraction(numLevels: Int): RectF {
        if (!hasOverlayIcons()) {
            return FULL_BOUNDS
        }
        return contentBoundsCache.computeIfAbsent(numLevels) {
            computeContentBoundsFraction(numLevels)
        }
    }

    private fun computeContentBoundsFraction(numLevels: Int): RectF {
        val maxLevel = (numLevels - 1).coerceAtLeast(1)
        val probeSize = BOUNDS_PROBE_SIZE_PX
        val drawable = loadSignalIcon(maxLevel, numLevels, probeSize) ?: return FULL_BOUNDS
        val bitmap = Bitmap.createBitmap(probeSize, probeSize, Bitmap.Config.ARGB_8888)
        return try {
            val canvas = Canvas(bitmap)
            drawable.setTint(Color.WHITE)
            drawable.setBounds(0, 0, probeSize, probeSize)
            drawable.draw(canvas)

            val pixels = IntArray(probeSize * probeSize)
            bitmap.getPixels(pixels, 0, probeSize, 0, 0, probeSize, probeSize)

            var minX = probeSize
            var minY = probeSize
            var maxX = -1
            var maxY = -1
            for (y in 0 until probeSize) {
                val rowOffset = y * probeSize
                for (x in 0 until probeSize) {
                    val alpha = (pixels[rowOffset + x] ushr 24) and 0xFF
                    if (alpha > 8) {
                        if (x < minX) minX = x
                        if (y < minY) minY = y
                        if (x > maxX) maxX = x
                        if (y > maxY) maxY = y
                    }
                }
            }

            if (maxX < minX || maxY < minY) {
                FULL_BOUNDS
            } else {
                RectF(
                    minX.toFloat() / probeSize,
                    minY.toFloat() / probeSize,
                    (maxX + 1).toFloat() / probeSize,
                    (maxY + 1).toFloat() / probeSize,
                )
            }
        } catch (e: Exception) {
            FULL_BOUNDS
        } finally {
            bitmap.recycle()
        }
    }

    fun loadSignalIcon(level: Int, numberOfLevels: Int, targetSize: Int? = null): Drawable? {
        if (!hasOverlayIcons()) {
            return null
        }

        val boundsSize = targetSize ?: iconSize

        try {
            val resources = context.resources

            if (useLevelList) {
                val levelListId = resources.getIdentifier(
                    "ic_mobile_level_list",
                    "drawable",
                    "android"
                )

                if (levelListId != 0) {
                    val drawable = resources.getDrawable(levelListId, context.theme)
                        ?.constantState?.newDrawable(resources)?.mutate()

                    if (drawable != null) {
                        val mappedLevel = mapToLevelListValue(level, numberOfLevels)
                        drawable.level = mappedLevel
                        drawable.setBounds(0, 0, boundsSize, boundsSize)
                        return drawable
                    }
                }
            }

            val barCount = (numberOfLevels - 1).coerceAtLeast(1)
            val exactIds = when (barCount) {
                4 -> overlayResourceIds4Bar
                5 -> overlayResourceIds5Bar
                else -> null
            }

            val targetIds: IntArray?
            val targetBarCount: Int
            if (exactIds != null) {
                targetIds = exactIds
                targetBarCount = barCount
            } else if (overlayResourceIds5Bar != null) {
                targetIds = overlayResourceIds5Bar
                targetBarCount = 5
            } else {
                targetIds = overlayResourceIds4Bar
                targetBarCount = 4
            }

            if (targetIds != null) {
                val mappedLevel = if (targetBarCount == barCount) {
                    level.coerceIn(0, targetBarCount)
                } else {
                    Math.round(level * targetBarCount.toFloat() / barCount.toFloat())
                        .coerceIn(0, targetBarCount)
                }

                val resourceId = targetIds[mappedLevel]
                if (resourceId != 0) {
                    val drawable = resources.getDrawable(resourceId, context.theme)
                        ?.constantState?.newDrawable(resources)?.mutate()
                    drawable?.setBounds(0, 0, boundsSize, boundsSize)
                    return drawable
                }
            }
        } catch (e: Resources.NotFoundException) {
        } catch (e: Exception) {
        }

        return null
    }

    private fun mapToLevelListValue(level: Int, numberOfLevels: Int): Int {
        return when (numberOfLevels) {
            5 -> level
            6 -> level + 10
            4 -> level
            else -> level
        }
    }

    fun hasSignalIconForLevel(level: Int, numberOfLevels: Int): Boolean {
        if (!hasOverlayIcons()) {
            return false
        }

        return try {
            loadSignalIcon(level, numberOfLevels) != null
        } catch (e: Exception) {
            false
        }
    }

    fun reload() {
        useOverlayIcons = false
        useLevelList = false
        overlayResourceIds4Bar = null
        overlayResourceIds5Bar = null
        numberOfLevels = 0
        contentBoundsCache.clear()
        determineIconSize()
        val overlayPkg = resolveActiveOverlayPackage()
        activeOverlayPackage = overlayPkg
        dotShapeStyle = classifyDotShapeStyle(overlayPkg)
        loadUserPreference(overlayPkg)
        if (userPreferenceEnabled) {
            detectOverlayIcons()
        }
        _hasOverlaysFlow.value = hasOverlayIcons()
        _reloadVersion.value += 1
    }

    fun addReloadCallback(callback: () -> Unit) {
        reloadCallbacks.add(callback)
    }

    fun removeReloadCallback(callback: () -> Unit) {
        reloadCallbacks.remove(callback)
    }

    private fun notifyReloadCallbacks() {
        reloadCallbacks.forEach { it.invoke() }
    }

    fun destroy() {
        try {
            contentResolver.unregisterContentObserver(settingsObserver)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to unregister settings observer", e)
        }

        try {
            context.unregisterReceiver(broadcastReceiver)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to unregister broadcast receiver", e)
        }

        reloadCallbacks.clear()
    }

    companion object {
        private const val TAG = "SignalIconLoader"
        private const val CATEGORY_SIGNAL_ICON = "android.theme.customization.signal_icon"
        private const val CATEGORY_ICON_PACK_ANDROID = "android.theme.customization.icon_pack.android"
        private const val SETTING_UNSET = -1
        private const val BOUNDS_PROBE_SIZE_PX = 48
        private val FULL_BOUNDS = RectF(0f, 0f, 1f, 1f)

        const val ACTION_RELOAD_MOBILE_ICONS = "com.android.systemui.RELOAD_MOBILE_ICONS"
        const val SETTING_KEY = "signal_icon_use_overlays"
        const val DEFAULT_USE_OVERLAYS = false

        @Volatile private var shared: SignalIconLoader? = null
        @JvmStatic
        fun getInstance(context: Context): SignalIconLoader =
            shared ?: synchronized(this) {
                shared ?: SignalIconLoader(context.applicationContext ?: context).also { shared = it }
            }

        fun hasOverlayIcons(context: Context): Boolean {
            return getInstance(context).hasOverlayIcons()
        }

        fun sendReloadBroadcast(context: Context) {
            val intent = Intent(ACTION_RELOAD_MOBILE_ICONS).apply {
                setPackage("com.android.systemui")
            }
            context.sendBroadcast(intent)
        }

        fun setOverlaysEnabled(context: Context, enabled: Boolean) {
            Settings.System.putInt(
                context.contentResolver,
                SETTING_KEY,
                if (enabled) 1 else 0
            )
        }
    }
}
