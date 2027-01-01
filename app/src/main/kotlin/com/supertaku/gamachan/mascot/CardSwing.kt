package com.supertaku.gamachan.mascot

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

// How his ID hangs, swings and turns: the strap is seven links, and the card one heavy stick below them. Plain sums with
// no drawing. The numbers were found by trying, for an earlier card that this one moves like. All sizes are in dp.

internal class Knot(var x: Double, var y: Double, mass: Double) {
    // Where it was one step ago. The difference is its speed.
    var px = x
    var py = y

    /** How easily it is moved. 0 is nailed down. */
    val ease = if (mass == 0.0) 0.0 else 1 / mass
}

/** The sizes of everything for one screen. */
internal data class Hang(
    val width: Double,
    val height: Double,
    /** The strap, the clip and the ring follow this: an eighteenth of the card's width. */
    val em: Double,
    val cardWidth: Double,
    val cardHeight: Double,
    /** How much smaller the card is shown than it was laid out, so that all of it fits. */
    val fit: Double,
    /** From the clip down to the card, and from the card's top edge down to the top of its slot, where the ring pulls. */
    val gap: Double,
    val rim: Double,
    /** From the screen's top edge down to the clip, when it hangs still. */
    val rest: Double,
) {
    val anchorX = width / 2
    val reach = rest - ANCHOR_Y

    /** From the clip to the card's weight. */
    val arm = gap + cardHeight * 0.56

    /** One link of the strap before the card stretches it. */
    val link = (reach - HEAVY * GRAVITY / PULL) / LINKS

    /** The card's top edge, when it hangs still. */
    val cardTop = rest + gap
}

/** From the card's top edge down to the top of its slot, on a card of this width. */
internal fun slotTop(cardWidth: Double) = 0.72 * cardWidth / 18 + 6

/** Hangs a card of this size on a screen. [top] and [bottom] are what the phone keeps for itself. */
internal fun hangIn(
    width: Double,
    height: Double,
    cardWidth: Double,
    cardHeight: Double,
    top: Double = 0.0,
    bottom: Double = 0.0,
): Hang {
    val foot = bottom + 30
    val head = top + if (height < 520) 40 else 66
    val ring = 2.75 * cardWidth / 18
    val fit = min(1.0, (height - foot - head - 12) / (cardHeight + ring - slotTop(cardWidth))).coerceAtLeast(0.2)
    val high = cardHeight * fit
    val rim = slotTop(cardWidth) * fit
    val gap = ring * fit - rim
    return Hang(
        width, height, cardWidth * fit / 18, cardWidth * fit, high, fit, gap, rim,
        rest = max(head, (height - foot - gap - high) * 0.56),
    )
}

/** A finger, and the spot on the card that it holds. */
internal class Hold(var x: Double, var y: Double, val along: Double, val side: Double)

internal class Swing(private val hang: Hang, drop: Double = 0.0, turned: Boolean = false) {
    val knots: List<Knot> = buildList {
        for (i in 0..LINKS) {
            val y = ANCHOR_Y + if (i == 0) 0.0 else hang.reach * i / LINKS - drop
            add(Knot(hang.anchorX, y, if (i == 0) 0.0 else if (i == LINKS) CLIP else STRAP))
        }
        val falls = drop > 0
        add(Knot(hang.anchorX + if (falls) hang.arm * 0.22 else 0.0, last().y + hang.arm * if (falls) 0.975 else 1.0, CARD))
    }
    val clip get() = knots[LINKS]
    val end get() = knots[LINKS + 1]

    /** The turn around the strap, and where it is heading. Half a turn shows the back. */
    var goal = if (turned) PI else 0.0
        private set
    var yaw = goal
        private set
    private var yawSpeed = 0.0
    var pitch = 0.0
        private set
    var held: Hold? = null
        private set
    private var shake = 0.0

    /** Shaken so much that he feels it. Set back by whoever shows it. */
    var dizzy = false
    private var spare = 0.0
    private var rested = 0.0
    var awake = true
        private set

    /** Which side it shows, or is about to. */
    val turned get() = cos(goal) < 0
    val showsBack get() = cos(yaw) < 0

    private fun pull(a: Knot, b: Knot, rest: Double, soft: Double, slack: Boolean) {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val d = max(hypot(dx, dy), 1e-6)
        if (slack && d < rest) return
        val push = (d - rest) / (a.ease + b.ease + soft) / d
        a.x += dx * push * a.ease
        a.y += dy * push * a.ease
        b.x -= dx * push * b.ease
        b.y -= dy * push * b.ease
    }

