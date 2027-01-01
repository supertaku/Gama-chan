package com.supertaku.gamachan.mascot

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How his ID hangs and moves. */
class CardSwingTest {
    private val hang = hangIn(411.0, 891.0, 320.0, 480.0, top = 40.0, bottom = 24.0)

    private fun Swing.run(seconds: Double) = repeat((seconds * 60).toInt()) { advance(1.0 / 60) }

    private fun Swing.middle() = (clip.x + end.x) / 2 to (clip.y + end.y) / 2

    private fun assertHangsStill(swing: Swing) {
        assertFalse(swing.awake)
        assertEquals(hang.anchorX, swing.clip.x, 2.0)
        // Its weight stretches the strap a little further than was reckoned.
        assertEquals(hang.rest, swing.clip.y, 4.0)
        assertEquals(hang.anchorX, swing.end.x, 2.0)
    }

    @Test
    fun itFallsInAndComesToRestWhereItWasLaidOut() {
        val swing = Swing(hang, drop = 300.0)
        swing.run(1.0)
        assertTrue(swing.awake)
        swing.run(14.0)
        assertHangsStill(swing)
        assertFalse(swing.turned)
    }

    @Test
    fun aTapTurnsItOverAndAnotherTurnsItBack() {
        val swing = Swing(hang)
        swing.turnOver(-1.0, still = false)
        swing.run(12.0)
        assertTrue(swing.showsBack)
        assertHangsStill(swing)
        swing.turnOver(1.0, still = false)
        swing.run(12.0)
        assertFalse(swing.showsBack)
        swing.turnOver(1.0, still = true)
        assertTrue(swing.showsBack)
        assertFalse(swing.awake)
    }

    @Test
    fun aThrowSpinsItOnceAndItLandsOnTheSameSide() {
        val swing = Swing(hang)
        repeat(6) {
            val (x, y) = swing.middle()
            assertTrue(swing.grab(x, y))
            swing.letGo(1_500.0)
        }
        swing.run(16.0)
        assertHangsStill(swing)
        assertFalse(swing.showsBack)
        // Many spins never have to unwind.
        assertTrue(abs(swing.goal) < 2.5 * PI)
    }

    @Test
    fun pulledToAnyCornerItStaysOnItsStrapAndComesBack() {
        for ((x, y) in listOf(0.0 to 0.0, 411.0 to 0.0, 0.0 to 891.0, 411.0 to 891.0)) {
            val swing = Swing(hang)
            val (fromX, fromY) = swing.middle()
            assertTrue(swing.grab(fromX, fromY))
            for (i in 1..20) {
                swing.drag(fromX + (x - fromX) * i / 20, fromY + (y - fromY) * i / 20)
                swing.run(0.05)
            }
            swing.run(1.0)
            assertTrue(hypot(swing.clip.x - hang.anchorX, swing.clip.y - ANCHOR_Y) < hang.reach + 200)
            assertEquals(hang.arm, hypot(swing.end.x - swing.clip.x, swing.end.y - swing.clip.y), 1.0)
            swing.letGo(0.0)
            swing.run(16.0)
            assertHangsStill(swing)
        }
    }

    @Test
    fun aFingerBesideTheCardHoldsNothing() {
        val swing = Swing(hang)
        assertFalse(swing.grab(4.0, 860.0))
        assertFalse(swing.grab(hang.anchorX, 10.0))
    }

    @Test
    fun theCardFitsOnSmallPhonesAndWithLargeLetters() {
        for (high in listOf(480.0, 640.0, 900.0)) {
            val small = hangIn(320.0, 568.0, 272.0, high, top = 24.0, bottom = 24.0)
            assertTrue(small.cardTop + small.cardHeight <= 568 - 24)
            assertTrue(small.rest >= 24 + 66)
            assertTrue(small.fit <= 1)
        }
    }
}
