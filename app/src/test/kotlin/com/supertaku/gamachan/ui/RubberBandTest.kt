package com.supertaku.gamachan.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RubberBandTest {

    @Test
    fun movesByTheFormulaOfTheSpec() {
        assertEquals(0f, rubberBand(0f, 26f), 0f)
        // (1 - 1 / (0.55 * 26 / 26 + 1)) * 26
        assertEquals(9.226f, rubberBand(26f, 26f), 0.001f)
        // (1 - 1 / (0.55 * 44 / 22 + 1)) * 22
        assertEquals(11.524f, rubberBand(44f, 22f), 0.001f)
    }

    @Test
    fun bothWaysAreTheSame() {
        assertEquals(-rubberBand(30f, 26f), rubberBand(-30f, 26f), 0f)
    }

    @Test
    fun eachStepMovesItLessAndItNeverReachesTheLimit() {
        val places = listOf(10f, 20f, 30f, 40f).map { rubberBand(it, 26f) }
        val steps = places.zipWithNext { a, b -> b - a }

        assertTrue(steps.all { it > 0 })
        assertEquals(steps.sortedDescending(), steps)
        assertTrue(rubberBand(5_000f, 26f) < 26f)
    }
}
