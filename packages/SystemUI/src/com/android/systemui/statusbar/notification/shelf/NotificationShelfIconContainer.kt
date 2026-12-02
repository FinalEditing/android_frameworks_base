/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.systemui.statusbar.notification.shelf

import android.content.Context
import android.util.AttributeSet
import android.view.View
import com.android.internal.annotations.VisibleForTesting
import com.android.systemui.statusbar.notification.shared.NotificationMinimalism
import com.android.systemui.statusbar.phone.NotificationIconContainer
import com.android.systemui.statusbar.StatusBarIconView
import kotlin.math.max

/** The NotificationIconContainer for the NotificationShelf. */
class NotificationShelfIconContainer
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null) :
    NotificationIconContainer(context, attrs) {

    /** Whether the notification shelf is aligned to end. */
    var alignToEnd = false

    private var shelfAlignment = ALIGN_LEFT
    private var shelfEdgeInsetPx = 0

    override fun setAlignToCenter(alignToCenter: Boolean) {
        setShelfHorizontalAlignment(if (alignToCenter) ALIGN_CENTER else ALIGN_LEFT)
    }

    fun setShelfHorizontalAlignment(alignment: Int) {
        val clamped = alignment.coerceIn(ALIGN_LEFT, ALIGN_RIGHT)
        shelfAlignment = clamped
        super.setHorizontalAlignment(clamped)
    }

    fun setShelfEdgeInset(insetPx: Int) {
        shelfEdgeInsetPx = insetPx.coerceAtLeast(0)
        super.setHorizontalEdgeInset(shelfEdgeInsetPx)
    }

    override fun isAlignToCenter(): Boolean = shelfAlignment == ALIGN_CENTER

    private fun alignedBlockLeft(): Float {
        val contentWidth = actualWidth.toFloat()
        val maxLeft = (width - contentWidth).coerceAtLeast(0f)
        return when (shelfAlignment) {
            ALIGN_CENTER -> maxLeft / 2f
            ALIGN_RIGHT -> (maxLeft - shelfEdgeInsetPx).coerceAtLeast(0f)
            else -> shelfEdgeInsetPx.toFloat().coerceAtMost(maxLeft)
        }
    }

    /**
     * @return The left boundary (not the RTL compatible start) of the area that icons can be added.
     */
    public override fun getLeftBound(): Float {
        if (!NotificationMinimalism.isEnabled) {
            return super.getLeftBound()
        }
        return (alignedBlockLeft() + actualPaddingStart).coerceAtLeast(0f)
    }

    /**
     * @return The right boundary (not the RTL compatible end) of the area that icons can be added.
     */
    @VisibleForTesting
    public override fun getRightBound(): Float {
        if (!NotificationMinimalism.isEnabled) {
            return super.getRightBound()
        }
        return (alignedBlockLeft() + actualWidth - actualPaddingEnd)
            .coerceAtMost(width.toFloat())
    }

    /**
     * For RTL, the icons' x positions should be mirrored around the middle of the shelf so that the
     * icons are also added to the shelf from right to left. This function should only be called
     * when RTL.
     */
    override fun getRtlIconTranslationX(iconState: IconState, iconView: View): Float {
        if (!NotificationMinimalism.isEnabled) {
            return super.getRtlIconTranslationX(iconState, iconView)
        }
        if (!isLayoutRtl) {
            return iconState.xTranslation
        }
        val blockLeft = alignedBlockLeft()
        val iconLeft = (blockLeft + actualPaddingStart).coerceAtLeast(0f)
        val iconRight = (blockLeft + actualWidth - actualPaddingEnd).coerceAtMost(width.toFloat())
        return (iconRight - (iconState.xTranslation - iconLeft) - iconView.width)
            .coerceAtLeast(0f)
    }

    @VisibleForTesting
    val isAlignedToRight: Boolean
        get() {
            if (!NotificationMinimalism.isEnabled) {
                return isLayoutRtl
            }
            return shelfAlignment == ALIGN_RIGHT
        }
}
