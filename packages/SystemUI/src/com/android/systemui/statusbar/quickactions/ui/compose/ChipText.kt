package com.android.systemui.statusbar.quickactions.ui.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.android.systemui.statusbar.quickactions.shared.model.QuickActionChipModel
import com.android.systemui.statusbar.quickactions.shared.model.chipText

@Composable
internal fun rememberChipText(model: QuickActionChipModel.PopupChip): String? {
    val start = model.callStartTimeMs ?: return model.chipText
    return rememberCallDurationText(start)
}

@Composable
internal fun rememberCallDurationText(start: Long): String {
    val base = remember(start) {
        android.os.SystemClock.elapsedRealtime() -
            (System.currentTimeMillis() - start).coerceAtLeast(0L)
    }
    return rememberElapsedDurationText(base)
}
