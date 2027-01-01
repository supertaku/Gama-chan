package com.supertaku.gamachan.mascot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One clip at a time, and what comes after it. */
class StageTest {

    private val resting = Stage(MascotSize.NORMAL)

    @Test
    fun aClipPlaysOnceAndHeGoesBackToRest() {
        val nodding = resting.play(Clip.ENTRY_LOGGED)
        assertEquals("gama_entry_logged_normal", nodding.file)
        assertFalse(nodding.loops)

        val after = nodding.ended(nodding.turn)
        assertEquals("gama_idle_normal", after.file)
        assertTrue(after.loops)
        // Another start, so the picture has to be loaded again.
        assertEquals(nodding.turn + 1, after.turn)
    }

    @Test
    fun aClipIsNotCutShortAndOnlyTheLastOneWaits() {
        val first = resting.play(Clip.COMFORTABLE)
        val asked = first.play(Clip.ENTRY_LOGGED).play(Clip.POKED)
        assertEquals("gama_comfortable_normal", asked.file)
        assertEquals(first.turn, asked.turn)

        val second = asked.ended(asked.turn)
        assertEquals(Clip.POKED, second.playing)
        assertEquals(Clip.IDLE, second.ended(second.turn).playing)
    }

    @Test
    fun pokingHimAgainMeanwhileChangesNothing() {
        val poked = resting.play(Clip.POKED)
        assertEquals(poked, poked.play(Clip.POKED))
        val done = poked.ended(poked.turn)
        assertEquals(Clip.POKED, done.play(Clip.POKED).playing)
    }

    @Test
    fun theEndOfAnEarlierClipIsIgnored() {
        val first = resting.play(Clip.POKED)
        val second = first.ended(first.turn).play(Clip.ENTRY_LOGGED)
        assertEquals(second, second.ended(first.turn))
        assertEquals(resting, resting.ended(resting.turn))
    }

    @Test
    fun hisSizeChangesBeforeWhatWaitsAndTheRestIsInTheNewSize() {
        val busy = resting.play(Clip.COMFORTABLE).play(Clip.ENTRY_LOGGED).resize(MascotSize.ROUND)
        assertEquals("gama_comfortable_normal", busy.file)

        val turning = busy.ended(busy.turn)
        assertEquals("gama_rounder_normal_to_round", turning.file)
        assertFalse(turning.loops)
        val nodding = turning.ended(turning.turn)
        assertEquals("gama_entry_logged_round", nodding.file)
        val rest = nodding.ended(nodding.turn)
        assertEquals("gama_idle_round", rest.file)
        assertTrue(rest.loops)
    }

    @Test
    fun aLoopMakesWayForASizeChangeAtOnceAndTwoStepsAreTwoClips() {
        val first = Stage(MascotSize.ROUND).resize(MascotSize.SLIM)
        assertEquals("gama_slimmer_round_to_normal", first.file)
        val second = first.ended(first.turn)
        assertEquals("gama_slimmer_normal_to_slim", second.file)
        val rest = second.ended(second.turn)
        assertEquals("gama_idle_slim", rest.file)
        assertEquals(rest.turn, second.turn + 1)
    }

    @Test
    fun theSameSizeAgainStartsNothing() {
        assertEquals(resting.turn, resting.resize(MascotSize.NORMAL).turn)
        val asleep = resting.doze()
        assertEquals(asleep, asleep.resize(MascotSize.NORMAL))
    }

    @Test
    fun sleepingFadesInAndATapWakesHimWithTheClipForIt() {
        val asleep = resting.doze()
        assertEquals("gama_sleeping_normal", asleep.file)
        assertTrue(asleep.fades)

        val waking = asleep.play(Clip.POKED)
        assertEquals(Clip.WELCOME_BACK, waking.playing)
        assertTrue(waking.fades)
        val awake = waking.ended(waking.turn)
        assertEquals(Clip.IDLE, awake.playing)
        assertFalse(awake.fades)

        // Anything else that happens is answered at once.
        assertEquals(Clip.ENTRY_LOGGED, asleep.play(Clip.ENTRY_LOGGED).playing)
        val turning = asleep.resize(MascotSize.SLIM)
        assertTrue(turning.fades)
        assertFalse(turning.ended(turning.turn).fades)
    }

    @Test
    fun heDoesNotDozeOffWhileBusyOrQuiet() {
        val busy = resting.play(Clip.PAYDAY)
        assertEquals(busy, busy.doze())
        val quiet = resting.restIn(Clip.QUIET)
        assertEquals("gama_quiet_normal", quiet.file)
        assertEquals(quiet, quiet.doze())
    }

    @Test
    fun whatHeDoesByHimselfMakesWayAtOnce() {
        val humming = resting.fidget(Clip.HUM)
        assertEquals("gama_hum_normal", humming.file)
        assertEquals(humming, humming.fidget(Clip.STRETCH))
        // Cut short, he is not in the resting pose, so the next one fades in.
        val poked = humming.play(Clip.POKED)
        assertEquals(Clip.POKED, poked.playing)
        assertTrue(poked.fades)
        assertFalse(poked.ended(poked.turn).fades)
        val rest = humming.ended(humming.turn)
        assertEquals(Clip.IDLE, rest.playing)
        assertFalse(rest.fades)
        assertTrue(humming.resize(MascotSize.ROUND).fades)
        // Not for this size, or not resting.
        assertEquals(resting, resting.fidget(Clip.MOTH))
        val busy = resting.play(Clip.PAYDAY)
        assertEquals(busy, busy.fidget(Clip.HUM))
    }

    @Test
    fun quietModeFadesInAndOut() {
        val quiet = resting.restIn(Clip.QUIET)
        assertTrue(quiet.fades)
        assertTrue(quiet.play(Clip.ENTRY_LOGGED).fades)
    }

    @Test
    fun anotherRestStartsOnceHeIsDone() {
        val busy = resting.play(Clip.ENTRY_LOGGED).restIn(Clip.QUIET)
        assertEquals(Clip.ENTRY_LOGGED, busy.playing)
        assertEquals(Clip.QUIET, busy.ended(busy.turn).playing)
        assertEquals(resting, resting.restIn(Clip.IDLE))
    }
}
