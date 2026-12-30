package com.supertaku.gamachan.engine

import com.supertaku.gamachan.engine.Event.Borrow
import com.supertaku.gamachan.engine.Event.CardCharge
import com.supertaku.gamachan.engine.Event.CardPayment
import com.supertaku.gamachan.engine.Event.CardPurchase
import com.supertaku.gamachan.engine.Event.CardPurchaseForSomeone
import com.supertaku.gamachan.engine.Event.Expense
import com.supertaku.gamachan.engine.Event.GiveUpLoan
import com.supertaku.gamachan.engine.Event.InstallmentPurchase
import com.supertaku.gamachan.engine.Event.Lend
import com.supertaku.gamachan.engine.Event.OpeningBalance
import com.supertaku.gamachan.engine.Event.PaluwaganContribution
import com.supertaku.gamachan.engine.Event.Refund
import com.supertaku.gamachan.engine.Event.Repay
import com.supertaku.gamachan.engine.Event.RunningInstallment
import com.supertaku.gamachan.engine.Event.Transfer
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Amounts are in centavos, so 500_00 is 500 pesos. */
class UsualSpendingTest {

    private val bank = Account(1, AccountKind.BANK)
    private val savings = Account(2, AccountKind.BANK)
    private val card = Account(3, AccountKind.CREDIT_CARD)
    private val ana = Account(4, AccountKind.OWES_ME)
    private val ben = Account(5, AccountKind.I_OWE)
    private val paluwagan = Account(6, AccountKind.PALUWAGAN)
    private val food = Account(7, AccountKind.EXPENSE)
    private val bills = Account(8, AccountKind.EXPENSE)
    private val family = Account(9, AccountKind.EXPENSE)

    private val ledger = Ledger()
    private val today = date(2, 1) // the 28 days before it are 4 to 31 January
    private var budget = Budget(spendingAccounts = setOf(bank), fixedCategories = setOf(family))

    private fun date(month: Int, day: Int) = LocalDate.of(2027, month, day)

    private fun record(event: Event, on: LocalDate) = ledger.add(on, event).id

    /** The first record, which is not spending. */
    private fun startRecords(on: LocalDate, amount: Long = 10_000_00) =
        record(OpeningBalance(bank, amount), on)

    private fun spend(amount: Long, on: LocalDate) = record(Expense(bank, food, amount), on)

    private fun usual(on: LocalDate = today) = ledger.usualDailySpending(budget, on)

    private fun lastsUntil(on: LocalDate = today) = ledger.lastsUntil(budget, on)

    @Test
    fun last28DaysWithoutTheHighestDayDividedBy27() {
        startRecords(date(1, 1))
        spend(9_999_00, date(1, 3)) // older than 28 days
        spend(270_00, date(1, 4))
        spend(270_00, date(1, 10))
        spend(600_00, date(1, 20))
        spend(400_00, date(1, 20)) // the highest day is 1,000
        spend(9_999_00, today) // today is not over yet

        // 540 over 27 days. The days with no spending count.
        assertEquals(20_00L, usual())
    }

    @Test
    fun fewerThan28DaysOfRecordsDividesByTheDaysLeft() {
        startRecords(date(1, 22)) // 10 days up to yesterday
        spend(90_00, date(1, 22))
        spend(500_00, date(1, 25))

        assertEquals(10_00L, usual())
    }

    @Test
    fun at28DaysTheDivisorStopsGrowing() {
        startRecords(date(1, 5)) // 27 days
        spend(260_00, date(1, 10))
        spend(999_00, date(1, 11))
        assertEquals(10_00L, usual())

        // One more day makes 28, so the divisor is 27. Older records do not push it higher.
        startRecords(date(1, 4))
        spend(10_00, date(1, 4))
        assertEquals(10_00L, usual())

        startRecords(date(1, 1))
        assertEquals(10_00L, usual())
    }

    @Test
    fun anOldDatedEntryIsNotCountedAsDaysOfRecords() {
        // An installment bought six months ago, entered when the app was set up.
        record(InstallmentPurchase(card, food, 6_000_00, months = 12), LocalDate.of(2026, 8, 1))
        startRecords(date(1, 27))
        budget = budget.copy(recordsSince = date(1, 27)) // 5 days up to yesterday
        spend(100_00, date(1, 28))
        spend(100_00, date(1, 30))
        spend(500_00, date(1, 31))

        assertEquals(50_00L, usual()) // 200 over 4 days
        assertNull(lastsUntil())
    }

    @Test
    fun theDailyFigureRoundsUp() {
        startRecords(date(1, 1))
        spend(100_00, date(1, 10))
        spend(999_00, date(1, 11))

        assertEquals(3_71L, usual())
    }

