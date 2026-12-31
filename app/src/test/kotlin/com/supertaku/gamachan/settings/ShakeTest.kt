package com.supertaku.gamachan.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/** What counts as a shake of the phone. */
class ShakeTest {

    /** How many shakes there are in readings of how hard it is moved, one for each [every] milliseconds. */
    private fun shakes(every: Long, vararg forces: Float): Int {
        val detector = ShakeDetector()
        return forces.withIndex().count { (index, force) -> detector.moved(force, 0f, 0f, 1_000L + index * every) }
    }

    @Test
    fun threeHardSwingsAreOneShake() {
        assertEquals(1, shakes(100, 25f, 9.8f, 26f, 9.8f, 25f, 9.8f, 25f, 9.8f, 27f))
    }

    @Test
    fun lyingStillWalkingAndOneKnockAreNone() {
        assertEquals(0, shakes(100, 9.8f, 9.8f, 9.8f, 9.8f, 9.8f))
        assertEquals(0, shakes(100, 14f, 6f, 15f, 6f, 14f, 6f, 15f))
        assertEquals(0, shakes(20, 40f, 38f, 30f, 25f, 10f, 9.8f))
    }

    @Test
    fun slowSwingsAreNone() {
        assertEquals(0, shakes(700, 25f, 25f, 25f, 25f, 25f))
    }

    @Test
    fun aLongShakeSwitchesOnceUntilItRests() {
        val detector = ShakeDetector()
        val at = (0L until 1_500L step 100).filter { detector.moved(26f, 0f, 0f, it) }
        assertEquals(listOf(200L), at)
        assertEquals(true, (3_000L until 3_400L step 100).any { detector.moved(26f, 0f, 0f, it) })
    }
}
