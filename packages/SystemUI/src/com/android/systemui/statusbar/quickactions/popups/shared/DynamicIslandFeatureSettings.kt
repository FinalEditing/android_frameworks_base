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

package com.android.systemui.statusbar.quickactions.popups.shared

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Snapshot of all Dynamic Island customization & Split Secondary Circle preferences.
 */
data class DynamicIslandConfig(
    val splitCircle: Boolean = true,
    val circleSide: Int = DynamicIslandFeatureSettings.CIRCLE_SIDE_AUTO,
    val circleAlignment: Int = DynamicIslandFeatureSettings.ALIGNMENT_KEEP_MAIN_ON_CAMERA,
    val circleSizeScale: Float = 1.0f,
    val circleGapDp: Int = DynamicIslandFeatureSettings.CIRCLE_GAP_DEFAULT_DP,
    val circleCornerPercent: Int = DynamicIslandFeatureSettings.CIRCLE_CORNER_DEFAULT_PCT,
    val circleContentMode: Int = DynamicIslandFeatureSettings.CIRCLE_CONTENT_AUTO,
    val circleWaveformStyle: Int = DynamicIslandFeatureSettings.WAVEFORM_SYMMETRIC,
    val circleProgressRing: Boolean = true,
    val circleShowBadge: Boolean = true,
    val circleAnimationStyle: Int = DynamicIslandFeatureSettings.ANIM_ELASTIC_DETACH,
    val circleBgMode: Int = DynamicIslandFeatureSettings.BG_MODE_SOLID_BLACK,
    val circleBgColor: Int = DynamicIslandFeatureSettings.DEFAULT_CIRCLE_BG_COLOR,
    val circleBorderMode: Int = DynamicIslandFeatureSettings.CIRCLE_BORDER_FOLLOW_MAIN,
    val circleBorderColor: Int = DynamicIslandFeatureSettings.DEFAULT_CIRCLE_BORDER_COLOR,
    val circleBorderWidthDp: Float = DynamicIslandFeatureSettings.BORDER_WIDTH_DEFAULT_DP,
    val circleTapAction: Int = DynamicIslandFeatureSettings.CIRCLE_ACTION_OPEN_POPUP,
    val circleLongPressAction: Int = DynamicIslandFeatureSettings.CIRCLE_LONG_PRESS_SWAP,
    val circleSwipeAction: Int = DynamicIslandFeatureSettings.CIRCLE_SWIPE_CYCLE_OR_SWAP,
    val circlePriorityRule: Int = DynamicIslandFeatureSettings.PRIORITY_NEWEST_IN_MAIN,
    val mainCornerPercent: Int = DynamicIslandFeatureSettings.MAIN_CORNER_DEFAULT_PCT,
    val mainBorderMode: Int = DynamicIslandFeatureSettings.MAIN_BORDER_DEFAULT,
    val mainBorderColor: Int = DynamicIslandFeatureSettings.DEFAULT_MAIN_BORDER_COLOR,
    val mainBorderWidthDp: Float = DynamicIslandFeatureSettings.BORDER_WIDTH_DEFAULT_DP,
    val swipeHide: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val autoCollapseSec: Int = 0,
    val chargingPeek: Boolean = true,
    val hideOverlapIcons: Boolean = true,
)

object DynamicIslandFeatureSettings {
    const val MEDIA_CONTROLS = "status_bar_dynamic_island_media_controls"
    const val SCREEN_RECORDING = "status_bar_dynamic_island_screen_recording"
    const val ALARMS = "status_bar_dynamic_island_alarms"
    const val CHARGING = "status_bar_dynamic_island_charging"
    const val BLUETOOTH = "status_bar_dynamic_island_bluetooth"
    const val HOTSPOT = "status_bar_dynamic_island_hotspot"
    const val VPN = "status_bar_dynamic_island_vpn"
    const val CALLS = "status_bar_dynamic_island_calls"
    const val FLASHLIGHT = "status_bar_dynamic_island_flashlight"
    const val STOPWATCH = "status_bar_dynamic_island_stopwatch"
    const val LIVE_UPDATES = "status_bar_dynamic_island_live_updates"
    const val LIVE_SCORES = "status_bar_dynamic_island_live_scores"
    const val SHOW_LYRICS = "status_bar_dynamic_island_lyrics"
    const val WIDTH_SCALE = "status_bar_dynamic_island_width_scale"
    const val HEIGHT_SCALE = "status_bar_dynamic_island_height_scale"
    const val POPUP_COLOR_MODE = "status_bar_dynamic_island_popup_color_mode"
    const val OFFSET_X_DP10 = "status_bar_dynamic_island_offset_x_dp10"
    const val OFFSET_Y_DP10 = "status_bar_dynamic_island_offset_y_dp10"
    const val LANDSCAPE_TOP = "status_bar_dynamic_island_landscape_top"
    const val COLOROS_STYLE = "status_bar_dynamic_island_coloros_style"

