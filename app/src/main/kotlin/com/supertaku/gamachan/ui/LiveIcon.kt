package com.supertaku.gamachan.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.ui.theme.LocalMotion
import kotlin.math.PI
import kotlin.math.sin

// Icons with parts that move. Each makes one short move, under half a second, and only as the answer to
// something the owner did. None ever moves by itself or over and over.

/** Drawn on a 24 by 24 grid. `progress` runs from 0 to 1, and at 1 the icon is at rest. */
class LiveIcon internal constructor(internal val draw: DrawScope.(progress: Float, tint: Color) -> Unit)

private val BOLD = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val LINE = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun path(data: String): Path = PathParser().parsePathString(data).toPath()

private fun DrawScope.line(path: Path, tint: Color) = drawPath(path, tint, style = LINE)

/** Out and back again. */
private fun swing(progress: Float): Float = sin(progress * PI.toFloat())

object LiveIcons {
    /** The eye blinks. */
    val Eye = run {
        val lid = path("M3 12c2.3-4 5.3-6 9-6s6.7 2 9 6c-2.3 4-5.3 6-9 6s-6.7-2-9-6z")
        val iris = path("M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6z")
        LiveIcon { progress, tint ->
            scale(1f, 1f - 0.7f * swing(progress), pivot = Offset(12f, 12f)) {
                line(lid, tint)
                line(iris, tint)
            }
        }
    }

    /** An eye with a stroke through it, which blinks too. */
    val EyeShut = run {
        val stroke = path("M5 19L19 5")
        LiveIcon { progress, tint ->
            Eye.draw(this, progress, tint)
            line(stroke, tint)
        }
    }

    /** The house hops. */
    val Home = path("M4 11l8-7 8 7v9h-5v-6H9v6H4z").let { house ->
        LiveIcon { progress, tint -> translate(top = -2.6f * swing(progress)) { line(house, tint) } }
    }

    /** The flap of the wallet opens and falls shut. */
    val Accounts = run {
        val flap = path("M4 8V6.5A1.5 1.5 0 0 1 5.5 5H17v3")
        val wallet = path("M4 8h15a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1z")
        val clasp = path("M16 13.5h.01")
        LiveIcon { progress, tint ->
            rotate(-13f * swing(progress), pivot = Offset(4f, 8f)) { line(flap, tint) }
            line(wallet, tint)
            translate(left = -1.8f * swing(progress)) { line(clasp, tint) }
        }
    }

    /** The three ticks are written again, one after another. */
    val Plan = run {
        val lines = path("M12 6.5h8M12 12.5h8M12 18.5h8")
        val ticks = listOf("M4 6.5l1.5 1.5L8 5", "M4 12.5l1.5 1.5L8 11", "M4 18.5l1.5 1.5L8 17").map(::path)
        val measure = PathMeasure()
        val written = Path()
        LiveIcon { progress, tint ->
            line(lines, tint)
            ticks.forEachIndexed { index, tick ->
                val part = (progress * 1.6f - index * 0.3f).coerceIn(0f, 1f)
                if (part >= 1f) {
                    line(tick, tint)
                } else if (part > 0f) {
                    measure.setPath(tick, forceClosed = false)
                    written.rewind()
                    measure.getSegment(0f, measure.length * part, written, startWithMoveTo = true)
                    line(written, tint)
                }
            }
        }
    }

    /** The clock turns back. */
    val History = run {
        val arrow = path("M12 4a8 8 0 1 1-7.4 5M4 4.5V9h4.5")
        val hands = path("M12 8v4.5l3 2")
        LiveIcon { progress, tint ->
            rotate(-32f * swing(progress), pivot = Offset(12f, 12f)) { line(arrow, tint) }
            rotate(-360f * progress, pivot = Offset(12f, 12.5f)) { line(hands, tint) }
        }
    }

    /** A little bolder than the rest. Its button turns it. */
    val Plus = path("M12 5v14M5 12h14").let { plus ->
        LiveIcon { _, tint -> drawPath(plus, tint, style = BOLD) }
    }

    /** The arrow jumps up: there is something to send. */
    val Send = path("M12 19V5M6 11l6-6 6 6").let { arrow ->
        LiveIcon { progress, tint ->
            translate(top = -3f * swing(progress)) { drawPath(arrow, tint, style = BOLD) }
        }
    }

    /** The lens closes a little and opens again. */
    val Camera = path(
        "M4 8.500A1.500 1.500 0 0 1 5.500 7H8l1.500-2.500h5L16 7h2.500A1.500 1.500 0 0 1 20 8.500v9" +
            "a1.500 1.500 0 0 1-1.500 1.500h-13A1.500 1.500 0 0 1 4 17.500z",
    ).let { body ->
        LiveIcon { progress, tint ->
            line(body, tint)
            drawCircle(tint, 3.3f - 1.4f * swing(progress), Offset(12f, 13f), style = LINE)
        }
    }

