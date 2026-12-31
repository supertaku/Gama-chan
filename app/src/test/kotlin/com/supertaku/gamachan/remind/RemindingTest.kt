package com.supertaku.gamachan.remind

import com.supertaku.gamachan.R
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemindingTest {

    private val day = LocalDate.of(2027, 1, 10)

    @Test
    fun aBillIsRemindedTheDayBeforeTheDayAndTheDayAfter() {
        val bill = Reminding("Electricity", day)

        assertEquals(listOf(day.minusDays(1), day, day.plusDays(1)), bill.days())
        assertEquals(R.string.reminder_tomorrow, bill.message(day.minusDays(1)))
        assertEquals(R.string.reminder_today, bill.message(day))
        assertEquals(R.string.reminder_overdue, bill.message(day.plusDays(1)))
    }

    @Test
    fun payIsToldOfTheDayBeforeAndAskedAboutAfter() {
        val pay = Reminding("", day, pay = true)

        assertEquals(listOf(day.minusDays(1), day, day.plusDays(1)), pay.days())
        assertEquals(R.string.reminder_pay_tomorrow, pay.message(day.minusDays(1)))
        assertEquals(R.string.reminder_pay_today, pay.message(day))
        assertEquals(R.string.reminder_pay_late, pay.message(day.plusDays(1)))
        assertEquals(listOf(pay), remindersOn(listOf(pay), day))
        assertEquals(emptyList<Reminding>(), remindersOn(listOf(pay), day.minusDays(2)))
    }

    @Test
    fun theNextReminderLeavesOutTheDayThatHasHadItsTurn() {
        val items = listOf(Reminding("Electricity", day), Reminding("Water", day.plusDays(10)))

        assertEquals(day.minusDays(1), nextReminderDay(items, day.minusDays(5), shown = null))
        assertEquals(day, nextReminderDay(items, day.minusDays(1), shown = day.minusDays(1)))
        assertEquals(day.plusDays(9), nextReminderDay(items, day.plusDays(1), shown = day.plusDays(1)))
        assertNull(nextReminderDay(items, day.plusDays(12), shown = null))
    }

    @Test
    fun aBillSaysWhereItsMoneyIs() {
        fun said(kept: Kept) = Reminding("Rent", day, kept = kept, places = "BDO").whereabouts(day)

        assertEquals(R.string.reminder_ready, said(Kept.READY))
        assertEquals(R.string.reminder_not_ready, said(Kept.NOT_READY))
        assertEquals(R.string.reminder_short, said(Kept.SHORT))
        assertNull(said(Kept.NOT_ASKED))
        assertNull(Reminding("Rent", day, kept = Kept.NOT_READY).whereabouts(day.plusDays(1)))
    }

    @Test
    fun whatIsNotReadyIsToldOfThreeDaysBeforeToo() {
        val usual = listOf(day.minusDays(1), day, day.plusDays(1))
        assertEquals(usual, Reminding("Rent", day, kept = Kept.READY).days())
        assertEquals(usual, Reminding("Visa", day).days())
        listOf(Kept.SHORT, Kept.NOT_READY).forEach { kept ->
            val rent = Reminding("Rent", day, kept = kept)
            assertEquals(listOf(day.minusDays(3)) + usual, rent.days())
            assertEquals(R.string.reminder_early, rent.message(day.minusDays(3)))
        }
    }
}