    // Split Secondary Bubble ("الدائرة الجانبية") settings keys
    const val SPLIT_CIRCLE = "status_bar_dynamic_island_split_circle"
    const val CIRCLE_SIDE = "status_bar_dynamic_island_circle_side"
    const val CIRCLE_ALIGNMENT = "status_bar_dynamic_island_circle_alignment"
    const val CIRCLE_SIZE_SCALE = "status_bar_dynamic_island_circle_size_scale"
    const val CIRCLE_GAP_DP = "status_bar_dynamic_island_circle_gap_dp"
    const val CIRCLE_CORNER_RADIUS = "status_bar_dynamic_island_circle_corner_radius"
    const val CIRCLE_CONTENT_MODE = "status_bar_dynamic_island_circle_content_mode"
    const val CIRCLE_WAVEFORM_STYLE = "status_bar_dynamic_island_circle_waveform_style"
    const val CIRCLE_PROGRESS_RING = "status_bar_dynamic_island_circle_progress_ring"
    const val CIRCLE_SHOW_BADGE = "status_bar_dynamic_island_circle_show_badge"
    const val CIRCLE_ANIMATION_STYLE = "status_bar_dynamic_island_circle_animation_style"
    const val CIRCLE_BG_MODE = "status_bar_dynamic_island_circle_bg_mode"
    const val CIRCLE_BG_COLOR = "status_bar_dynamic_island_circle_bg_color"
    const val CIRCLE_BORDER_MODE = "status_bar_dynamic_island_circle_border_mode"
    const val CIRCLE_BORDER_COLOR = "status_bar_dynamic_island_circle_border_color"
    const val CIRCLE_BORDER_WIDTH_DP10 = "status_bar_dynamic_island_circle_border_width_dp10"
    const val CIRCLE_TAP_ACTION = "status_bar_dynamic_island_circle_tap_action"
    const val CIRCLE_LONG_PRESS_ACTION = "status_bar_dynamic_island_circle_long_press_action"
    const val CIRCLE_SWIPE_ACTION = "status_bar_dynamic_island_circle_swipe_action"
    const val CIRCLE_PRIORITY_RULE = "status_bar_dynamic_island_circle_priority_rule"

    // Comprehensive Main Island & Behavior settings keys
    const val MAIN_CORNER_RADIUS = "status_bar_dynamic_island_corner_radius"
    const val MAIN_BORDER_MODE = "status_bar_dynamic_island_border_mode"
    const val MAIN_BORDER_COLOR = "status_bar_dynamic_island_border_color"
    const val MAIN_BORDER_WIDTH_DP10 = "status_bar_dynamic_island_border_width_dp10"
    const val SWIPE_HIDE = "status_bar_dynamic_island_swipe_hide"
    const val HAPTICS_ENABLED = "status_bar_dynamic_island_haptics"
    const val AUTO_COLLAPSE_SEC = "status_bar_dynamic_island_auto_collapse_sec"
    const val CHARGING_PEEK = "status_bar_dynamic_island_charging_peek"
    const val HIDE_OVERLAP_ICONS = "status_bar_dynamic_island_hide_overlap_icons"

    private const val OFFSET_DP10_LIMIT = 200

    const val SCALE_MIN = 0.7f
    const val SCALE_MAX = 1.4f
    private const val SCALE_PERCENT_DEFAULT = 100

    const val POPUP_COLOR_MODE_DEFAULT = 0
    const val POPUP_COLOR_MODE_BLUR = 1
    const val POPUP_COLOR_MODE_SOLID_BLACK = 2

    // Circle placement & camera alignment
    const val CIRCLE_SIDE_AUTO = 0
    const val CIRCLE_SIDE_LEFT = 1
    const val CIRCLE_SIDE_RIGHT = 2
    const val ALIGNMENT_KEEP_MAIN_ON_CAMERA = 0
    const val ALIGNMENT_CENTER_PAIR = 1

