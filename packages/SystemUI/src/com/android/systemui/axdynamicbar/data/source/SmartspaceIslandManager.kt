package com.android.systemui.axdynamicbar.data.source

import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.quicklook.QuickLookClient
import javax.inject.Inject

@SysUISingleton
class SmartspaceIslandManager @Inject constructor(quickLookClient: QuickLookClient) :
    com.android.systemui.islandevents.data.source.SmartspaceIslandManager(quickLookClient)
