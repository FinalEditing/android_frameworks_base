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
import android.graphics.Rect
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
import kotlin.math.min
import kotlin.math.roundToInt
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
    @Volatile private var overlayResources: Resources? = null
    @Volatile var dotShapeStyle: DotShapeStyle = DotShapeStyle.PILL
        private set
    @Volatile var useStackedThemedOverlays: Boolean = false
        private set

    private val contentResolver: ContentResolver = context.contentResolver
    private val reloadCallbacks = CopyOnWriteArrayList<() -> Unit>()
    private val contentBoundsCache = ConcurrentHashMap<Int, RectF>()
    private val trimmedBitmapCache = ConcurrentHashMap<Long, Bitmap>()
    private val cropBoundsCache = ConcurrentHashMap<Long, Rect>()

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
                addDataSchemeSpecificPart(SYSTEMUI_PACKAGE, PatternMatcher.PATTERN_LITERAL)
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
                Settings.System.getUriFor(KEY_COMBINE_THEMED_STACKED),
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
        } catch (_: Exception) {
        }

        iconSize = (24 * resources.displayMetrics.density).toInt()
    }

    private fun resolveActiveOverlayPackage(): String? {
        return try {
            val overlayManager = IOverlayManager.Stub.asInterface(
                ServiceManager.getService(Context.OVERLAY_SERVICE)
            ) ?: return null

            val androidInfos =
                overlayManager.getOverlayInfosForTarget("android", UserHandle.USER_SYSTEM)
            if (androidInfos != null) {
                val signalOverlay = androidInfos.firstOrNull {
                    it.isEnabled && CATEGORY_SIGNAL_ICON == it.category
                }?.packageName
                if (signalOverlay != null) {
                    return signalOverlay
                }

                val iconPackAndroidOverlay = androidInfos.firstOrNull {
                    it.isEnabled && CATEGORY_ICON_PACK_ANDROID == it.category
                }?.packageName
                if (
                    iconPackAndroidOverlay != null &&
                    packageProvidesSignalDrawables(iconPackAndroidOverlay)
                ) {
                    return iconPackAndroidOverlay
                }
            }

            val sysuiInfos =
                overlayManager.getOverlayInfosForTarget(SYSTEMUI_PACKAGE, UserHandle.USER_SYSTEM)
            val iconPackSysuiOverlay = sysuiInfos?.firstOrNull {
                it.isEnabled && CATEGORY_ICON_PACK_SYSTEMUI == it.category
            }?.packageName
            if (
                iconPackSysuiOverlay != null &&
                packageProvidesSignalDrawables(iconPackSysuiOverlay)
            ) {
                return iconPackSysuiOverlay
            }

            null
        } catch (_: Exception) {
            null
        }
    }

    private fun packageProvidesSignalDrawables(pkg: String): Boolean {
        return try {
            val res = context.packageManager.getResourcesForApplication(pkg)
            res.getIdentifier("ic_signal_cellular_0_4_bar", "drawable", pkg) != 0 ||
                res.getIdentifier("ic_signal_cellular_0_5_bar", "drawable", pkg) != 0 ||
                res.getIdentifier("ic_mobile_level_list", "drawable", pkg) != 0
        } catch (_: Exception) {
            false
        }
    }

    private fun loadUserPreference(detectedOverlayPkg: String?) {
        if (detectedOverlayPkg == null) {
            userPreferenceEnabled = false
            return
        }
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
                else -> true
            }
        } catch (_: Exception) {
            true
        }
    }

    private fun loadStackedThemedPreference(): Boolean {
        return try {
            Settings.System.getIntForUser(
                contentResolver,
                KEY_COMBINE_THEMED_STACKED,
                0,
                UserHandle.USER_CURRENT
            ) == 1
        } catch (_: Exception) {
            false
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

    private fun detectOverlayIcons(overlayPkg: String) {
        try {
            val res = context.packageManager.getResourcesForApplication(overlayPkg)
            val ids5 = tryLoadIndividualIcons(res, overlayPkg, 5)
            val ids4 = tryLoadIndividualIcons(res, overlayPkg, 4)
            overlayResourceIds5Bar = ids5
            overlayResourceIds4Bar = ids4

            if (ids5 != null || ids4 != null) {
                overlayResources = res
                useOverlayIcons = true
                useLevelList = false
                numberOfLevels = if (ids5 != null) 5 else 4
                return
            }

            val levelListId = res.getIdentifier(
                "ic_mobile_level_list",
                "drawable",
                overlayPkg
            )
            if (levelListId != 0) {
                overlayResources = res
                useOverlayIcons = true
                useLevelList = true
                numberOfLevels = 4
                return
            }

            useOverlayIcons = false
            overlayResources = null
        } catch (_: Exception) {
            useOverlayIcons = false
            overlayResources = null
        }
    }

    private fun tryLoadIndividualIcons(res: Resources, pkg: String, barCount: Int): IntArray? {
        val iconIds = IntArray(barCount + 1) { level ->
            val name = "ic_signal_cellular_${level}_${barCount}_bar"
            res.getIdentifier(name, "drawable", pkg)
        }
        return if (iconIds.all { it != 0 }) iconIds else null
    }

    fun hasOverlayIcons(): Boolean {
        return activeOverlayPackage != null && userPreferenceEnabled && useOverlayIcons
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
        val probeSize = BOUNDS_PROBE_SIZE_PX
        val bounds = resolveUnionCropBounds(numLevels, probeSize) ?: return FULL_BOUNDS
        return RectF(
            bounds.left.toFloat() / probeSize,
            bounds.top.toFloat() / probeSize,
            bounds.right.toFloat() / probeSize,
            bounds.bottom.toFloat() / probeSize,
        )
    }

    fun loadThemedSignalBitmap(
        level: Int,
        numberOfLevels: Int,
        targetHeightPx: Int,
    ): Bitmap? {
        if (!hasOverlayIcons()) {
            return null
        }

        val renderSize = maxOf(targetHeightPx * RENDER_SUPERSAMPLE_FACTOR, MIN_RENDER_SIZE_PX)
        val coercedLevels = numberOfLevels.coerceIn(2, 16)
        val coercedLevel = level.coerceIn(0, coercedLevels - 1)
        val cacheKey =
            (renderSize.toLong() shl 16) or
                ((coercedLevel and 0xFF).toLong() shl 8) or
                (coercedLevels and 0xFF).toLong()

        trimmedBitmapCache[cacheKey]?.let { cached ->
            if (!cached.isRecycled) {
                return cached
            }
        }

        val drawable = loadSignalIcon(coercedLevel, coercedLevels, renderSize) ?: return null
        val cropBounds = resolveUnionCropBounds(coercedLevels, renderSize)
        val bmp = renderDrawableToBitmap(drawable, renderSize, renderSize, cropBounds) ?: return null
        trimmedBitmapCache[cacheKey] = bmp
        return bmp
    }

    private fun resolveUnionCropBounds(numLevels: Int, renderSize: Int): Rect? {
        val coercedLevels = numLevels.coerceIn(2, 16)
        val cacheKey = (renderSize.toLong() shl 8) or (coercedLevels and 0xFF).toLong()
        cropBoundsCache[cacheKey]?.let { return it }

        val maxLevel = (coercedLevels - 1).coerceAtLeast(1)
        val maxBounds = measureOpaqueBounds(maxLevel, coercedLevels, renderSize)
        val zeroBounds = measureOpaqueBounds(0, coercedLevels, renderSize)

        val unionBounds = when {
            maxBounds != null && zeroBounds != null -> {
                Rect(maxBounds).apply { union(zeroBounds) }
            }
            maxBounds != null -> maxBounds
            else -> zeroBounds
        }

        if (unionBounds != null) {
            cropBoundsCache[cacheKey] = unionBounds
        }
        return unionBounds
    }

    private fun measureOpaqueBounds(level: Int, numberOfLevels: Int, renderSize: Int): Rect? {
        val drawable = loadSignalIcon(level, numberOfLevels, renderSize) ?: return null
        val bitmap = renderRawDrawableBitmap(drawable, renderSize, renderSize) ?: return null
        return try {
            bitmap.findOpaqueBounds()
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    private fun renderDrawableToBitmap(
        drawable: Drawable,
        width: Int,
        height: Int,
        cropBounds: Rect?,
    ): Bitmap? {
        val raw = renderRawDrawableBitmap(drawable, width, height) ?: return null
        val effectiveBounds = cropBounds ?: raw.findOpaqueBounds() ?: return raw
        val left = effectiveBounds.left.coerceIn(0, raw.width - 1)
        val top = effectiveBounds.top.coerceIn(0, raw.height - 1)
        val right = effectiveBounds.right.coerceIn(left + 1, raw.width)
        val bottom = effectiveBounds.bottom.coerceIn(top + 1, raw.height)
        if (left == 0 && top == 0 && right == raw.width && bottom == raw.height) {
            return raw
        }
        val cropped = Bitmap.createBitmap(raw, left, top, right - left, bottom - top)
        if (cropped !== raw && !raw.isRecycled) {
            raw.recycle()
        }
        return cropped
    }

    private fun renderRawDrawableBitmap(drawable: Drawable, width: Int, height: Int): Bitmap? {
        return try {
            val w = width.coerceAtLeast(1)
            val h = height.coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val intrinsicWidth = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else w
            val intrinsicHeight = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else h
            val scale = min(w.toFloat() / intrinsicWidth, h.toFloat() / intrinsicHeight)
            val scaledWidth = (intrinsicWidth * scale).roundToInt().coerceIn(1, w)
            val scaledHeight = (intrinsicHeight * scale).roundToInt().coerceIn(1, h)
            val left = (w - scaledWidth) / 2
            val top = (h - scaledHeight) / 2
            val oldBounds = Rect(drawable.bounds)
            drawable.setBounds(left, top, left + scaledWidth, top + scaledHeight)
            drawable.draw(canvas)
            drawable.setBounds(oldBounds)
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    private fun Bitmap.findOpaqueBounds(): Rect? {
        var left = width
        var top = height
        var right = -1
        var bottom = -1
        val pixels = IntArray(width)
        for (y in 0 until height) {
            getPixels(pixels, 0, width, 0, y, width, 1)
            for (x in 0 until width) {
                if ((pixels[x] ushr 24) == 0) {
                    continue
                }
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
        if (right < left || bottom < top) {
            return null
        }
        return Rect(left, top, right + 1, bottom + 1)
    }

    fun loadSignalIcon(level: Int, numberOfLevels: Int, targetSize: Int? = null): Drawable? {
        if (!hasOverlayIcons()) {
            return null
        }

        val res = overlayResources ?: return null
        val pkg = activeOverlayPackage ?: return null
        val boundsSize = targetSize ?: iconSize

        try {
            if (useLevelList) {
                val levelListId = res.getIdentifier(
                    "ic_mobile_level_list",
                    "drawable",
                    pkg
                )

                if (levelListId != 0) {
                    val drawable = res.getDrawable(levelListId, context.theme)
                        ?.constantState?.newDrawable(res)?.mutate()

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
                    val drawable = res.getDrawable(resourceId, context.theme)
                        ?.constantState?.newDrawable(res)?.mutate()
                    drawable?.setBounds(0, 0, boundsSize, boundsSize)
                    return drawable
                }
            }
        } catch (_: Resources.NotFoundException) {
        } catch (_: Exception) {
        }

        return null
    }

    private fun mapToLevelListValue(level: Int, numberOfLevels: Int): Int {
        return when (numberOfLevels) {
            5 -> level
            6 -> level + 10
            else -> level
        }
    }

    fun hasSignalIconForLevel(level: Int, numberOfLevels: Int): Boolean {
        if (!hasOverlayIcons()) {
            return false
        }

        return try {
            loadSignalIcon(level, numberOfLevels) != null
        } catch (_: Exception) {
            false
        }
    }

    fun reload() {
        useOverlayIcons = false
        useLevelList = false
        overlayResourceIds4Bar = null
        overlayResourceIds5Bar = null
        overlayResources = null
        numberOfLevels = 0
        contentBoundsCache.clear()
        trimmedBitmapCache.clear()
        cropBoundsCache.clear()
        determineIconSize()
        val overlayPkg = resolveActiveOverlayPackage()
        activeOverlayPackage = overlayPkg
        dotShapeStyle = classifyDotShapeStyle(overlayPkg)
        useStackedThemedOverlays = loadStackedThemedPreference()
        loadUserPreference(overlayPkg)
        if (overlayPkg != null && userPreferenceEnabled) {
            detectOverlayIcons(overlayPkg)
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

        trimmedBitmapCache.clear()
        cropBoundsCache.clear()
        contentBoundsCache.clear()
        reloadCallbacks.clear()
    }

    companion object {
        private const val TAG = "SignalIconLoader"
        private const val SYSTEMUI_PACKAGE = "com.android.systemui"
        private const val CATEGORY_SIGNAL_ICON = "android.theme.customization.signal_icon"
        private const val CATEGORY_ICON_PACK_ANDROID = "android.theme.customization.icon_pack.android"
        private const val CATEGORY_ICON_PACK_SYSTEMUI = "android.theme.customization.icon_pack.systemui"
        private const val SETTING_UNSET = -1
        private const val BOUNDS_PROBE_SIZE_PX = 48
        private const val RENDER_SUPERSAMPLE_FACTOR = 3
        private const val MIN_RENDER_SIZE_PX = 72
        private val FULL_BOUNDS = RectF(0f, 0f, 1f, 1f)

        const val ACTION_RELOAD_MOBILE_ICONS = "com.android.systemui.RELOAD_MOBILE_ICONS"
        const val SETTING_KEY = "signal_icon_use_overlays"
        const val KEY_COMBINE_THEMED_STACKED = "status_bar_combine_themed_stacked"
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
                setPackage(SYSTEMUI_PACKAGE)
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
