package com.supertaku.gamachan.mascot

import com.supertaku.gamachan.data.confirmPayday
import com.supertaku.gamachan.data.person
import com.supertaku.gamachan.data.updateMascot
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.home.home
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

/** What he says about the day, and in which order things come first. */
@RunWith(RobolectricTestRunner::class)
class MoodTest {

    private lateinit var test: MascotBook

    @After
    fun close() {
        if (::test.isInitialized) test.close()
    }

    private fun mood(today: LocalDate = TODAY) = test.book().let { it.mood(it.home(today), today) }

    private fun day() = mood() as Mood.Day

    /** Usual spending of 20 a day, with [safe] left for the 160 it needs until payday. */
    private fun withSafe(safe: Long) {
        test = MascotBook(cash = 1_020_00 + safe)
        test.usualIsTwenty()
    }

    @Test
    fun theFeelGoesByTheSameMoneyAsHisSize() {
        withSafe(160_00)
        assertEquals(Feel.COMFORTABLE, day().feel)
        test.close()
        withSafe(80_00)
        assertEquals(Feel.FAIR, day().feel)
        test.close()
        withSafe(79_00)
        assertEquals(Feel.TIGHT, day().feel)
    }

    @Test
    fun whileLearningOrWithoutAPaydayItIsNotKnown() {
        test = MascotBook(since = TODAY)
        assertEquals(Feel.UNKNOWN, day().feel)
        test.close()
        test = MascotBook(schedule = PaySchedule.Irregular(emptySet()))
        assertEquals(Feel.UNKNOWN, day().feel)
        // With nothing to measure it against, no amount is called little.
        test.spend(1_00)
        assertFalse(day().little)
    }

    @Test
    fun whatWasSpentTodayIsLittleUpToAUsualDay() {
        withSafe(1_000_00)
        assertEquals(0L, day().spent)
        test.spend(15_00)
        test.spend(5_00, "Bills")
        assertEquals(20_00L, day().spent)
        assertTrue(day().little)
        test.spend(1_00)
        assertFalse(day().little)
        // Money that only moves is not spending, and money back is taken off.
        test.add(Event.Income(test.account("Cash"), test.account("Salary"), 500_00))
        test.add(Event.Refund(test.account("Cash"), test.account("Food"), 6_00))
        assertEquals(15_00L, day().spent)
    }

    @Test
    fun theNextPaymentIsNamedOnlyWhenItIsClose() {
        withSafe(1_000_00)
        assertNull(day().next)
        test.plan("Rent", TODAY.plusDays(7))
        assertNull(day().next)
        test.plan("Internet", TODAY.plusDays(6))
        assertEquals(NextDue("Internet", 6, TODAY.plusDays(6)), day().next)
        test.plan("Kuryente", TODAY.plusDays(1))
        assertEquals(NextDue("Kuryente", 1, TODAY.plusDays(1)), day().next)
    }

    @Test
    fun severalPaymentsSoonComeBeforeTheDayAndOverdueOnesBeforeThose() {
        withSafe(1_000_00)
        test.plan("Kuryente", TODAY)
        assertTrue(mood() is Mood.Day)
        test.plan("Internet", TODAY.plusDays(4))
        assertTrue(mood() is Mood.Day)
        test.plan("Tubig", TODAY.plusDays(3))
        assertEquals(Mood.BillsSoon(2, TODAY.plusDays(3)), mood())
        test.plan("Upa", TODAY.minusDays(1))
        assertEquals(Mood.Overdue(1, "Upa"), mood())
        test.plan("Load", TODAY.minusDays(2))
        assertEquals(Mood.Overdue(2, null), mood())
    }

    @Test
    fun moneyToGetReadyComesBeforeTheBills() {
        test = MascotBook(cash = 100_00)
        test.plan("Upa", TODAY.minusDays(1))
        // Only the cushion is touched, so nothing is lacking.
        assertEquals(Mood.Overdue(1, "Upa"), mood())
        test.plan("Tubig", TODAY.plusDays(1))
        assertEquals(Mood.GetReady(LocalDate.of(2027, 1, 15)), mood())
    }

    @Test
    fun quietModeTakesTheUsualLineAwayAndAPaydayStillShows() {
        test = MascotBook(cash = 100_00)
        test.store.updateMascot(TODAY)
        val second = LocalDate.of(2027, 1, 29)
        assertEquals(Mood.PayExpected(today = true), mood(second))
        // Four days later the pay is no longer asked about.
        assertEquals(Mood.PayExpected(today = false), mood(second.plusDays(3)))
        assertEquals(Mood.Quiet, mood(second.plusDays(4)))
        assertNull(Mood.Quiet.clip(jokes = false))
    }

    @Test
    fun aPaydayIsAskedAboutUntilItIsConfirmed() {
        withSafe(1_000_00)
        assertEquals(Mood.PayExpected(today = true), mood(PAYDAY))
        val pay = Event.Income(test.account("Cash"), test.account("Salary"), 9_000_00)
        test.store.confirmPayday(PAYDAY, PAYDAY, pay, "Salary", today = PAYDAY)
        assertTrue(mood(PAYDAY) is Mood.Day)
    }

    @Test
    fun aDayWithFamilyHealthOrDebtIsSerious() {
        withSafe(1_000_00)
        test.spend(10_00, "Fun")
        assertFalse(day().serious)
        test.plan("Padala", TODAY.plusDays(2), category = "Family")
        assertTrue(day().serious)
        test.close()

        withSafe(1_000_00)
        test.spend(10_00, "Health")
        assertTrue(day().serious)
        test.close()

        withSafe(1_000_00)
        test.add(Event.Borrow(test.account("Cash"), test.store.person(AccountKind.I_OWE, "Ben"), 50_00))
        assertTrue(day().serious)
    }

    @Test
    fun theClipFollowsTheMood() {
        fun day(feel: Feel, serious: Boolean = false) = Mood.Day(feel, 0, true, null, serious)

        assertEquals(Clip.COMFORTABLE, day(Feel.COMFORTABLE).clip(jokes = true))
        assertEquals(Clip.MORNING, greeting(Clip.LOOK_AROUND, hour = 6))
        assertEquals(Clip.DROWSY, greeting(Clip.COMFORTABLE, hour = 23))
        assertEquals(Clip.LOOK_AROUND, greeting(Clip.LOOK_AROUND, hour = 12))
        // What needs his care comes first at any hour.
        assertEquals(Clip.BILL_DUE, greeting(Clip.BILL_DUE, hour = 6))
        assertEquals(Clip.LOOK_AROUND, day(Feel.COMFORTABLE).clip(jokes = false))
        assertEquals(Clip.LOOK_AROUND, day(Feel.COMFORTABLE, serious = true).clip(jokes = true))
        assertEquals(Clip.LOOK_AROUND, day(Feel.FAIR).clip(jokes = true))
        assertEquals(Clip.CAREFUL, day(Feel.TIGHT).clip(jokes = true))
        assertEquals(Clip.CAREFUL, Mood.GetReady(TODAY).clip(jokes = true))
        assertEquals(Clip.BILL_DUE, Mood.BillsSoon(2, TODAY).clip(jokes = true))
        assertEquals(Clip.BILL_DUE, Mood.Overdue(1, "Upa").clip(jokes = true))
        assertEquals(Clip.LOOK_AROUND, Mood.PayExpected(true).clip(jokes = true))
    }
}
