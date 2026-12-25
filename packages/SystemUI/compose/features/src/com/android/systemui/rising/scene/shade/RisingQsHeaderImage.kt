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

import android.content.res.Configuration
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.graphics.drawable.TransitionDrawable
import android.widget.ImageView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.ElementKey
import com.android.compose.animation.scene.LowestZIndexContentPicker
import com.android.compose.animation.scene.MovableElementKey
import com.android.compose.animation.scene.util.ImmutableArraySet.Companion.immutableArraySetOf
import com.android.compose.lifecycle.DisposableEffectWithLifecycle
import com.android.systemui.scene.shared.model.Scenes

/** The QS header image, shared by the collapsed shade and the Quick Settings below it. */
val QsHeaderImageElement =
    MovableElementKey(
        "QsHeaderImage",
        // Below the header and the tiles of both scenes.
        LowestZIndexContentPicker(
            contents = immutableArraySetOf(Scenes.Shade, Scenes.QuickSettings)
        ),
    )

val NotificationsShadeHeaderImageElement = ElementKey("NotificationsShadeHeaderImage")
val QuickSettingsShadeHeaderImageElement = ElementKey("QuickSettingsShadeHeaderImage")

/**
 * The RisingOS QS header image, drawn at the top of the shade and of the Quick Settings scene,
 * behind the header.
 * The image fades out at its bottom edge (a little more than half of its height, as in the legacy
 * shade) and the shadow setting dims it. Like before, it is not shown in landscape.
 */
@Composable
fun ContentScope.RisingQsHeaderImageLayer(
    interactor: RisingQsHeaderImageInteractor,
    modifier: Modifier = Modifier,
) {
    val config by interactor.config.collectAsStateWithLifecycle()
    if (!config.isEnabled) return
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) return

    MovableElement(QsHeaderImageElement, modifier) {
        content { QsHeaderImageContent(interactor, config) }
    }
}

/** [QsHeaderImageLayer] for the panels of Dual Shade, which have an image each. */
@Composable
fun ContentScope.QsHeaderImagePanelLayer(
    interactor: QsHeaderImageInteractor,
    elementKey: ElementKey,
    modifier: Modifier = Modifier,
) {
    val config by interactor.config.collectAsStateWithLifecycle()
    if (!config.isEnabled) return
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) return

    // Unbounded, the panel must uncover the image while it grows and not resize it.
    Box(modifier.wrapContentHeight(Alignment.Top, unbounded = true).element(elementKey)) {
        QsHeaderImageContent(interactor, config)
    }
}

@Composable
private fun QsHeaderImageContent(
    interactor: RisingQsHeaderImageInteractor,
    config: RisingQsHeaderImageConfig,
) {
    val image by interactor.image.collectAsStateWithLifecycle()
    if (image.drawable == null) return

    // The panels of Dual Shade stay composed while they are hidden.
    val imageView = remember { arrayOfNulls<ImageView>(1) }
    DisposableEffectWithLifecycle(image.drawable) {
        imageView[0]?.startHeaderAnimation()
        onDispose { imageView[0]?.stopHeaderAnimation() }
    }

    val fadeFraction = 0.555f
    AndroidView(
        factory = { context ->
            ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                clipToOutline = true
                imageView[0] = this
            }
        },
        update = { view -> view.showHeaderImage(image) },
        onRelease = { view -> view.stopHeaderAnimation() },
        modifier =
            Modifier.fillMaxWidth()
                .height(config.heightDp.dp)
                .graphicsLayer {
                    alpha = (255 - config.shadow) / 255f
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    val fadeStart = size.height * (1f - fadeFraction)
                    drawRect(
                        brush =
                            Brush.verticalGradient(
                                0f to Color.Black,
                                (fadeStart / size.height) to Color.Black,
                                1f to Color.Transparent,
                            ),
                        blendMode = BlendMode.DstIn,
                    )
                },
    )
}

private fun ImageView.showHeaderImage(image: RisingQsHeaderImage) {
    val next: Drawable = image.drawable ?: return
    var current = drawable
    if (current is TransitionDrawable && current.numberOfLayers > 0) {
        current = current.getDrawable(current.numberOfLayers - 1)
    }
    if (current === next) return
    stopHeaderAnimation()
    if (next !is Animatable && current != null && !image.force && current !is Animatable) {
        val transition = TransitionDrawable(arrayOf(current, next))
        transition.isCrossFadeEnabled = true
        setImageDrawable(transition)
        transition.startTransition(1000)
    } else {
        setImageDrawable(next)
    }
}

private fun ImageView.startHeaderAnimation() {
    val current = drawable ?: return
    current.setVisible(true, true)
    if (current is Animatable && !current.isRunning) current.start()
}

private fun ImageView.stopHeaderAnimation() {
    val current = drawable ?: return
    if (current is Animatable && current.isRunning) current.stop()
    current.setVisible(false, false)
}