    // Circle geometry bounds
    const val CIRCLE_GAP_MIN_DP = 2
    const val CIRCLE_GAP_MAX_DP = 20
    const val CIRCLE_GAP_DEFAULT_DP = 6
    const val CIRCLE_CORNER_MIN_PCT = 15
    const val CIRCLE_CORNER_MAX_PCT = 50
    const val CIRCLE_CORNER_DEFAULT_PCT = 50
    const val MAIN_CORNER_MIN_PCT = 20
    const val MAIN_CORNER_MAX_PCT = 50
    const val MAIN_CORNER_DEFAULT_PCT = 50

    // Circle content & waveform styles
    const val CIRCLE_CONTENT_AUTO = 0
    const val CIRCLE_CONTENT_ICON_ONLY = 1
    const val CIRCLE_CONTENT_ARTWORK_PRIORITY = 2
    const val CIRCLE_CONTENT_PROGRESS_ICON = 3

    const val WAVEFORM_CLASSIC_BARS = 0
    const val WAVEFORM_SYMMETRIC = 1
    const val WAVEFORM_ARTWORK_OVERLAY = 2

    // Circle entry animations
    const val ANIM_ELASTIC_DETACH = 0
    const val ANIM_SCALE_POP = 1
    const val ANIM_SLIDE_FADE = 2

    // Circle & main surface/border modes
    const val BG_MODE_SOLID_BLACK = 0
    const val BG_MODE_EVENT_TINTED = 1
    const val BG_MODE_CUSTOM = 2

    const val CIRCLE_BORDER_FOLLOW_MAIN = 0
    const val CIRCLE_BORDER_EVENT_ACCENT = 1
    const val CIRCLE_BORDER_NONE = 2
    const val CIRCLE_BORDER_CUSTOM = 3

    const val MAIN_BORDER_DEFAULT = 0
    const val MAIN_BORDER_EVENT_ACCENT = 1
    const val MAIN_BORDER_NONE = 2
    const val MAIN_BORDER_CUSTOM = 3

    const val BORDER_WIDTH_MIN_DP10 = 5
    const val BORDER_WIDTH_MAX_DP10 = 30
    const val BORDER_WIDTH_DEFAULT_DP10 = 10
    const val BORDER_WIDTH_DEFAULT_DP = 1.0f

    const val DEFAULT_CIRCLE_BG_COLOR = 0xFF000000.toInt()
    const val DEFAULT_CIRCLE_BORDER_COLOR = 0xFF8E8E93.toInt()
    const val DEFAULT_MAIN_BORDER_COLOR = 0xFF8E8E93.toInt()

    // Circle interaction actions
    const val CIRCLE_ACTION_OPEN_POPUP = 0
    const val CIRCLE_ACTION_CYCLE_NEXT = 1
    const val CIRCLE_ACTION_SWAP_MAIN = 2

    const val CIRCLE_LONG_PRESS_SWAP = 0
    const val CIRCLE_LONG_PRESS_OPEN_POPUP = 1
    const val CIRCLE_LONG_PRESS_OPEN_APP = 2
    const val CIRCLE_LONG_PRESS_DISMISS = 3

    const val CIRCLE_SWIPE_CYCLE_OR_SWAP = 0
    const val CIRCLE_SWIPE_CYCLE_ONLY = 1
    const val CIRCLE_SWIPE_SWAP = 2
    const val CIRCLE_SWIPE_DISMISS = 3

    // Multi-event assignment rules
    const val PRIORITY_NEWEST_IN_MAIN = 0
    const val PRIORITY_KEEP_MAIN_NEWEST_IN_CIRCLE = 1
    const val PRIORITY_CALL_AND_RECORDING_FIRST = 2

    private val CONFIG_KEYS =
        listOf(
            SPLIT_CIRCLE,
            CIRCLE_SIDE,
            CIRCLE_ALIGNMENT,
            CIRCLE_SIZE_SCALE,
            CIRCLE_GAP_DP,
            CIRCLE_CORNER_RADIUS,
            CIRCLE_CONTENT_MODE,
            CIRCLE_WAVEFORM_STYLE,
            CIRCLE_PROGRESS_RING,
            CIRCLE_SHOW_BADGE,
            CIRCLE_ANIMATION_STYLE,
            CIRCLE_BG_MODE,
            CIRCLE_BG_COLOR,
            CIRCLE_BORDER_MODE,
            CIRCLE_BORDER_COLOR,
            CIRCLE_BORDER_WIDTH_DP10,
            CIRCLE_TAP_ACTION,
            CIRCLE_LONG_PRESS_ACTION,
            CIRCLE_SWIPE_ACTION,
            CIRCLE_PRIORITY_RULE,
            MAIN_CORNER_RADIUS,
            MAIN_BORDER_MODE,
            MAIN_BORDER_COLOR,
            MAIN_BORDER_WIDTH_DP10,
            SWIPE_HIDE,
            HAPTICS_ENABLED,
            AUTO_COLLAPSE_SEC,
            CHARGING_PEEK,
            HIDE_OVERLAP_ICONS,
        )

