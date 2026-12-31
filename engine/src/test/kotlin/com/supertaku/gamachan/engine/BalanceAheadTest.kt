package com.supertaku.gamachan.engine

import com.supertaku.gamachan.engine.Event.Borrow
import com.supertaku.gamachan.engine.Event.CardPayment
import com.supertaku.gamachan.engine.Event.CardPurchase
import com.supertaku.gamachan.engine.Event.Expense
import com.supertaku.gamachan.engine.Event.InstallmentPurchase
import com.supertaku.gamachan.engine.Event.OpeningBalance
import com.supertaku.gamachan.engine.Event.Repay
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** Amounts are in centavos, so 500_00 is 500 pesos. */
class BalanceAheadTest {

    private val bank = Account(2, AccountKind.BANK)
    private val savings = Account(3, AccountKind.BANK) // not marked for spending
    private val card = Account(4, AccountKind.CREDIT_CARD)
    private val ben = Account(7, AccountKind.I_OWE)
    private val food = Account(10, AccountKind.EXPENSE)
    private val family = Account(11, AccountKind.EXPENSE)

    private val ledger = Ledger()

    private val today = date(1, 7)
    private val payday = date(1, 15)
    private val end = date(1, 30)

    // Records began today, so there is no usual spending unless a test says otherwise.
    private var budget = Budget(spendingAccounts = setOf(bank), recordsSince = date(1, 7))

    private fun date(month: Int, day: Int) = LocalDate.of(2027, month, day)

    private fun record(event: Event, on: LocalDate = today) = ledger.add(on, event).id

    private fun open(amount: Long, account: Account = bank) = record(OpeningBalance(account, amount), date(1, 1))

    private fun planned(event: Event, due: LocalDate, confirmedAs: Long? = null) =
        Commitment(PlannedItem(due, event), confirmedAs)

    private fun guess(pay: Long = 0, until: LocalDate = end) = ledger.balanceAhead(budget, today, until, payday, pay)

    private fun BalanceAhead.on(date: LocalDate) = days.first { it.date == date }

    @Test
    fun cardGoalsBillsPayAndUsualSpendingAreAllInIt() {
        open(14_000_00)
        // 100 a day for five days: without the highest one, 400 over 5 days is 80 a day.
        (2..6).forEach { record(Expense(bank, food, 100_00), date(1, it)) }
        record(CardPurchase(card, food, 1_500_00))
        budget = budget.copy(
            recordsSince = date(1, 1),
            setAside = listOf(SetAside(bank, 1_000_00), SetAside(savings, 9_000_00)),
            commitments = listOf(
                planned(Expense(bank, food, 5_000_00), date(1, 12)),
                planned(Expense(bank, family, 2_000_00), date(1, 20)),
            ),
        )

        val guess = guess(pay = 10_000_00)

        assertEquals(13_500_00L, guess.money)
        assertEquals(1_500_00L, guess.cards)
        assertEquals(1_000_00L, guess.setAside)
        assertEquals(80_00L, guess.usual)
        assertEquals(24, guess.days.size)
        // More than a usual day was spent today already, so nothing more is taken today.
        assertEquals(11_000_00L, guess.on(today).money)
        assertEquals(5_600_00L, guess.on(date(1, 12)).money)
        assertEquals(15_360_00L, guess.on(payday).money)
        assertEquals(10_000_00L, guess.on(payday).pay)
        assertEquals(12_160_00L, guess.on(end).money)
        assertEquals(AheadDay(date(1, 14), 5_440_00, planned = 0, pay = 0), guess.lowest)
    }

    @Test
    fun beforePaydayItAgreesWithSafeToSpendPlusTheCushion() {
        open(20_000_00)
        record(Borrow(bank, ben, 500_00), date(1, 2))
        record(CardPurchase(card, food, 700_00), date(1, 3))
        record(InstallmentPurchase(card, food, 3_000_00, 3), date(1, 4))
        budget = budget.copy(
            cardDueDays = mapOf(card to 10),
            setAside = listOf(SetAside(bank, 250_00)),
            goalPlans = listOf(GoalPlan(date(1, 13), 100_00)),
            commitments = listOf(
                planned(Expense(bank, food, 1_000_00), date(1, 2)),
                planned(Repay(bank, ben, 400_00, 10_00), date(1, 10)),
                planned(CardPayment(bank, card, 1_700_00), date(1, 10)),
            ),
        )

        val safe = ledger.safeToSpendParts(budget, today)!!
        val guess = guess(pay = 9_000_00)

        assertEquals(safe.left + budget.cushion, guess.on(date(1, 14)).money)
    }

    @Test
    fun installmentSharesOfTheNextPeriodStartOnPayday() {
        open(5_000_00)
        record(InstallmentPurchase(card, food, 3_000_00, 3), date(1, 4))
        budget = budget.copy(cardDueDays = mapOf(card to 20))

        val guess = guess(pay = 1_000_00)

        assertEquals(0L, guess.cards)
        assertEquals(5_000_00L, guess.on(date(1, 14)).money)
        assertEquals(1_000_00L, guess.on(payday).planned)
        assertEquals(1_000_00L, guess.on(payday).unnamed)
        assertEquals(5_000_00L, guess.on(payday).money)
        // The share of the month after is past the end.
        assertEquals(5_000_00L, guess.on(end).money)
    }

    @Test
    fun whatIsOverdueLeavesTodayAndWhatIsPaidIsNotTakenTwice() {
        open(3_000_00)
        val paid = record(Expense(bank, food, 500_00))
        budget = budget.copy(
            commitments = listOf(
                planned(Expense(bank, food, 200_00), date(1, 2)),
                planned(Expense(bank, food, 500_00), date(1, 9), confirmedAs = paid),
                planned(CardPayment(bank, card, 999_00), date(1, 10)),
                planned(Expense(bank, food, 50_00), date(2, 1)),
            ),
        )

        val guess = guess()

        assertEquals(200_00L, guess.on(today).planned)
        assertEquals(2_300_00L, guess.on(today).money)
        assertEquals(2_300_00L, guess.on(end).money)
    }

    @Test
    fun repaymentsNeverTakeMoreThanIsOwed() {
        open(3_000_00)
        record(Borrow(bank, ben, 500_00), date(1, 2))
        budget = budget.copy(
            commitments = listOf(
                planned(Repay(bank, ben, 300_00, 10_00), date(1, 20)),
                planned(Repay(bank, ben, 300_00, 10_00), date(1, 10)),
            ),
        )

        val guess = guess()

        assertEquals(310_00L, guess.on(date(1, 10)).planned)
        assertEquals(210_00L, guess.on(date(1, 20)).planned)
        assertEquals(2_980_00L, guess.on(end).money)
    }

    @Test
    fun payWithNoKnownAmountIsLeftOut() {
        open(1_000_00)

        val guess = guess(pay = 0)

        assertEquals(0L, guess.on(payday).pay)
        assertEquals(1_000_00L, guess.on(payday).money)
        assertEquals(today, guess.lowest.date)
    }
}