    /** The glass leans in for a closer look. */
    val Search = path("M10.5 4.5a6 6 0 1 0 0 12a6 6 0 1 0 0-12zM15 15l4.500 4.500").let { glass ->
        LiveIcon { progress, tint ->
            rotate(-16f * swing(progress), pivot = Offset(19.5f, 19.5f)) { line(glass, tint) }
        }
    }

    /** The page of the month lifts. */
    val Calendar = run {
        val sheet = path("M5.500 6h13A1.500 1.500 0 0 1 20 7.500v11a1.500 1.500 0 0 1-1.500 1.500h-13A1.500 1.500 0 0 1 4 18.500v-11A1.500 1.500 0 0 1 5.500 6zM4 10.500h16")
        val rings = path("M8.500 3.500v4M15.500 3.500v4")
        val day = path("M9 15h.010M15 15h.010M12 15h.010")
        LiveIcon { progress, tint ->
            line(sheet, tint)
            line(rings, tint)
            translate(top = -1.6f * swing(progress)) { line(day, tint) }
        }
    }

    /** The three bars take turns to jump. */
    val Statistics = LiveIcon { progress, tint ->
        listOf(5.5f to 8f, 12f to 14f, 18.5f to 11f).forEachIndexed { index, (x, tall) ->
            val part = (progress * 1.5f - index * 0.25f).coerceIn(0f, 1f)
            val top = 20f - tall - 2.4f * swing(part)
            drawLine(tint, Offset(x, 20f), Offset(x, top), strokeWidth = 2f, cap = StrokeCap.Round)
        }
    }

    /** Lines to fill in, with a pencil that writes a little. */
    val Form = run {
        val lines = path("M5 6h14M5 11h8M5 16h5")
        val pencil = path("M13 18.500l.600-2.600 5.400-5.400 2 2-5.400 5.400z")
        LiveIcon { progress, tint ->
            line(lines, tint)
            translate(left = 1.6f * swing(progress), top = -1.6f * swing(progress)) { line(pencil, tint) }
        }
    }

    /** The two knobs swell a little. */
    val Settings = path("M4 7h9M17 7h3M4 17h3M11 17h9").let { lines ->
        LiveIcon { progress, tint ->
            line(lines, tint)
            val radius = 2.2f + 0.9f * swing(progress)
            drawCircle(tint, radius, Offset(15f, 7f), style = LINE)
            drawCircle(tint, radius, Offset(9f, 17f), style = LINE)
        }
    }

    /** A pencil that writes a little. */
    val Edit = path("M5 19l1-4L15.500 5.500l3 3L9 18zM13.500 7.500l3 3").let { pencil ->
        LiveIcon { progress, tint ->
            translate(left = 1.8f * swing(progress), top = -1.8f * swing(progress)) { line(pencil, tint) }
        }
    }

    /** The arrow turns back a little further. */
    val TakeBack = path("M9 14.500L4.500 10 9 5.500M5 10h9.500a5 5 0 0 1 0 10H11").let { arrow ->
        LiveIcon { progress, tint -> translate(left = -2.4f * swing(progress)) { line(arrow, tint) } }
    }

    /** The arrow jumps over to the line. */
    val Skip = run {
        val arrow = path("M6 6l8 6-8 6z")
        val stop = path("M18 6v12")
        LiveIcon { progress, tint ->
            translate(left = 1.8f * swing(progress)) { line(arrow, tint) }
            line(stop, tint)
        }
    }

    /** The plus in the ring turns. */
    val More = run {
        val ring = path("M12 4a8 8 0 1 0 0 16a8 8 0 1 0 0-16z")
        val plus = path("M12 8.500v7M8.500 12h7")
        LiveIcon { progress, tint ->
            line(ring, tint)
            rotate(90f * swing(progress), pivot = Offset(12f, 12f)) { line(plus, tint) }
        }
    }

    /** The tick in the ring is made a little larger. */
    val Done = run {
        val ring = path("M12 4a8 8 0 1 0 0 16a8 8 0 1 0 0-16z")
        val tick = path("M8.500 12.200l2.500 2.500 4.700-5")
        LiveIcon { progress, tint ->
            line(ring, tint)
            scale(1f + 0.25f * swing(progress), 1f + 0.25f * swing(progress), pivot = Offset(12f, 12f)) { line(tick, tint) }
        }
    }

    /** The two arrows pull apart. */
    val Transfer = run {
        val there = path("M5 8.500h13M14.500 5l3.500 3.500-3.500 3.500")
        val back = path("M19 15.500H6M9.500 12L6 15.500l3.500 3.500")
        LiveIcon { progress, tint ->
            translate(left = 1.8f * swing(progress)) { line(there, tint) }
            translate(left = -1.8f * swing(progress)) { line(back, tint) }
        }
    }

