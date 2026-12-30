package com.supertaku.gamachan.history

import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Transaction
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalendarTest {

    private val cash = Account(1, AccountKind.CASH)
    private val bank = Account(2, AccountKind.BANK)
    private val card = Account(3, AccountKind.CREDIT_CARD)
    private val ben = Account(5, AccountKind.I_OWE)
    private val salary = Account(7, AccountKind.INCOME)
    private val food = Account(8, AccountKind.EXPENSE)

    private val january = YearMonth.of(2027, 1)
    private var lastId = 0L

    private fun entry(day: Int, event: Event) = Entry(Transaction(++lastId, january.atDay(day), event))

    @Test
    fun aDaySpendsWhatWentToACategory() {
        val entries = listOf(
            entry(5, Event.Expense(cash, food, 100_00)),
            entry(5, Event.Refund(cash, food, 30_00)),
            entry(5, Event.Transfer(bank, cash, 500_00, fee = 15_00)),
            entry(5, Event.Repay(cash, ben, principal = 200_00, interest = 20_00)),
            // Nothing of these is spending.
            entry(5, Event.Income(bank, salary, 9_000_00)),
            entry(5, Event.CardPayment(bank, card, 300_00)),
            entry(5, Event.Borrow(cash, ben, 400_00)),
            entry(5, Event.BalanceCorrection(cash, -70_00)),
            entry(5, Event.BalanceCorrection(bank, 60_00)),
        )

        assertEquals(105_00L, spentOn(entries))
    }

    @Test
    fun anInstallmentCountsInFullOnTheDayItWasBought() {
        val days = monthDays(
            listOf(
                entry(5, Event.InstallmentPurchase(card, food, 3_000_00, 3)),
                entry(6, Event.RunningInstallment(card, food, 900_00, 3, january)),
            ),
            january,
        )

        assertEquals(3_000_00L, days.spent(january.atDay(5)))
        // What was bought before setup is not spent again, though the day has an entry.
        assertEquals(0L, days.spent(january.atDay(6)))
        assertEquals(3_000_00L, days.total)
    }

    @Test
    fun aMonthHoldsOnlyItsOwnDays() {
        val outside = Entry(Transaction(99, LocalDate.of(2027, 2, 1), Event.Expense(cash, food, 5_00)))

        val days = monthDays(listOf(entry(31, Event.Refund(cash, food, 8_00)), outside), january)

        assertEquals(setOf(january.atDay(31)), days.entries.keys)
        assertEquals(-8_00L, days.total)
    }

    @Test
    fun weeksRunFromSunday() {
        // January 2027 starts on a Friday and ends on a Sunday.
        val weeks = weeksOf(january)
        assertEquals(6, weeks.size)
        assertEquals(List<LocalDate?>(5) { null } + listOf(january.atDay(1), january.atDay(2)), weeks.first())
        assertEquals(listOf<LocalDate?>(january.atDay(31)) + List<LocalDate?>(6) { null }, weeks.last())
        // August 2027 starts on a Sunday.
        assertEquals(LocalDate.of(2027, 8, 1), weeksOf(YearMonth.of(2027, 8)).first().first())
    }

    @Test
    fun theChartStopsAtTodayInTheCurrentMonth() {
        assertEquals(7, chartDays(january, LocalDate.of(2027, 1, 7)).size)
        assertEquals(31, chartDays(january, LocalDate.of(2027, 2, 7)).size)
    }

    @Test
    fun todayIsPickedUntilAnotherDayOrMonthIs() {
        val today = LocalDate.of(2027, 1, 7)

        assertEquals(today, HistoryView(calendar = true).shownDay(today))
        val fifth = LocalDate.of(2027, 1, 5)
        assertEquals(fifth, HistoryView(day = fifth.toEpochDay()).shownDay(today))
        // Another month has nothing picked, and a day of another month is not carried over.
        assertNull(HistoryView(month = "2026-12").shownDay(today))
        assertNull(HistoryView(month = "2026-12", day = fifth.toEpochDay()).shownDay(today))
    }
}