    private inline fun <T> observeSetting(
        context: Context,
        uris: List<Uri>,
        crossinline reader: ContentResolver.() -> T,
    ): Flow<T> =
        callbackFlow {
                val observer =
                    object : ContentObserver(Handler(Looper.getMainLooper())) {
                        override fun onChange(selfChange: Boolean) {
                            trySend(context.contentResolver.reader())
                        }
                    }
                uris.forEach { uri ->
                    context.contentResolver.registerContentObserver(
                        uri,
                        false,
                        observer,
                        UserHandle.USER_ALL,
                    )
                }
                trySend(context.contentResolver.reader())
                awaitClose { context.contentResolver.unregisterContentObserver(observer) }
            }
            .distinctUntilChanged()

    private fun ContentResolver.readIntSetting(key: String, defaultValue: Int): Int =
        Settings.System.getIntForUser(this, key, defaultValue, UserHandle.USER_CURRENT)

    fun ContentResolver.readDynamicIslandPopupColorMode(): Int =
        readIntSetting(POPUP_COLOR_MODE, POPUP_COLOR_MODE_DEFAULT)

    fun observeDynamicIslandPopupColorMode(context: Context): Flow<Int> =
        observeSetting(context, listOf(Settings.System.getUriFor(POPUP_COLOR_MODE))) {
            readDynamicIslandPopupColorMode()
        }

    fun ContentResolver.readDynamicIslandFeatureEnabled(
        key: String,
        defaultValue: Boolean = true,
    ): Boolean = readIntSetting(key, if (defaultValue) 1 else 0) != 0

    /** Island offset in px; stored as 0.1dp units (same convention as cutout progress offsets). */
    fun ContentResolver.readDynamicIslandOffsetPx(key: String, density: Float): Float {
        val dp10 = readIntSetting(key, 0).coerceIn(-OFFSET_DP10_LIMIT, OFFSET_DP10_LIMIT)
        return dp10 / 10f * density
    }

    fun ContentResolver.readDynamicIslandScale(key: String): Float {
        val percent = readIntSetting(key, SCALE_PERCENT_DEFAULT)
        return (percent / 100f).coerceIn(SCALE_MIN, SCALE_MAX)
    }

    /** Whether the island uses the ColorOS look; off unless the user turns it on. */
    fun ContentResolver.readDynamicIslandColorOSStyle(): Boolean =
        readDynamicIslandFeatureEnabled(COLOROS_STYLE, defaultValue = false)

    fun observeDynamicIslandColorOSStyle(context: Context): Flow<Boolean> =
        observeDynamicIslandFeatureEnabled(context, COLOROS_STYLE, defaultValue = false)

    fun observeDynamicIslandFeatureEnabled(
        context: Context,
        key: String,
        defaultValue: Boolean = true,
    ): Flow<Boolean> =
        observeSetting(context, listOf(Settings.System.getUriFor(key))) {
            readDynamicIslandFeatureEnabled(key, defaultValue)
        }

    fun observeDynamicIslandScale(context: Context, key: String): Flow<Float> =
        observeSetting(context, listOf(Settings.System.getUriFor(key))) {
            readDynamicIslandScale(key)
        }

