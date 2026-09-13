package com.android.systemui.axdynamicbar.data.source

import com.android.keyguard.KeyguardUpdateMonitor
import com.android.systemui.dagger.SysUISingleton
import javax.inject.Inject

@SysUISingleton
class BiometricIslandManager @Inject constructor(keyguardUpdateMonitor: KeyguardUpdateMonitor) :
    com.android.systemui.islandevents.data.source.BiometricIslandManager(keyguardUpdateMonitor)
