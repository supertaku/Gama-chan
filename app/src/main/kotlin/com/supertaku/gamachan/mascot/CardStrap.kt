package com.supertaku.gamachan.mascot

import android.graphics.BlurMaskFilter
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sign
import kotlin.math.sin

// Everything around his ID: its shadow, the strap, the ring and the clip. All in dp: the page scales the canvas.

private val Ink = Color(0xFF26362F)
private val Silver = Color(0xFFDCE5E1)
private val SilverLight = Color(0xFFFAFDFB)
private val SilverDark = Color(0xFF8C9E96)
private val StrapFront = Color(0xFF1C7A58)
private val StrapBack = Color(0xFF0E4A35)
internal val Thread = Color(0xFFBFE3CF)

/** The card's outline with its slot, which is a real hole: the ring and the page are seen through it. */
internal class CardShape(val width: Float, val height: Float) {
    private val em = width / 18
    private val card = RoundRect(0f, 0f, width, height, CornerRadius(width * 78 / 1320))
    private val slot = RoundRect(
        Rect(Offset(width / 2 - 2 * em + 3, slotTop(width.toDouble()).toFloat()), Size(4 * em - 6, 1.2f * em - 6)),
        CornerRadius(0.6f * em - 3),
    )
    val body = Path().apply {
        fillType = PathFillType.EvenOdd
        addRoundRect(card)
        addRoundRect(slot)
    }

    /** All that is not the card. */
    val around = Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(Rect(-2f, -2f, width + 2, height + 2))
        addRoundRect(card)
        addRoundRect(slot)
    }

    /** The silver edge of the card and of its slot. */
    fun DrawScope.edges() {
        drawPath(body, Silver.copy(alpha = 0.6f), style = Stroke(2.4f))
        drawPath(Path().apply { addRoundRect(slot) }, Silver, style = Stroke(3.6f))
    }
}

private const val DEGREES = (180 / PI).toFloat()

/** How the card leans, from the clip down to its weight. */
private fun Swing.lean(hang: Hang) = atan2(-(end.x - clip.x) / hang.arm, (end.y - clip.y) / hang.arm)

/**
 * Where one layer of the card is, for what is drawn in its own dp. It turns around the edge of its slot, where the ring
 * pulls, so the ring never slides off it. [z] is how far behind the side that faces us.
 */
internal fun Swing.place(hang: Hang, z: Double = 0.0): Matrix {
    val turn = cos(yaw)
    val edge = sin(yaw)
    val sp = sin(pitch)
    val cp = cos(pitch)
    val mid = hang.cardWidth / 2
    val rim = hang.rim
    return Matrix().apply {
        setValues(
            doubleArrayOf(
                turn, 0.0, z * edge - mid * turn,
                edge * sp, cp, -mid * edge * sp - rim * cp - z * turn * sp,
                edge * cp / AWAY, -sp / AWAY, 1 - (mid * edge * cp - rim * sp + z * turn * cp) / AWAY,
            ).map { it.toFloat() }.toFloatArray(),
        )
        postTranslate(0f, (hang.gap + rim).toFloat())
        postRotate(lean(hang).toFloat() * DEGREES)
        postTranslate(clip.x.toFloat(), clip.y.toFloat())
        preScale(hang.fit.toFloat(), hang.fit.toFloat())
    }
}

/** How close it is seen from. */
private const val AWAY = 1000.0

private class Bend(val x: Double, val y: Double) {
    var turn = 0.0
    var wide = 0.0
}

/** A smooth curve through the links, twisting with the card the nearer it is to it. */
private fun Swing.curve(): List<Bend> {
    val curve = ArrayList<Bend>(LINKS * 7 + 1)
    for (i in 0 until LINKS) {
        val a = knots[max(0, i - 1)]
        val b = knots[i]
        val c = knots[i + 1]
        val d = knots[minOf(LINKS, i + 2)]
        for (j in 0 until 7) {
            val t = j / 7.0
            fun mix(p: Double, q: Double, r: Double, o: Double) =
                0.5 * (2 * q + (r - p) * t + (2 * p - 5 * q + 4 * r - o) * t * t + (3 * q - p - 3 * r + o) * t * t * t)
            curve += Bend(mix(a.x, b.x, c.x, d.x), mix(a.y, b.y, c.y, d.y))
        }
    }
    curve += Bend(clip.x, clip.y)
    for (i in curve.indices) {
        val a = curve[max(0, i - 1)]
        val b = curve[minOf(curve.lastIndex, i + 1)]
        curve[i].turn = atan2(a.x - b.x, b.y - a.y)
        curve[i].wide = cos(yaw * i / curve.lastIndex)
    }
    return curve
}

private fun line(points: List<Offset>) = Path().apply {
    points.forEachIndexed { i, at -> if (i == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y) }
}