    @Test
    fun thereIsNothingUsualUntilTwoFullDays() {
        assertNull(usual())

        startRecords(date(1, 31))
        assertNull(usual())

        startRecords(date(1, 30))
        assertEquals(0L, usual())
    }

    @Test
    fun billsFamilyDebtInstallmentsAndGoalsAreNotFlexible() {
        val start = date(1, 28) // 4 days up to yesterday
        startRecords(start, 100_000_00)
        record(Borrow(bank, ben, 5_000_00), start)
        record(Lend(bank, ana, 5_000_00), start)

        // Flexible: 345.
        spend(100_00, date(1, 29))
        record(CardPurchase(card, food, 200_00), date(1, 29))
        record(Transfer(bank, savings, 1_000_00, fee = 15_00), date(1, 29))
        record(ledger.correction(bank, ledger.balance(bank) - 30_00, date(1, 29))!!, date(1, 29))

        // Not flexible.
        val day = date(1, 30)
        val rent = Commitment(PlannedItem(day, Expense(bank, bills, 5_000_00)))
        budget = budget.copy(commitments = listOf(rent.copy(confirmedAs = ledger.confirm(rent.item).id)))
        record(Expense(bank, family, 2_000_00), day)
        record(Repay(bank, ben, principal = 1_000_00, interest = 100_00), day)
        record(InstallmentPurchase(card, food, 6_000_00, months = 6), day)
        record(RunningInstallment(card, food, 4_000_00, 4, YearMonth.of(2027, 1)), day)
        record(InstallmentPurchase(card, food, 900_00, months = 3, endedOn = day), day)
        record(CardCharge(card, SystemAccounts.INTEREST, 300_00), day)
        record(GiveUpLoan(ana, food, 500_00), day)
        record(CardPurchaseForSomeone(card, ana, 700_00), day)
        record(CardPayment(bank, card, 1_000_00), day)
        record(PaluwaganContribution(bank, paluwagan, 1_000_00), day)

        spend(999_00, date(1, 31)) // the highest day

        assertEquals(115_00L, usual()) // 345 over 3 days
    }

    @Test
    fun aRefundLowersItsDayButNeverBelowNothing() {
        startRecords(date(1, 28))
        spend(500_00, date(1, 29))
        record(Refund(bank, food, 200_00), date(1, 29))
        record(Refund(bank, food, 100_00), date(1, 30))
        spend(900_00, date(1, 31))

        assertEquals(100_00L, usual())
    }

    /** 100 spent every day from [first] to yesterday. */
    private fun spendDaily(first: LocalDate) {
        startRecords(first)
        generateSequence(first) { it.plusDays(1) }.takeWhile { it < today }.forEach { spend(100_00, it) }
    }

    @Test
    fun lastsUntilIsHiddenUnder14DaysOfRecords() {
        spendDaily(date(1, 19)) // 13 days

        assertEquals(100_00L, usual())
        assertNull(lastsUntil())
    }

    @Test
    fun lastsUntilIsTodayPlusSafeToSpendOverUsual() {
        spendDaily(date(1, 18)) // 14 days

        // 10,000 - 1,400 spent - 500 cushion = 8,100, which is 81 days at 100 a day.
        assertEquals(100_00L, usual())
        assertEquals(date(4, 23), lastsUntil())
    }

    @Test
    fun roundingTheDailyFigureDoesNotMoveTheDate() {
        startRecords(date(1, 1), 700_00)
        spend(100_00, date(1, 10))
        spend(999_00, date(1, 11))
        record(OpeningBalance(bank, 999_00), date(1, 11))

        // Safe is 100 and usual is 100 over 27 days, so it lasts exactly 27 days.
        assertEquals(date(2, 28), lastsUntil())
    }

    @Test
    fun withNothingSafeToSpendItLastsUntilToday() {
        spendDaily(date(1, 18))
        budget = budget.copy(cushion = 8_600_00)

        assertEquals(today, lastsUntil())
    }

    @Test
    fun lastsUntilIsHiddenWhenShort() {
        spendDaily(date(1, 18))
        budget = budget.copy(cushion = 9_000_00)

        assertNull(lastsUntil())
    }

    @Test
    fun lastsUntilIsHiddenWithNoUsualSpending() {
        startRecords(date(1, 1))

        assertEquals(0L, usual())
        assertNull(lastsUntil())
    }

    @Test
    fun lastsUntilIsHiddenWithNoPaydayAhead() {
        spendDaily(date(1, 18))
        budget = budget.copy(paydays = Paydays(PaySchedule.Irregular(emptySet())))

        assertNull(lastsUntil())
    }
}
