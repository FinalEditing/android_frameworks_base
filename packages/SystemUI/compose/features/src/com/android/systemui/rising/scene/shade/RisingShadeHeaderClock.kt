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

package com.android.systemui.rising.scene.shade

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.android.systemui.statusbar.policy.CustomClockViewStub

/**
 * The RisingOS Quick Settings header clock (chip, OOS, analog or simple) for the scene container
 * shade header. [CustomClockViewStub] inflates the selected style and follows the clock settings by
 * itself, the same view the legacy combined_qs_header uses.
 */
@Composable
fun RisingShadeHeaderClock(modifier: Modifier = Modifier) {
    AndroidView(factory = { context -> CustomClockViewStub(context) }, modifier = modifier)
}