    private fun step() {
        val clip = clip
        val end = end
        val arm = hang.arm
        for (i in 1..LINKS + 1) {
            val p = knots[i]
            val drag = 1 - (if (i < LINKS) 3.0 else 0.75) * STEP
            var vx = (p.x - p.px) * drag
            var vy = (p.y - p.py) * drag
            val v = hypot(vx, vy)
            if (i >= LINKS && v > FASTEST * STEP) {
                vx *= FASTEST * STEP / v
                vy *= FASTEST * STEP / v
            }
            p.px = p.x
            p.py = p.y
            p.x += vx
            p.y += vy + GRAVITY * STEP * STEP
        }
        held?.let { follow(it) }
        val soft = 1.0 / (PULL * LINKS) / (STEP * STEP)
        for (i in 0 until LINKS) pull(knots[i], knots[i + 1], hang.link, soft, slack = true)
        pull(clip, end, arm, 0.0, slack = false)

        // The ring rubs a little, so the card stops wobbling before the strap stops swinging.
        val ux = (end.x - clip.x) / arm
        val uy = (end.y - clip.y) / arm
        val rub = ((end.x - end.px - clip.x + clip.px) * uy - (end.y - end.py - clip.y + clip.py) * ux) * 1.7 * STEP
        end.px += rub * uy
        end.py -= rub * ux
        // A strap that snaps back loses some of its spring.
        val rx = clip.x - hang.anchorX
        val ry = clip.y - ANCHOR_Y
        val r = max(hypot(rx, ry), 1e-6)
        if (held == null && r > hang.link * LINKS) {
            val out = ((clip.x - clip.px) * rx + (clip.y - clip.py) * ry) / r * 9 * STEP
            for (p in listOf(clip, end)) {
                p.px += out * rx / r
                p.py += out * ry / r
            }
        }
        val vx = (end.x - end.px) / STEP
        val vy = (end.y - end.py) / STEP
        val aim = goal + (vx * 0.0006).coerceIn(-0.6, 0.6)
        yawSpeed = (yawSpeed + (-62 * (yaw - aim) - 5.6 * yawSpeed) * STEP).coerceIn(-21.0, 21.0)
        yaw += yawSpeed * STEP
        pitch += ((-vy * 0.00025).coerceIn(-0.35, 0.35) - pitch) * 9 * STEP
        shake = max(0.0, shake + (abs(vx) + abs(vy)) * STEP * 0.0014 - 0.6 * STEP)
        if (shake > 1.4) {
            shake = 0.0
            dizzy = true
        }
    }

    private fun follow(hold: Hold) {
        val arm = hang.arm
        val ux = (end.x - clip.x) / arm
        val uy = (end.y - clip.y) / arm
        val ox = ux * hold.along + uy * hold.side
        val oy = uy * hold.along - ux * hold.side
        var tx = hold.x
        var ty = hold.y
        // The strap gives a little more the harder it is pulled, but never lets the card leave the screen.
        val wx = tx - ox - hang.anchorX
        val wy = ty - oy - ANCHOR_Y
        val far = hypot(wx, wy)
        if (far > hang.reach) {
            val k = (hang.reach + 150 * (1 - exp((hang.reach - far) / 190))) / far
            tx = hang.anchorX + wx * k + ox
            ty = ANCHOR_Y + wy * k + oy
        }
        val t = (hold.along / arm).coerceIn(0.0, 1.25)
        val share = 0.3 / ((1 - t) * (1 - t) + t * t)
        val dx = (tx - clip.x - ox) * share
        val dy = (ty - clip.y - oy) * share
        clip.x += dx * (1 - t)
        clip.y += dy * (1 - t)
        end.x += dx * t
        end.y += dy * t
    }

    private fun settled() = held == null && abs(yaw - goal) <= 0.004 && abs(yawSpeed) <= 0.02 &&
        knots.all { hypot(it.x - it.px, it.y - it.py) / STEP < 1.6 }

    /** Moves on. It falls asleep after half a second of stillness, so never at the top of a swing. */
    fun advance(seconds: Double) {
        if (!awake) return
        val passed = seconds.coerceIn(0.0, 1.0 / 24)
        spare += passed
        while (spare >= STEP) {
            step()
            spare -= STEP
        }
        // Whole turns are taken off, so many spins never have to unwind.
        while (yaw > PI * 1.5 && goal > PI) turnBy(-2 * PI)
        while (yaw < -PI * 1.5 && goal < -PI) turnBy(2 * PI)
        rested = if (settled()) rested + passed else 0.0
        if (rested > 0.5) awake = false
    }

    private fun turnBy(angle: Double) {
        yaw += angle
        goal += angle
    }

    private fun wake() {
        awake = true
        rested = 0.0
    }

    /** Takes hold of the card where the finger is. False beside it. */
    fun grab(x: Double, y: Double): Boolean {
        val ux = (end.x - clip.x) / hang.arm
        val uy = (end.y - clip.y) / hang.arm
        val dx = x - clip.x
        val dy = y - clip.y
        val along = dx * ux + dy * uy
        val side = dx * uy - dy * ux
        // Never too thin to hold, not even while it shows its edge.
        val half = max(24.0, hang.cardWidth / 2 * abs(cos(yaw)))
        if (along < hang.gap - 12 || along > hang.gap + hang.cardHeight + 8 || abs(side) > half) return false
        held = Hold(x, y, along, side)
        wake()
        return true
    }

    fun drag(x: Double, y: Double) {
        held?.let {
            it.x = x
            it.y = y
        }
    }

    /** Lets go. A throw to the side, in dp a second, spins it right round. */
    fun letGo(speed: Double) {
        if (held == null) return
        held = null
        if (abs(speed) > 800) {
            goal += sign(speed) * PI * 2
            shake += 0.7
        }
        wake()
    }

    /** Half a turn, away from the finger. [still] turns it over at once. */
    fun turnOver(side: Double, still: Boolean) {
        val way = if (side < 0) -1 else 1
        goal += PI * way
        if (still) {
            goal = if (turned) PI else 0.0
            yaw = goal
            yawSpeed = 0.0
            awake = false
        } else {
            // A light push, so the strap joins in.
            end.px -= 0.5 * way
            wake()
        }
    }

    /** Hangs still from the start. */
    fun rest() {
        awake = false
    }
}

internal const val LINKS = 7

/** Above the screen, so the end of the strap is never seen. */
internal const val ANCHOR_Y = -46.0
private const val STEP = 1.0 / 480
private const val GRAVITY = 2600.0
private const val PULL = 5200.0
private const val FASTEST = 1500.0
private const val STRAP = 0.6
private const val CLIP = 5.0
private const val CARD = 14.0
private const val HEAVY = CLIP + CARD + LINKS * STRAP * 0.5
