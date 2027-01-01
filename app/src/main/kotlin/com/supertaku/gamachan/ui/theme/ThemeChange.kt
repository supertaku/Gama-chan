package com.supertaku.gamachan.ui.theme

import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import kotlin.coroutines.resume
import kotlin.math.hypot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Most of the screen turns in the first part. The corner that is left takes the rest, so that it is seen. */
internal const val TURN_FAST = 340
internal const val TURN_ALL = 1_000
internal const val TURNED_FAST = 0.74f

private val AwayEasing = CubicBezierEasing(0.4f, 0f, 0.7f, 0.75f)
private val LastEasing = CubicBezierEasing(0.12f, 0.42f, 0.35f, 1f)

/**
 * What is on screen now, copied by Android, or null when it cannot be. Drawing the screen a second time for it, with
 * Gama-chan moving in it, closed the app on a phone.
 */
private suspend fun Window.picture(): ImageBitmap? {
    val picture = createBitmap(decorView.width, decorView.height)
    return suspendCancellableCoroutine { waiting ->
        PixelCopy.request(this, picture, { result ->
            if (waiting.isActive) waiting.resume(if (result == PixelCopy.SUCCESS) picture.asImageBitmap() else null)
        }, Handler(Looper.getMainLooper()))
    }
}

/**
 * Turns the app between light and dark. The new look spreads as a circle from the upper right corner over a
 * picture of the old one: fast over most of the screen, then slowly into the last corner.
 */
@Composable
fun ThemeChange(dark: Boolean, content: @Composable (dark: Boolean) -> Unit) {
    val motion = motionIsOn()
    var shown by remember { mutableStateOf(dark) }
    var before by remember { mutableStateOf<ImageBitmap?>(null) }
    val spread = remember { Animatable(0f) }
    val window = LocalActivity.current?.window

    LaunchedEffect(dark) {
        if (dark == shown) return@LaunchedEffect
        val picture = if (!motion) {
            null
        } else {
            try {
                withTimeoutOrNull(400) { window?.picture() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Without a picture the look changes at once.
                null
            }
        }
        spread.snapTo(0f)
        before = picture
        shown = dark
        if (picture != null) {
            // The new look is laid out under the picture first, so that the circle does not stutter.
            repeat(2) { withFrameNanos {} }
            spread.animateTo(
                1f,
                keyframes {
                    durationMillis = TURN_ALL
                    0f at 0 using AwayEasing
                    TURNED_FAST at TURN_FAST using LastEasing
                },
            )
            before = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        content(shown)
        before?.let { picture ->
            Box(
                Modifier
                    .fillMaxSize()
                    .testTag("theme_change")
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawBehind {
                        drawImage(picture)
                        val from = Offset(size.width * 0.86f, size.height * 0.07f)
                        val soft = 56.dp.toPx()
                        val radius = (hypot(from.x, size.height - from.y) + soft) * spread.value
                        if (radius > 0f) {
                            drawCircle(
                                Brush.radialGradient(
                                    0f to Color.Black,
                                    ((radius - soft) / radius).coerceIn(0f, 0.999f) to Color.Black,
                                    1f to Color.Transparent,
                                    center = from,
                                    radius = radius,
                                ),
                                radius,
                                from,
                                blendMode = BlendMode.DstOut,
                            )
                        }
                    },
            )
        }
    }
}
