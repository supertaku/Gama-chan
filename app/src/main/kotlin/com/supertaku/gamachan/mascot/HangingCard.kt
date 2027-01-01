package com.supertaku.gamachan.mascot

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ui.theme.LocalMotion
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

/** What the page knows of the card at this moment. */
@Stable
private class Hanging {
    var hang by mutableStateOf<Hang?>(null)
        private set

    /** Watched, because the sides are drawn before it is known and have to be cut once it is. */
    var shape by mutableStateOf<CardShape?>(null)
        private set
    var swing: Swing? = null
        private set

    /** Goes up for every moment that is to be drawn. */
    var moment by mutableIntStateOf(0)
        private set
    var moving by mutableStateOf(false)
        private set

    /** The side that a screen reader reads, and where he stands still. */
    var turned by mutableStateOf(false)
        private set
    var dizzy by mutableIntStateOf(0)
        private set

    /** The first time it falls in from above. Later, as after unfolding the phone, it just hangs there. */
    fun fit(hang: Hang, shape: CardShape, still: Boolean) {
        if (hang == this.hang) return
        val drop = if (still || swing != null) 0.0 else 300.0
        swing = Swing(hang, drop, turned).also { if (still) it.rest() }
        this.shape = shape
        this.hang = hang
        changed()
    }

    fun changed() {
        val swing = swing ?: return
        moving = swing.awake
        turned = swing.turned
        if (swing.dizzy) {
            swing.dizzy = false
            dizzy++
        }
        moment++
    }

    inline fun change(what: Swing.() -> Unit) {
        swing?.what()
        changed()
    }
}

/**
 * Hangs a card with two sides from a strap, on a page of this size. The sides are laid out where the card hangs when it
 * is still, and are only drawn elsewhere while it moves. Nothing is drawn again once it has come to rest.
 */
@Composable
internal fun HangingCard(
    width: Dp,
    height: Dp,
    front: @Composable (playing: Boolean, dizzy: Int) -> Unit,
    back: @Composable () -> Unit,
) {
    val still = !LocalMotion.current
    val density = LocalDensity.current
    val insets = WindowInsets.safeDrawing
    val top = with(density) { insets.getTop(this).toDp() }.value.toDouble()
    val bottom = with(density) { insets.getBottom(this).toDp() }.value.toDouble()
    val card = (width * 0.78f).coerceIn(minOf(272.dp, width * 0.9f), 340.dp)
    val hanging = remember { Hanging() }
    var tall by remember { mutableIntStateOf(0) }

    LaunchedEffect(width, height, top, bottom, card, tall, still, density) {
        if (tall == 0) return@LaunchedEffect
        val high = tall / density.density
        hanging.fit(
            hangIn(width.value.toDouble(), height.value.toDouble(), card.value.toDouble(), high.toDouble(), top, bottom),
            CardShape(card.value, high),
            still,
        )
    }
    LaunchedEffect(hanging) {
        while (true) {
            snapshotFlow { hanging.moving }.first { it }
            var last = withFrameNanos { it }
            while (hanging.moving) {
                withFrameNanos { now ->
                    hanging.change { advance((now - last) / 1e9) }
                    last = now
                }
            }
        }
    }

    val title = stringResource(R.string.id_title)
    val turnIt = stringResource(R.string.id_turn)
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(hanging, still) { fingers(hanging, still) }
            .drawWithContent {
                hanging.moment
                val hang = hanging.hang ?: return@drawWithContent
                val shape = hanging.shape ?: return@drawWithContent
                val scene = Scene(hanging.swing ?: return@drawWithContent, hang, shape)
                scale(density.density, Offset.Zero) { with(scene) { behind() } }
                drawContent()
                scale(density.density, Offset.Zero) { with(scene) { before() } }
            },
    ) {
        Box(
            Modifier
                .offset {
                    val hang = hanging.hang ?: return@offset IntOffset.Zero
                    val left = (hang.width - hang.cardWidth) / 2
                    IntOffset((left * density.density).roundToInt(), (hang.cardTop * density.density).roundToInt())
                }
                .width(card)
                .wrapContentHeight(Alignment.Top, unbounded = true)
                .testTag("id_card")
                .semantics {
                    contentDescription = title
                    role = Role.Button
                    onClick(turnIt) {
                        hanging.change { turnOver(1.0, still) }
                        true
                    }
                },
        ) {
            Side(hanging, back = false, Modifier.onSizeChanged { tall = it.height }) {
                front(!hanging.turned || hanging.moving, hanging.dizzy)
            }
            Side(hanging, back = true, Modifier.matchParentSize()) { back() }
        }
    }
}