private fun DrawScope.strap(curve: List<Bend>, half: Double) {
    // Beside the curve, by this share of half its width.
    fun side(share: Double, twists: Boolean = false) = curve.map {
        val w = if (twists) it.wide * half else max(1.0, abs(it.wide) * half)
        Offset((it.x - cos(it.turn) * w * share).toFloat(), (it.y - sin(it.turn) * w * share).toFloat())
    }
    val left = side(1.0)
    val right = side(-1.0)
    for (edge in listOf(left, right)) drawPath(line(edge), Color(0xFF0A3526), style = Stroke(2.4f, join = StrokeJoin.Round))
    var from = 0
    while (from < curve.lastIndex) {
        // One piece for each stretch that shows the same side.
        val front = curve[from + 1].wide >= 0
        var to = from + 1
        while (to < curve.lastIndex && curve[to + 1].wide >= 0 == front) to++
        val piece = line(left.subList(from, to + 1) + right.subList(from, to + 1).asReversed()).apply { close() }
        val color = if (front) StrapFront else StrapBack
        drawPath(piece, color)
        drawPath(piece, color, style = Stroke(0.8f))
        from = to
    }
    val seam = Stroke(1.3f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.4f, 3.4f)))
    for (share in listOf(0.72, -0.72)) drawPath(line(side(share, twists = true)), Thread.copy(alpha = 0.75f), style = seam)
}

/** His purse, small, down the strap. */
private fun DrawScope.purses(curve: List<Bend>, em: Double) {
    var gone = 0.0
    var next = em * 1.2
    for (i in 1..curve.lastIndex) {
        val p = curve[i]
        gone += hypot(p.x - curve[i - 1].x, p.y - curve[i - 1].y)
        if (gone < next) continue
        next += em * 2.6
        if (abs(p.wide) < 0.3) continue
        val size = (em * 0.34).toFloat()
        withTransform({
            translate(p.x.toFloat(), p.y.toFloat())
            rotate(p.turn.toFloat() * DEGREES, Offset.Zero)
            scale(abs(p.wide).toFloat() * size, size, Offset.Zero)
        }) {
            drawArc(Thread, 0f, 180f, true, Offset(-1f, -1f), Size(2f, 2f))
            drawArc(Silver, 180f, 180f, false, Offset(-0.86f, -0.86f), Size(1.72f, 1.72f), style = Stroke(0.26f))
            drawLine(Silver, Offset(-1f, 0f), Offset(1f, 0f), 0.3f, StrokeCap.Round)
            drawCircle(Silver, 0.24f, Offset(-0.2f, -1.04f))
            drawCircle(Silver, 0.24f, Offset(0.2f, -1.04f))
        }
    }
}

/** What is drawn for one moment. The page draws the card itself between [behind] and [before]. */
internal class Scene(private val swing: Swing, private val hang: Hang, private val shape: CardShape) {
    private val em = hang.em
    private val lean = swing.lean(hang)
    private val turn = cos(swing.yaw)
    private val edge = sin(swing.yaw)
    private val curve = swing.curve()
    private val half = em * 0.86
    private val thin = max(0.2, abs(turn)).toFloat()

    // The clip bends halfway between the strap and the card.
    private val tilt = lean + ((curve[curve.lastIndex - 1].turn - lean) / 2).coerceIn(-0.5, 0.5)
    private val clip = swing.clip

    fun DrawScope.behind() {
        shadow()
        strap(curve, half)
        purses(curve, em)
        ring(front = false)
        thickness()
    }

    fun DrawScope.before() {
        withTransform({
            translate((clip.x - sin(tilt) * em * 0.86).toFloat(), (clip.y + cos(tilt) * em * 0.86).toFloat())
            rotate(tilt.toFloat() * DEGREES, Offset.Zero)
            scale(max(0.45f, thin), 1f, Offset.Zero)
        }) {
            val r = (em * 0.4).toFloat()
            drawCircle(Ink, r, Offset.Zero, style = Stroke((em * 0.36).toFloat()))
            drawCircle(Silver, r, Offset.Zero, style = Stroke((em * 0.36 - 1.8).toFloat()))
        }
        ring(front = true)
        crimp()
    }

    private fun DrawScope.shadow() = withTransform({
        translate((clip.x + em * 0.5).toFloat(), (clip.y + em * 0.9).toFloat())
        rotate(lean.toFloat() * DEGREES, Offset.Zero)
        translate(0f, hang.gap.toFloat())
        scale(max(0.02, abs(turn)).toFloat(), 1f, Offset.Zero)
    }) {
        val wide = hang.cardWidth.toFloat()
        drawIntoCanvas {
            it.nativeCanvas.drawRoundRect(-wide / 2, 0f, wide / 2, hang.cardHeight.toFloat(), wide * 0.06f, wide * 0.06f, soft)
        }
    }