    fun ContentResolver.readDynamicIslandConfig(): DynamicIslandConfig =
        DynamicIslandConfig(
            splitCircle = readDynamicIslandFeatureEnabled(SPLIT_CIRCLE, defaultValue = true),
            circleSide = readIntSetting(CIRCLE_SIDE, CIRCLE_SIDE_AUTO).coerceIn(0, 2),
            circleAlignment =
                readIntSetting(CIRCLE_ALIGNMENT, ALIGNMENT_KEEP_MAIN_ON_CAMERA).coerceIn(0, 1),
            circleSizeScale = readDynamicIslandScale(CIRCLE_SIZE_SCALE),
            circleGapDp =
                readIntSetting(CIRCLE_GAP_DP, CIRCLE_GAP_DEFAULT_DP)
                    .coerceIn(CIRCLE_GAP_MIN_DP, CIRCLE_GAP_MAX_DP),
            circleCornerPercent =
                readIntSetting(CIRCLE_CORNER_RADIUS, CIRCLE_CORNER_DEFAULT_PCT)
                    .coerceIn(CIRCLE_CORNER_MIN_PCT, CIRCLE_CORNER_MAX_PCT),
            circleContentMode =
                readIntSetting(CIRCLE_CONTENT_MODE, CIRCLE_CONTENT_AUTO).coerceIn(0, 3),
            circleWaveformStyle =
                readIntSetting(CIRCLE_WAVEFORM_STYLE, WAVEFORM_SYMMETRIC).coerceIn(0, 2),
            circleProgressRing =
                readDynamicIslandFeatureEnabled(CIRCLE_PROGRESS_RING, defaultValue = true),
            circleShowBadge =
                readDynamicIslandFeatureEnabled(CIRCLE_SHOW_BADGE, defaultValue = true),
            circleAnimationStyle =
                readIntSetting(CIRCLE_ANIMATION_STYLE, ANIM_ELASTIC_DETACH).coerceIn(0, 2),
            circleBgMode = readIntSetting(CIRCLE_BG_MODE, BG_MODE_SOLID_BLACK).coerceIn(0, 2),
            circleBgColor = readIntSetting(CIRCLE_BG_COLOR, DEFAULT_CIRCLE_BG_COLOR),
            circleBorderMode =
                readIntSetting(CIRCLE_BORDER_MODE, CIRCLE_BORDER_FOLLOW_MAIN).coerceIn(0, 3),
            circleBorderColor = readIntSetting(CIRCLE_BORDER_COLOR, DEFAULT_CIRCLE_BORDER_COLOR),
            circleBorderWidthDp =
                readIntSetting(CIRCLE_BORDER_WIDTH_DP10, BORDER_WIDTH_DEFAULT_DP10)
                    .coerceIn(BORDER_WIDTH_MIN_DP10, BORDER_WIDTH_MAX_DP10) / 10f,
            circleTapAction =
                readIntSetting(CIRCLE_TAP_ACTION, CIRCLE_ACTION_OPEN_POPUP).coerceIn(0, 2),
            circleLongPressAction =
                readIntSetting(CIRCLE_LONG_PRESS_ACTION, CIRCLE_LONG_PRESS_SWAP).coerceIn(0, 3),
            circleSwipeAction =
                readIntSetting(CIRCLE_SWIPE_ACTION, CIRCLE_SWIPE_CYCLE_OR_SWAP).coerceIn(0, 3),
            circlePriorityRule =
                readIntSetting(CIRCLE_PRIORITY_RULE, PRIORITY_NEWEST_IN_MAIN).coerceIn(0, 2),
            mainCornerPercent =
                readIntSetting(MAIN_CORNER_RADIUS, MAIN_CORNER_DEFAULT_PCT)
                    .coerceIn(MAIN_CORNER_MIN_PCT, MAIN_CORNER_MAX_PCT),
            mainBorderMode = readIntSetting(MAIN_BORDER_MODE, MAIN_BORDER_DEFAULT).coerceIn(0, 3),
            mainBorderColor = readIntSetting(MAIN_BORDER_COLOR, DEFAULT_MAIN_BORDER_COLOR),
            mainBorderWidthDp =
                readIntSetting(MAIN_BORDER_WIDTH_DP10, BORDER_WIDTH_DEFAULT_DP10)
                    .coerceIn(0, BORDER_WIDTH_MAX_DP10) / 10f,
            swipeHide = readDynamicIslandFeatureEnabled(SWIPE_HIDE, defaultValue = true),
            hapticsEnabled = readDynamicIslandFeatureEnabled(HAPTICS_ENABLED, defaultValue = true),
            autoCollapseSec = readIntSetting(AUTO_COLLAPSE_SEC, 0).coerceIn(0, 60),
            chargingPeek = readDynamicIslandFeatureEnabled(CHARGING_PEEK, defaultValue = true),
            hideOverlapIcons =
                readDynamicIslandFeatureEnabled(HIDE_OVERLAP_ICONS, defaultValue = true),
        )

    fun observeDynamicIslandConfig(context: Context): Flow<DynamicIslandConfig> =
        observeSetting(context, CONFIG_KEYS.map(Settings.System::getUriFor)) {
            readDynamicIslandConfig()
        }
}
