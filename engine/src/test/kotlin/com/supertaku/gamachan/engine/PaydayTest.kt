package com.supertaku.gamachan.engine

import com.supertaku.gamachan.engine.PaySchedule.Irregular
import com.supertaku.gamachan.engine.PaySchedule.Monthly
import com.supertaku.gamachan.engine.PaySchedule.Weekly
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PaydayTest {

    private val bank = Account(1, AccountKind.BANK)
    private val salary = Account(2, AccountKind.INCOME)
    private val ledger = Ledger()

    private fun date(month: Int, day: Int, year: Int = 2027) = LocalDate.of(year, month, day)

    /** The next [count] paydays after [from], or fewer if there are no more. */
    private fun Paydays.after(from: LocalDate, count: Int = 1): List<LocalDate> =
        generateSequence(next(ledger, from)) { next(ledger, it.date) }.take(count).map { it.date }.toList()

    private fun receive(on: LocalDate) = ledger.add(on, Event.Income(bank, salary, 20_000_00)).id

    @Test
    fun byDefaultItIsThe15thAndTheLastWorkingDayOfTheMonth() {
        assertEquals(
            listOf(
                date(1, 15), date(1, 29), // the 31st is a Sunday
                date(2, 15), date(2, 26), // the 28th is a Sunday
                date(3, 15), date(3, 31),
                date(4, 15), date(4, 30),
                date(5, 14), date(5, 31), // the 15th is a Saturday
            ),
            Paydays().after(date(1, 1), 10),
        )
    }

    @Test
    fun aMonthWithoutTheDateUsesItsLastDay() {
        val the30th = Paydays(Monthly(setOf(30)))

        assertEquals(listOf(date(2, 29, year = 2028)), the30th.after(date(2, 1, year = 2028)))
        // The last day is the 28th, a Sunday, so it also moves to Friday.
        assertEquals(listOf(date(2, 26)), the30th.after(date(2, 1)))
    }

    @Test
    fun twoDaysThatFallOnTheSameDateAreOnePayday() {
        val paydays = Paydays(Monthly(setOf(30, 31)))

        assertEquals(listOf(date(4, 30), date(5, 28), date(5, 31)), paydays.after(date(4, 1), 3))
    }

    @Test
    fun saturdayMovesToFridayEvenIntoTheMonthBefore() {
        // 1 August 2026 is a Saturday.
        val paydays = Paydays(Monthly(setOf(1)))

        assertEquals(listOf(date(7, 31, year = 2026)), paydays.after(date(7, 2, year = 2026)))
    }

    @Test
    fun sundayMovesToTheFridayBefore() {
        assertEquals(listOf(date(8, 13)), Paydays(Monthly(setOf(15))).after(date(8, 1)))
    }

    @Test
    fun paydayItselfIsNotTheNextPayday() {
        assertEquals(listOf(date(1, 29)), Paydays().after(date(1, 15)))
    }

    @Test
    fun aDateMovedToFridayIsNotOfferedAgainOnOrAfterThatFriday() {
        assertEquals(listOf(date(2, 15)), Paydays().after(date(1, 29)))
        assertEquals(listOf(date(2, 15)), Paydays().after(date(1, 30)))
    }

    @Test
    fun weeklyPayIsEveryWeekOnThatDay() {
        assertEquals(
            listOf(date(1, 8), date(1, 15), date(1, 22)),
            Paydays(Weekly(DayOfWeek.FRIDAY)).after(date(1, 1), 3),
        )
    }

    @Test
    fun weeklyPayOnAWeekendMovesToFriday() {
        assertEquals(
            listOf(date(1, 8), date(1, 15)),
            Paydays(Weekly(DayOfWeek.SATURDAY)).after(date(1, 1), 2),
        )
    }

    @Test
    fun irregularPayUsesTheDatesAsTypedAndCanRunOut() {
        val paydays = Paydays(Irregular(setOf(date(3, 3), date(1, 10)))) // 10 January is a Sunday

        assertEquals(listOf(date(1, 10), date(3, 3)), paydays.after(date(1, 1), 5))
        assertNull(paydays.next(ledger, date(3, 3)))
    }

    @Test
    fun editingOnePaydayLeavesTheOthersAlone() {
        // The key is the scheduled date, the 31st, not the Friday it would have moved to.
        val paydays = Paydays(edits = mapOf(date(1, 31) to date(1, 28)))

        assertEquals(listOf(date(1, 15), date(1, 28), date(2, 15)), paydays.after(date(1, 1), 3))
    }

    @Test
    fun anEditedDateStaysAsTypedEvenOnAWeekend() {
        val paydays = Paydays(edits = mapOf(date(1, 15) to date(1, 16)))

        assertEquals(listOf(date(1, 16), date(1, 29)), paydays.after(date(1, 1), 2))
    }

    @Test
    fun aLatePaydayCanBeMovedToWhenItIsExpected() {
        val paydays = Paydays(edits = mapOf(date(1, 15) to date(1, 20)))

        assertEquals(Payday(scheduled = date(1, 15), date = date(1, 20)), paydays.next(ledger, date(1, 16)))
    }

    @Test
    fun aPaydayFromFarAheadCanBeMovedCloser() {
        val paydays = Paydays(edits = mapOf(date(6, 15) to date(1, 5)))

        assertEquals(listOf(date(1, 5), date(1, 15)), paydays.after(date(1, 1), 2))
    }

    @Test
    fun anEditForADateNoLongerInTheScheduleIsIgnored() {
        val paydays = Paydays(edits = mapOf(date(1, 20) to date(1, 25)))

        assertEquals(listOf(date(1, 15), date(1, 29)), paydays.after(date(1, 1), 2))
    }

    @Test
    fun aPaydayConfirmedEarlyIsPassedOver() {
        val paid = receive(date(1, 13))
        val paydays = Paydays(received = mapOf(date(1, 15) to paid))

        assertEquals(Payday(date(1, 31), date(1, 29)), paydays.next(ledger, date(1, 13)))

        // Deleting the money takes the confirmation back.
        ledger.delete(paid)
        assertEquals(Payday(date(1, 15), date(1, 15)), paydays.next(ledger, date(1, 13)))
    }

    @Test
    fun aConfirmationDatedAfterTodayDoesNotCountYet() {
        val paid = receive(date(1, 14))
        val paydays = Paydays(received = mapOf(date(1, 15) to paid))

        assertEquals(listOf(date(1, 15)), paydays.after(date(1, 13)))
    }

    @Test
    fun manyConfirmedPaydaysAheadAreAllPassedOver() {
        val scheduled = listOf(date(1, 15), date(1, 31), date(2, 15), date(2, 28), date(3, 15), date(3, 31))
        val paydays = Paydays(received = scheduled.associateWith { receive(date(1, 1)) })

        assertEquals(listOf(date(4, 15)), paydays.after(date(1, 1)))
    }

    @Test
    fun daysOfTheMonthMustMakeSense() {
        assertThrows(IllegalArgumentException::class.java) { Monthly(emptySet()) }
        assertThrows(IllegalArgumentException::class.java) { Monthly(setOf(0)) }
        assertThrows(IllegalArgumentException::class.java) { Monthly(setOf(32)) }
    }

    @Test
    fun everyPaydayInARangeIsListedConfirmedOrNot() {
        val paydays = Paydays(received = mapOf(date(1, 15) to receive(date(1, 15))))

        assertEquals(
            listOf(date(1, 15), date(1, 29), date(2, 15)),
            paydays.between(date(1, 1), date(2, 15)).map { it.date },
        )
        assertEquals(emptyList<Payday>(), paydays.between(date(2, 15), date(1, 1)))
    }

    @Test
    fun aPaydayMovedByAWeekendIsFoundByTheDateItIsPaid() {
        // 31 January 2027 is a Sunday, so it is paid on the 29th and still named by the 31st.
        assertEquals(listOf(Payday(date(1, 31), date(1, 29))), Paydays().between(date(1, 16), date(1, 29)))
        assertEquals(emptyList<Payday>(), Paydays().between(date(1, 30), date(2, 14)))
    }

    @Test
    fun anEditedPaydayIsListedByItsNewDate() {
        val paydays = Paydays(edits = mapOf(date(1, 15) to date(2, 1)))

        assertEquals(listOf(date(1, 29), date(2, 1)), paydays.between(date(1, 1), date(2, 10)).map { it.date })
        assertEquals(date(2, 1), paydays.dateOf(date(1, 15)))
        assertEquals(date(1, 29), paydays.dateOf(date(1, 31)))
    }

    @Test
    fun irregularPayListsTheDatesTyped() {
        // 9 January 2027 is a Saturday: a date the owner typed stays as typed.
        val paydays = Paydays(Irregular(setOf(date(3, 6), date(2, 1), date(1, 9))))

        assertEquals(listOf(date(1, 9), date(2, 1)), paydays.between(date(1, 1), date(2, 28)).map { it.date })
    }
}