    /**
     * It goes through the eye under the clip and through the slot. It is seen a little from the side, so one half is in
     * front of the card and the other half behind it. The one behind reaches further, so no gap shows where they meet.
     */
    private fun DrawScope.ring(front: Boolean) {
        val ux = (swing.end.x - clip.x) / hang.arm
        val uy = (swing.end.y - clip.y) / hang.arm
        val topX = clip.x - sin(tilt) * em
        val topY = clip.y + cos(tilt) * em
        val deep = hang.gap + hang.rim + em * 0.15
        val lowX = clip.x + ux * deep
        val lowY = clip.y + uy * deep
        val tall = hypot(lowX - topX, lowY - topY) / 2
        val near = if (turn >= 0) 1 else -1
        val way = (if (front) near else -near) * tall * 0.98 * cos(0.86 - swing.yaw)
        val more = if (front) 0.0 else 0.2
        val arc = line(
            (0..26).map {
                val t = -PI / 2 - more + (PI + more * 2) * it / 26
                Offset((cos(t) * way).toFloat(), (sin(t) * tall).toFloat())
            },
        )
        val wide = (em * 0.42).toFloat()
        val cap = if (front) StrokeCap.Round else StrokeCap.Butt
        withTransform({
            translate(((topX + lowX) / 2).toFloat(), ((topY + lowY) / 2).toFloat())
            rotate(atan2(topX - lowX, lowY - topY).toFloat() * DEGREES, Offset.Zero)
        }) {
            drawPath(arc, Ink, style = Stroke(wide, cap = cap, join = StrokeJoin.Round))
            drawPath(arc, if (front) Silver else SilverDark, style = Stroke(wide - 1.8f, cap = cap, join = StrokeJoin.Round))
            if (front) drawPath(arc, SilverLight, style = Stroke(wide * 0.22f, cap = cap, join = StrokeJoin.Round))
        }
    }

    /** Its edge, seen only while it is turned. */
    private fun DrawScope.thickness() {
        if (abs(edge) < 0.01 && abs(swing.pitch) < 0.01) return
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            for (layer in 4 downTo 1) {
                canvas.save()
                canvas.concat(swing.place(hang, -layer * sign(turn)))
                drawPath(shape.body, SilverDark)
                canvas.restore()
            }
        }
        // Edge-on there is nothing else to see.
        if (abs(turn) < 0.05) {
            withTransform({
                translate(clip.x.toFloat(), clip.y.toFloat())
                rotate(lean.toFloat() * DEGREES, Offset.Zero)
            }) {
                drawRect(
                    SilverDark,
                    Offset(-2f, (hang.gap + hang.rim + 1.2 * em).toFloat()),
                    Size(4f, (hang.cardHeight - hang.rim - 2 * em).toFloat()),
                )
            }
        }
    }

    /** Holds the end of the strap, with one rivet. */
    private fun DrawScope.crimp() = withTransform({
        translate(clip.x.toFloat(), clip.y.toFloat())
        rotate(tilt.toFloat() * DEGREES, Offset.Zero)
        scale(thin, 1f, Offset.Zero)
    }) {
        val wide = (half * 2 + 7).toFloat()
        val high = (em * 1.45).toFloat()
        val up = -high * 0.66f
        val at = Offset(-wide / 2, up)
        val size = Size(wide, high)
        val corner = CornerRadius(4f)
        drawRoundRect(
            Brush.verticalGradient(
                0f to SilverLight, 0.3f to Silver, 0.7f to Silver, 1f to SilverDark, startY = up, endY = up + high,
            ),
            at, size, corner,
        )
        drawRoundRect(Ink, at, size, corner, style = Stroke(1.2f))
        val rivet = Offset(0f, up + high * 0.48f)
        drawCircle(SilverDark, (em * 0.17).toFloat(), rivet)
        drawCircle(Ink, (em * 0.17).toFloat(), rivet, style = Stroke(1f))
    }

    /** Two stripes of light that slide over the card as it turns and leans. Drawn on the card, in its own dp. */
    fun DrawScope.gleam() = clipPath(shape.body) {
        val wide = shape.width
        val high = shape.height
        val slope = 0.268f * high / 2
        val middle = (wide / 2 + (edge * 60 + lean * 70 - 32) * 0.022 * wide).toFloat()
        for ((from, to) in listOf(-0.166f to 0f, 0.056f to 0.097f)) {
            val a = middle + from * wide
            val b = middle + to * wide
            val stripe = line(listOf(Offset(a + slope, 0f), Offset(b + slope, 0f), Offset(b - slope, high), Offset(a - slope, high)))
            drawPath(stripe, Color.White.copy(alpha = 0.12f))
        }
    }

    private companion object {
        val soft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x40000000
            maskFilter = BlurMaskFilter(12f, BlurMaskFilter.Blur.NORMAL)
        }
    }
}