    /** The card slides a little. */
    val Pay = path(
        "M5.500 6h13A1.500 1.500 0 0 1 20 7.500v9a1.500 1.500 0 0 1-1.500 1.500h-13A1.500 1.500 0 0 1 4 16.500v-9" +
            "A1.500 1.500 0 0 1 5.500 6zM4 10h16M7 14.500h3",
    ).let { card ->
        LiveIcon { progress, tint -> translate(left = 2.2f * swing(progress)) { line(card, tint) } }
    }

    /** The two lines in the ring come level. */
    val Balance = run {
        val ring = path("M12 4a8 8 0 1 0 0 16a8 8 0 1 0 0-16z")
        val lines = path("M8.500 10.300h7M8.500 13.700h7")
        LiveIcon { progress, tint ->
            line(ring, tint)
            rotate(18f * swing(progress), pivot = Offset(12f, 12f)) { line(lines, tint) }
        }
    }

    /** The two strokes turn a quarter. */
    val Cross = path("M6.500 6.500l11 11M17.500 6.500l-11 11").let { cross ->
        LiveIcon { progress, tint -> rotate(90f * swing(progress), pivot = Offset(12f, 12f)) { line(cross, tint) } }
    }

    /** Four purses, two in a row. */
    val Grid = path("M4 5h7v5.5H4zM13.5 5h7v5.5h-7zM4 13.5h7V19H4zM13.5 13.5h7V19h-7z")
        .let { grid -> LiveIcon { _, tint -> line(grid, tint) } }

    /** A card with the edges of two more behind it. */
    val Stack = path("M6.5 4.5h11M5 8h14M5 11.5h14a1 1 0 0 1 1 1V18a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1v-5.5a1 1 0 0 1 1-1z")
        .let { stack -> LiveIcon { _, tint -> line(stack, tint) } }

    /** The lines are drawn again, from the outer one in. A little finer than the rest, as it is shown large. */
    val Fingerprint = run {
        val lines = listOf(
            "M5.600 4.600A9.900 9.900 0 0 1 18.400 4.600",
            "M4.200 15.400c.600-1.200 .900-2.400 .900-3.500a6.900 6.900 0 0 1 13.800 0c0 1.800-.100 3.300-.400 4.700",
            "M6.900 18.900c1-2.200 1.400-4.400 1.400-7a3.700 3.700 0 0 1 7.400 0c0 3.100-.300 5.700-1.100 8.200",
            "M10.200 21c1.200-2.700 1.800-5.600 1.800-9.100",
        ).map(::path)
        val fine = Stroke(width = 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        LiveIcon { progress, tint ->
            lines.forEachIndexed { index, line ->
                val part = (progress * 1.6f - index * 0.2f).coerceIn(0f, 1f)
                drawPath(line, tint, alpha = 1f - 0.7f * swing(part), style = fine)
            }
        }
    }

    /** Points down. Its place says which way it is turned. */
    val Chevron = path("M6 9l6 6 6-6").let { chevron -> LiveIcon { _, tint -> line(chevron, tint) } }
}

/** [progress] is read while drawing, so a moving icon is only drawn again. */
@Composable
fun LiveIcon(
    icon: LiveIcon,
    progress: () -> Float,
    tint: Color,
    modifier: Modifier = Modifier,
    description: String? = null,
    size: Dp = 24.dp,
) {
    val named = if (description == null) Modifier else Modifier.semantics { contentDescription = description }
    Spacer(
        modifier.then(named).size(size).drawBehind {
            scale(this.size.width / 24f, pivot = Offset.Zero) { icon.draw(this, progress(), tint) }
        },
    )
}

/** Runs from 0 to 1 once each time [active] becomes true, not when it already is as the screen opens. */
@Composable
fun playedWhen(active: Boolean): () -> Float {
    val motion = LocalMotion.current
    val progress = remember { Animatable(1f) }
    var was by remember { mutableStateOf(active) }
    LaunchedEffect(active) {
        val turned = active && !was
        was = active
        if (turned && motion) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(440, easing = FastOutSlowInEasing))
        } else {
            progress.snapTo(1f)
        }
    }
    return remember(progress) { { progress.value } }
}

/** Runs to 1 while [touch] is held down and springs back to 0. */
@Composable
fun playedByPress(touch: InteractionSource): () -> Float {
    val pressed by touch.collectIsPressedAsState()
    val progress = animateFloatAsState(
        if (pressed) 1f else 0f,
        spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "press",
    )
    return remember(progress) { { progress.value } }
}

/** Gives way a little under the finger. */
@Composable
fun Modifier.givesWay(touch: InteractionSource): Modifier {
    val press = playedByPress(touch)
    return graphicsLayer {
        val size = 1f - 0.035f * press()
        scaleX = size
        scaleY = size
    }
}
