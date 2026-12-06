package com.android.systemui.media.controls.domain.pipeline

import com.android.systemui.CoreStartable
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.media.remedia.shared.flag.MediaControlsInComposeFlag
import javax.inject.Inject

@SysUISingleton
class LegacyMediaDataFilterBridge
@Inject
constructor(
    private val mediaDataManager: MediaDataManager,
    private val mediaDataFilter: MediaDataFilterImpl,
) : CoreStartable {
    override fun start() {
        if (MediaControlsInComposeFlag.isEnabled) return
        mediaDataManager.addListener(mediaDataFilter)
    }
}