/** One side of the card. It is drawn once into a layer with the slot cut out, and that layer is moved and turned. */
@Composable
private fun BoxScope.Side(hanging: Hanging, back: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .then(if (hanging.turned == back) Modifier else Modifier.clearAndSetSemantics {})
            .drawWithContent {
                hanging.moment
                val hang = hanging.hang ?: return@drawWithContent
                val shape = hanging.shape ?: return@drawWithContent
                val swing = hanging.swing ?: return@drawWithContent
                if (swing.showsBack != back) return@drawWithContent
                val canvas = drawContext.canvas.nativeCanvas
                canvas.save()
                if (swing.awake) {
                    val left = ((hang.width - hang.cardWidth) / 2 * density).roundToInt()
                    val top = (hang.cardTop * density).roundToInt()
                    canvas.concat(
                        swing.place(hang).apply {
                            if (back) {
                                preTranslate(shape.width, 0f)
                                preScale(-1f, 1f)
                            }
                            preScale(1 / density, 1 / density)
                            postScale(density, density)
                            postTranslate(-left.toFloat(), -top.toFloat())
                        },
                    )
                } else {
                    // At rest it is straight and on whole pixels, so its letters are sharp.
                    canvas.translate(
                        ((swing.clip.x - hang.anchorX) * density).roundToInt().toFloat(),
                        ((swing.clip.y - hang.rest) * density).roundToInt().toFloat(),
                    )
                    canvas.scale(hang.fit.toFloat(), hang.fit.toFloat())
                }
                drawContent()
                scale(density, Offset.Zero) { with(Scene(swing, hang, shape)) { gleam() } }
                canvas.restore()
            }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val shape = hanging.shape ?: return@drawWithContent
                scale(density, Offset.Zero) {
                    with(shape) { edges() }
                    drawPath(shape.around, Color.Black, blendMode = BlendMode.Clear)
                }
            },
    ) { content() }
}

/** One finger holds it. Quick and in place is a tap, which turns the card over. */
private suspend fun PointerInputScope.fingers(hanging: Hanging, still: Boolean) = awaitEachGesture {
    val down = awaitFirstDown()
    val x = down.position.x / density.toDouble()
    val y = down.position.y / density.toDouble()
    if (hanging.swing?.grab(x, y) != true) return@awaitEachGesture
    down.consume()
    val side = hanging.swing?.held?.side ?: 0.0
    if (!still) hanging.changed()
    val trail = ArrayDeque(listOf(x to down.uptimeMillis))
    var far = 0.0
    var speed = 0.0
    var tapped = false
    try {
        while (true) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            val nowX = change.position.x / density.toDouble()
            val nowY = change.position.y / density.toDouble()
            far = maxOf(far, hypot(nowX - x, nowY - y))
            trail += nowX to change.uptimeMillis
            while (trail.size > 2 && change.uptimeMillis - trail.first().second > 90) trail.removeFirst()
            change.consume()
            if (!change.pressed) {
                val (fromX, from) = trail.first()
                speed = (nowX - fromX) / maxOf(16L, change.uptimeMillis - from) * 1000
                tapped = far < 9 && change.uptimeMillis - down.uptimeMillis < 450
                break
            }
            if (!still) hanging.swing?.drag(nowX, nowY)
        }
    } finally {
        // Also when the phone takes the finger away, as for its back gesture.
        hanging.change {
            letGo(if (tapped || still) 0.0 else speed)
            if (tapped) turnOver(side, still) else if (still) rest()
        }
    }
}
