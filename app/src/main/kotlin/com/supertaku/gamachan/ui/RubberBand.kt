package com.supertaku.gamachan.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.ui.theme.SpringEasing
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** How far something held by a rubber band moves for a [drag]: less and less, and never as far as [limit]. */
fun rubberBand(drag: Float, limit: Float): Float = sign(drag) * (1f - 1f / (0.55f * abs(drag) / limit + 1f)) * limit

/** Where a dragged bar is, away from its place. */
class RubberBand(private val scope: CoroutineScope) {
    private val moved = Animatable(Offset.Zero, Offset.VectorConverter)

    /** In pixels. Read it only inside `graphicsLayer`, so that a drag redraws the bar and nothing else. */
    val offset: Offset get() = moved.value

    /** Also stops a spring back that is still going on. */
    internal fun pull(to: Offset) {
        scope.launch { moved.snapTo(to) }
    }

    internal fun release() {
        scope.launch { moved.animateTo(Offset.Zero, tween(600, easing = SpringEasing)) }
    }
}

/** Remember it above the bar itself, so that a bar taken away while it is dragged still comes to rest. */
@Composable
fun rememberRubberBand(): RubberBand {
    val scope = rememberCoroutineScope()
    return remember(scope) { RubberBand(scope) }
}

/**
 * Lets this be dragged a little. Place it before the `graphicsLayer` that moves the bar, or the finger would
 * be measured from the moving bar. A tap still reaches what is inside; a drag never does.
 */
fun Modifier.pulls(band: RubberBand): Modifier = pointerInput(band) {
    val start = 6.dp.toPx()
    val sideways = 26.dp.toPx()
    val upright = 22.dp.toPx()
    awaitEachGesture {
        // The first pass comes before the tabs inside see the finger, so a drag can be kept from them.
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var dragging = false
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val finger = event.changes.find { it.id == down.id } ?: break
                val drag = finger.position - down.position
                if (finger.pressed && drag.getDistance() >= start) dragging = true
                if (dragging) event.changes.forEach { it.consume() }
                if (!finger.pressed) break
                if (dragging) band.pull(Offset(rubberBand(drag.x, sideways), rubberBand(drag.y, upright)))
            }
        } finally {
            // Also when the phone takes the gesture over.
            if (dragging) band.release()
        }
    }
}
