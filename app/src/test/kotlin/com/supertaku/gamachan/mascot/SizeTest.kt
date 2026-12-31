package com.supertaku.gamachan.mascot

import com.supertaku.gamachan.data.muteJokes
import com.supertaku.gamachan.data.updateMascot
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.mascot.MascotBook.Companion.PAYDAY
import com.supertaku.gamachan.mascot.MascotBook.Companion.TODAY
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** His size, one step a day, and quiet mode. */
@RunWith(RobolectricTestRunner::class)
class SizeTest {

    private var made: MascotBook? = null

    private fun open(
        cash: Long,
        since: LocalDate = TODAY.minusDays(14),
        schedule: PaySchedule = PaySchedule.DEFAULT,
    ) = MascotBook(cash, since, schedule).also { made = it }

    @After
    fun close() {
        made?.close()
    }

    /** [safe] is what is safe to spend, against 160 that the usual spending needs until payday. */
    private fun reachWith(safe: Long): Reach {
        val test = open(cash = 1_020_00 + safe)
        test.usualIsTwenty()
        return test.book().reach(TODAY).also { close() }
    }

    @Test
    fun enoughUntilPaydayIsRoundHalfIsNormalAndLessIsSlim() {
        assertEquals(Reach.Share(125, PAYDAY), reachWith(200_00))
        assertEquals(MascotSize.ROUND, reachWith(160_00).size)
        assertEquals(Reach.Share(99, PAYDAY), reachWith(159_99))
        assertEquals(MascotSize.NORMAL, reachWith(159_99).size)
        assertEquals(MascotSize.NORMAL, reachWith(80_00).size)
        assertEquals(Reach.Share(49, PAYDAY), reachWith(79_99))
        assertEquals(MascotSize.SLIM, reachWith(79_99).size)
        assertEquals(MascotSize.SLIM, reachWith(0).size)
        assertEquals(Reach.Short(PAYDAY), reachWith(-1))
        assertEquals(MascotSize.SLIM, reachWith(-1).size)
    }

    @Test
    fun withNoUsualSpendingAnythingLasts() {
        assertEquals(Reach.Share(100, PAYDAY), open(cash = 501_00).book().reach(TODAY))
        close()
        assertEquals(Reach.Share(0, PAYDAY), open(cash = 500_00).book().reach(TODAY))
    }

    @Test
    fun theFirstFourteenDaysAreNormalEvenWhenShort() {
        val test = open(cash = 100_00, since = TODAY.minusDays(13))
        assertEquals(Reach.Learning(14), test.book().reach(TODAY))
        assertEquals(MascotSize.NORMAL, test.book().reach(TODAY).size)
        assertEquals(MascotSize.SLIM, test.book().reach(TODAY.plusDays(1)).size)

        test.store.updateMascot(TODAY)
        assertEquals(MascotSize.NORMAL, test.book().settings.mascot.size)
    }

    @Test
    fun withNoMoneyYetHeStaysAsHeIs() {
        val test = open(cash = 0)
        test.plan("Upa", TODAY.plusDays(1))
        assertEquals(Reach.NoPayday, test.book().reach(TODAY))
        assertNull(test.book().remembered(TODAY).shortSince)
    }

    @Test
    fun withNoPaydayAheadHeStaysAsHeIs() {
        val test = open(cash = 5_000_00, schedule = PaySchedule.Irregular(emptySet()))
        assertEquals(Reach.NoPayday, test.book().reach(TODAY))
        assertNull(test.book().reach(TODAY).size)
        val slim = MascotMemory(MascotSize.SLIM)
        assertEquals(slim, slim.stepped(null, TODAY))
    }

    @Test
    fun heChangesOneStepADay() {
        val slim = MascotMemory(MascotSize.SLIM, sizedOn = TODAY.minusDays(1))

        val first = slim.stepped(MascotSize.ROUND, TODAY)
        assertEquals(MascotMemory(MascotSize.NORMAL, sizedOn = TODAY), first)
        // Whatever happens later that day, up or down.
        assertEquals(first, first.stepped(MascotSize.ROUND, TODAY))
        assertEquals(first, first.stepped(MascotSize.SLIM, TODAY))

        val second = first.stepped(MascotSize.ROUND, TODAY.plusDays(1))
        assertEquals(MascotMemory(MascotSize.ROUND, sizedOn = TODAY.plusDays(1)), second)
        assertEquals(second, second.stepped(MascotSize.ROUND, TODAY.plusDays(9)))
        // A day of no change does not use up a step.
        assertEquals(MascotSize.NORMAL, second.stepped(MascotSize.SLIM, TODAY.plusDays(9)).size)
    }

    @Test
    fun theStepIsSavedAndLookingAgainChangesNothing() {
        val test = open(cash = 5_000_00)
        test.usualIsTwenty()

        test.store.updateMascot(TODAY)
        assertEquals(MascotMemory(MascotSize.ROUND, sizedOn = TODAY), test.store.settings().mascot)

        // Nearly everything is spent the same day. He is still round until tomorrow, and then normal.
        test.spend(3_900_00)
        test.store.updateMascot(TODAY)
        assertEquals(MascotSize.ROUND, test.store.settings().mascot.size)
        test.store.updateMascot(TODAY.plusDays(1))
        assertEquals(MascotMemory(MascotSize.NORMAL, TODAY.plusDays(1)), test.store.settings().mascot)
        test.store.updateMascot(TODAY.plusDays(2))
        assertEquals(MascotSize.SLIM, test.store.settings().mascot.size)
    }

    @Test
    fun quietModeStartsAfterTwoPaydaysBelowZeroAndEndsWithThem() {
        val test = open(cash = 100_00)
        test.store.updateMascot(TODAY)
        assertEquals(TODAY, test.store.settings().mascot.shortSince)

        // Paydays are the 15th and, as the 31st is a Sunday, the 29th.
        assertFalse(test.book().isQuiet(PAYDAY))
        assertFalse(test.book().isQuiet(LocalDate.of(2027, 1, 28)))
        assertTrue(test.book().mayJoke(LocalDate.of(2027, 1, 28)))
        val second = LocalDate.of(2027, 1, 29)
        assertTrue(test.book().isQuiet(second))
        assertFalse(test.book().mayJoke(second))
        // The day it began is kept.
        test.store.updateMascot(second)
        assertEquals(TODAY, test.store.settings().mascot.shortSince)

        test.add(Event.Income(test.account("Cash"), test.account("Salary"), 9_000_00), second)
        assertFalse(test.book().isQuiet(second))
        test.store.updateMascot(second)
        assertNull(test.store.settings().mascot.shortSince)
    }

    @Test
    fun aDayStillToComeIsNotTakenForTheStart() {
        val test = open(cash = 100_00)
        test.store.updateMascot(TODAY.plusDays(90))
        test.store.updateMascot(TODAY)
        assertEquals(TODAY, test.store.settings().mascot.shortSince)
    }

    @Test
    fun mutingChangesOnlyTheJokes() {
        val test = open(cash = 100_00)
        test.store.muteJokes(true)
        assertFalse(test.book().mayJoke(TODAY))
        assertEquals(MascotMemory(), test.store.settings().mascot)
        test.store.muteJokes(false)
        assertTrue(test.book().mayJoke(TODAY))
    }
}
