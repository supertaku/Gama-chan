package com.supertaku.gamachan.mascot

import android.content.res.AssetManager
import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable2
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.supertaku.gamachan.ui.theme.LocalMotion
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** How long going to sleep and waking take to fade, as notes/mascot-handover.md asks. */
private const val FADE_MILLIS = 200

/** How long a still stands in for a clip that plays once. */
private const val STILL_MILLIS = 3_000L

/** Every clip is over before this. One that never says so must not hold him up for good. */
private const val LONGEST_MILLIS = 8_000L

/**
 * Shows what [stage] says he does, and tells [onEnd] which turn is over when a clip that plays once is done.
 *
 * One clip is in memory at a time. It is read off the main thread, and stands still while it cannot be seen.
 * With animations turned off on the phone, or if the clip cannot be read, its still picture is shown; if that
 * fails too, nothing is. He stands still while [playing] is false. A screen reader is told nothing: his line says it all.
 */
@Composable
fun MascotPicture(stage: Stage, onEnd: (turn: Int) -> Unit, modifier: Modifier = Modifier, playing: Boolean = true) {
    val motion = LocalMotion.current
    val assets = LocalResources.current.assets
    val lifecycle = (LocalActivity.current as ComponentActivity).lifecycle

    var shown by remember { mutableStateOf<Drawable?>(null) }
    // The one before it, only while it fades away.
    var fading by remember { mutableStateOf<Drawable?>(null) }
    val fade = remember { Animatable(1f) }
    var inView by remember { mutableStateOf(false) }
    var frame by remember { mutableIntStateOf(0) }
    // A drawable holds on to this only weakly, so it is kept here.
    val redraw = remember { Redraw { frame++ } }

    LaunchedEffect(stage.turn, motion) {
        val next = withContext(Dispatchers.IO) { read(assets, stage.file, motion) }
        next?.callback = redraw
        if (next is AnimatedImageDrawable) {
            next.repeatCount = if (stage.loops) AnimatedImageDrawable.REPEAT_INFINITE else 0
        }
        val fades = stage.fades && motion && shown != null
        fade.snapTo(if (fades) 0f else 1f)
        fading = if (fades) shown else null
        shown = next
        if (fades) {
            launch {
                fade.animateTo(1f, tween(FADE_MILLIS))
                fading = null
            }
        }
        if (stage.loops) return@LaunchedEffect
        if (next is AnimatedImageDrawable) next.awaitEnd() else delay(STILL_MILLIS)
        onEnd(stage.turn)
    }

    // Plays only while he can be seen. Stopped halfway, a clip counts as over.
    DisposableEffect(shown, inView, playing, lifecycle) {
        val clip = (shown as? AnimatedImageDrawable).takeIf { inView && playing }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> clip?.start()
                Lifecycle.Event.ON_STOP -> clip?.stop()
                else -> {}
            }
        }
        // It is told at once that the screen has started, if it has.
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            clip?.stop()
        }
    }

    Canvas(modifier.onGloballyPositioned { inView = !it.boundsInWindow().isEmpty }) {
        // Read here, so that each new frame of the clip is drawn.
        frame
        fading?.let { draw(it, 1f - fade.value) }
        shown?.let { draw(it, fade.value) }
    }
}

// Has a clip drawn again whenever it has a new frame.
private class Redraw(private val onFrame: () -> Unit) : Drawable.Callback {
    private val main = Handler(Looper.getMainLooper())

    override fun invalidateDrawable(who: Drawable) = onFrame()

    override fun scheduleDrawable(who: Drawable, what: Runnable, time: Long) {
        main.postAtTime(what, who, time)
    }

    override fun unscheduleDrawable(who: Drawable, what: Runnable) = main.removeCallbacks(what, who)
}

private fun DrawScope.draw(picture: Drawable, alpha: Float) {
    if (picture.intrinsicWidth <= 0 || picture.intrinsicHeight <= 0 || size == Size.Zero) return
    drawIntoCanvas {
        val canvas = it.nativeCanvas
        // The picture's own alpha would ask for another frame each time it is set.
        val saved = if (alpha < 1f) {
            canvas.saveLayerAlpha(0f, 0f, size.width, size.height, (alpha * 255).roundToInt())
        } else {
            canvas.save()
        }
        canvas.scale(size.width / picture.intrinsicWidth, size.height / picture.intrinsicHeight)
        picture.draw(canvas)
        canvas.restoreToCount(saved)
    }
}

/**
 * Waits until the clip is over. The callback is never taken off again: Android may still have a second "it ended"
 * on its way, from a clip stopped just as it ended, and crashes the app if the last callback is gone by then.
 * A clip is played once and dropped, and the callback goes with it.
 */
internal suspend fun AnimatedImageDrawable.awaitEnd() {
    val ended = CompletableDeferred<Unit>()
    val callback = object : Animatable2.AnimationCallback() {
        override fun onAnimationEnd(drawable: Drawable?) {
            ended.complete(Unit)
        }
    }
    registerAnimationCallback(callback)
    withTimeoutOrNull(LONGEST_MILLIS) { ended.await() }
}

private fun read(assets: AssetManager, file: String, motion: Boolean): Drawable? {
    val clip = if (motion) decode(assets, clipAsset(file)) else null
    return clip ?: decode(assets, stillAsset(file))
}

private fun decode(assets: AssetManager, asset: String): Drawable? = try {
    ImageDecoder.decodeDrawable(ImageDecoder.createSource(assets, asset)) { decoder, _, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }.apply { setBounds(0, 0, intrinsicWidth, intrinsicHeight) }
} catch (e: Throwable) {
    // Too little memory included: a picture of him is never worth a crash.
    null
}
