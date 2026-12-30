package com.supertaku.gamachan.engine

import com.supertaku.gamachan.engine.Event.BalanceCorrection
import com.supertaku.gamachan.engine.Event.Borrow
import com.supertaku.gamachan.engine.Event.CardCharge
import com.supertaku.gamachan.engine.Event.CardPayment
import com.supertaku.gamachan.engine.Event.CardPurchase
import com.supertaku.gamachan.engine.Event.CardPurchaseForSomeone
import com.supertaku.gamachan.engine.Event.Collect
import com.supertaku.gamachan.engine.Event.Expense
import com.supertaku.gamachan.engine.Event.GiveUpLoan
import com.supertaku.gamachan.engine.Event.Income
import com.supertaku.gamachan.engine.Event.InstallmentPurchase
import com.supertaku.gamachan.engine.Event.Lend
import com.supertaku.gamachan.engine.Event.OpeningBalance
import com.supertaku.gamachan.engine.Event.PaluwaganContribution
import com.supertaku.gamachan.engine.Event.PaluwaganPayout
import com.supertaku.gamachan.engine.Event.Refund
import com.supertaku.gamachan.engine.Event.Repay
import com.supertaku.gamachan.engine.Event.Transfer
import com.supertaku.gamachan.engine.SpendingView.FULL_COST
import com.supertaku.gamachan.engine.SpendingView.MONTHLY_SHARE
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Amounts are in centavos, so 500_00 is 500 pesos. */
class LedgerTest {

    private val cash = Account(1, AccountKind.CASH)
    private val bank = Account(2, AccountKind.BANK)
    private val gcash = Account(3, AccountKind.EWALLET)
    private val card = Account(4, AccountKind.CREDIT_CARD)
    private val ana = Account(5, AccountKind.OWES_ME)
    private val ben = Account(6, AccountKind.I_OWE)
    private val paluwagan = Account(7, AccountKind.PALUWAGAN)
    private val salary = Account(8, AccountKind.INCOME)
    private val food = Account(9, AccountKind.EXPENSE)
    private val gadgets = Account(10, AccountKind.EXPENSE)

    private val ledger = Ledger()
    private val today = LocalDate.of(2026, 11, 15)
    private val november = YearMonth.of(2026, 11)

    // Every change in these tests goes through the next four, so the invariant is checked after each one.

    private fun record(event: Event, date: LocalDate = today) =
        ledger.add(date, event).also { checkInvariant() }

    private fun change(id: Long, event: Event, date: LocalDate = today) =
        ledger.edit(id, date, event).also { checkInvariant() }

    private fun remove(id: Long) {
        ledger.delete(id)
        checkInvariant()
    }

    private fun confirm(item: PlannedItem, on: LocalDate = item.date) =
        ledger.confirm(item, on).also { checkInvariant() }

    // Change in net worth = income - expenses +/- corrections + opening balances.
    private fun checkInvariant() {
        ledger.transactions.forEach { transaction ->
            assertTrue(transaction.postings.size >= 2)
            assertEquals(0L, transaction.postings.sumOf { it.amount })
        }
        val held = balances().filterKeys {
            it.kind in setOf(
                AccountKind.CASH,
                AccountKind.BANK,
                AccountKind.EWALLET,
                AccountKind.CREDIT_CARD,
                AccountKind.OWES_ME,
                AccountKind.I_OWE,
                AccountKind.PALUWAGAN,
            )
        }.values
        val owned = held.filter { it > 0 }.sum()
        val owed = -held.filter { it < 0 }.sum()
        val expenses = total(AccountKind.EXPENSE)
        val corrections = -total(AccountKind.CORRECTION)
        val opening = -total(AccountKind.OPENING_BALANCE)

        assertEquals(owned - owed, ledger.netWorth())
        assertEquals(income() - expenses + corrections + opening, ledger.netWorth())
    }

    private fun balances(): Map<Account, Long> =
        ledger.transactions.flatMap { it.postings }
            .groupBy { it.account }
            .mapValues { (_, postings) -> postings.sumOf { it.amount } }
            .filterValues { it != 0L }

    private fun total(kind: AccountKind) = balances().filterKeys { it.kind == kind }.values.sum()

    private fun income() = -total(AccountKind.INCOME)

    /** Every balance that is not zero, so a stray posting fails the test. */
    private fun assertBalances(vararg expected: Pair<Account, Long>) {
        assertEquals(mapOf(*expected), balances())
        expected.forEach { (account, amount) -> assertEquals(amount, ledger.balance(account)) }
    }

    private fun spent(
        category: Account? = null,
        month: YearMonth = november,
        view: SpendingView = MONTHLY_SHARE,
    ) = ledger.spending(month, view, category)

    private fun monthlyShares(months: Int) = (0 until months).map { spent(month = november.plusMonths(it.toLong())) }

    private fun assertRefused(action: () -> Unit) {
        assertThrows(IllegalArgumentException::class.java) { action() }
    }

    // One test or more for every row of the events table, in its order.

    @Test
    fun expenseFromCashBankOrEwalletLowersTheAccountAndRaisesTheCategory() {
        record(Expense(cash, food, 100_00))
        record(Expense(bank, food, 200_00))
        record(Expense(gcash, food, 300_00))

        assertBalances(cash to -100_00, bank to -200_00, gcash to -300_00, food to 600_00)
        assertEquals(600_00L, spent(food))
        assertEquals(-600_00L, ledger.netWorth())
    }

    @Test
    fun transferMovesMoneyAndSpendsNothing() {
        record(Transfer(bank, cash, 500_00))

        assertBalances(bank to -500_00, cash to 500_00)
        assertEquals(0L, spent())
        assertEquals(0L, ledger.netWorth())
    }

    @Test
    fun transferOrCashInFeeIsASeparateExpenseThatLeavesWithTheTransfer() {
        val transfer = record(Transfer(bank, gcash, 1_000_00, fee = 15_00))

        assertBalances(bank to -1_015_00, gcash to 1_000_00, SystemAccounts.FEES to 15_00)
        assertEquals(15_00L, spent())
        assertEquals(-15_00L, ledger.netWorth())

        remove(transfer.id)
        assertBalances()
    }

    @Test
    fun cardPurchaseRaisesDebtAndSpendingOnThePurchaseDate() {
        record(CardPurchase(card, food, 800_00))

        assertBalances(card to -800_00, food to 800_00)
        assertEquals(800_00L, spent(food))
        assertEquals(800_00L, ledger.owed())
        assertEquals(-800_00L, ledger.netWorth())
    }

    @Test
    fun cardPaymentLowersBankAndDebtAndSpendsNothing() {
        record(OpeningBalance(bank, 5_000_00))
        record(CardPurchase(card, food, 800_00))
        record(CardPayment(bank, card, 800_00))

        assertBalances(bank to 4_200_00, food to 800_00, SystemAccounts.OPENING_BALANCE to -5_000_00)
        assertEquals(800_00L, spent())
        assertEquals(0L, ledger.owed())
        assertEquals(4_200_00L, ledger.netWorth())
    }

    @Test
    fun cardInterestOrFeeRaisesDebtAndExpense() {
        record(CardCharge(card, SystemAccounts.INTEREST, 120_00))

        assertBalances(card to -120_00, SystemAccounts.INTEREST to 120_00)
        assertEquals(120_00L, spent())
        assertEquals(-120_00L, ledger.netWorth())
    }

    @Test
    fun installmentIsFullDebtAndExpenseTodayAndSpreadMonthlyForBudgets() {
        record(InstallmentPurchase(card, gadgets, 12_000_00, months = 12))

        assertBalances(card to -12_000_00, gadgets to 12_000_00)
        assertEquals(-12_000_00L, ledger.netWorth())
        assertEquals(12_000_00L, spent(view = FULL_COST))
        assertEquals(1_000_00L, spent(view = MONTHLY_SHARE))
        assertEquals(1_000_00L, spent(gadgets))
        assertEquals(0L, spent(food))

        assertEquals(0L, spent(month = november.plusMonths(1), view = FULL_COST))
        assertEquals(1_000_00L, spent(month = november.plusMonths(1)))
        assertEquals(0L, spent(month = november.minusMonths(1)))
        assertEquals(0L, spent(month = november.plusMonths(12)))
    }

    @Test
    fun installmentOddCentavosGoToTheLastMonthEvenIntoNextYear() {
        record(InstallmentPurchase(card, gadgets, 100_00, months = 3))

        assertEquals(listOf(33_33L, 33_33L, 33_34L), monthlyShares(3))
    }

    @Test
    fun installmentSmallerThanItsMonthsStillAddsUp() {
        record(InstallmentPurchase(card, gadgets, 2, months = 3))

        assertEquals(listOf(0L, 0L, 2L), monthlyShares(3))
    }

    @Test
    fun installmentCanStartInALaterMonth() {
        record(InstallmentPurchase(card, gadgets, 300_00, months = 3, firstMonth = november.plusMonths(1)))

        assertEquals(listOf(0L, 100_00L, 100_00L, 100_00L), monthlyShares(4))
        assertEquals(300_00L, spent(view = FULL_COST))
    }

    @Test
    fun editingOrDeletingAnInstallmentChangesEveryMonth() {
        val purchase = record(InstallmentPurchase(card, gadgets, 300_00, months = 3))

        change(purchase.id, InstallmentPurchase(card, gadgets, 200_00, months = 2))
        assertEquals(listOf(100_00L, 100_00L, 0L), monthlyShares(3))

        remove(purchase.id)
        assertEquals(listOf(0L, 0L, 0L), monthlyShares(3))
        assertBalances()
    }

    @Test
    fun refundToAnAccountReducesTheOriginalCategory() {
        record(Expense(cash, food, 500_00))
        record(Refund(cash, food, 200_00))

        assertBalances(cash to -300_00, food to 300_00)
        assertEquals(300_00L, spent(food))
        assertEquals(0L, income())
        assertEquals(-300_00L, ledger.netWorth())
    }

    @Test
    fun refundToACardLowersItsDebt() {
        record(CardPurchase(card, food, 500_00))
        record(Refund(card, food, 200_00))

        assertBalances(card to -300_00, food to 300_00)
        assertEquals(300_00L, spent(food))
        assertEquals(300_00L, ledger.owed())
    }

    @Test
    fun borrowingRaisesCashAndDebtAndIsNotIncome() {
        record(Borrow(cash, ben, 1_000_00))

        assertBalances(cash to 1_000_00, ben to -1_000_00)
        assertEquals(0L, income())
        assertEquals(1_000_00L, ledger.owed())
        assertEquals(0L, ledger.netWorth())
    }

    @Test
    fun repayingLowersTheDebtAndAnyExtraIsInterest() {
        record(Borrow(cash, ben, 1_000_00))

        record(ledger.repayment(cash, ben, 400_00, today))
        assertBalances(cash to 600_00, ben to -600_00)
        assertEquals(0L, spent())

        record(ledger.repayment(cash, ben, 700_00, today))
        assertBalances(cash to -100_00, SystemAccounts.INTEREST to 100_00)
        assertEquals(100_00L, spent())
        assertEquals(-100_00L, ledger.netWorth())
    }

    @Test
    fun interestCanBePaidOnItsOwn() {
        record(Borrow(cash, ben, 1_000_00))
        record(Repay(cash, ben, principal = 0, interest = 50_00))

        assertBalances(cash to 950_00, ben to -1_000_00, SystemAccounts.INTEREST to 50_00)
    }

    @Test
    fun lendingLowersCashAndIsNotSpending() {
        record(Lend(cash, ana, 500_00))

        assertBalances(cash to -500_00, ana to 500_00)
        assertEquals(0L, spent())
        assertEquals(0L, ledger.netWorth())
    }

    @Test
    fun collectingRaisesCashAndIsNotIncome() {
        record(Lend(cash, ana, 500_00))
        record(Collect(gcash, ana, 200_00))

        assertBalances(cash to -500_00, gcash to 200_00, ana to 300_00)
        assertEquals(0L, income())
        assertEquals(0L, ledger.netWorth())
    }

    @Test
    fun givingUpOnALoanTurnsItIntoAnExpense() {
        record(Lend(cash, ana, 500_00))
        record(GiveUpLoan(ana, gadgets, 500_00))

        assertBalances(cash to -500_00, gadgets to 500_00)
        assertEquals(500_00L, spent())
        assertEquals(-500_00L, ledger.netWorth())
    }

    @Test
    fun cardPurchaseForSomeoneElseIsNotMySpending() {
        record(CardPurchaseForSomeone(card, ana, 700_00))

        assertBalances(card to -700_00, ana to 700_00)
        assertEquals(0L, spent())
        assertEquals(0L, ledger.netWorth())
    }

    @Test
    fun paluwaganOnlyMovesItsOwnAccountAndMayGoNegative() {
        record(OpeningBalance(cash, 1_000_00))

        record(PaluwaganContribution(cash, paluwagan, 1_000_00))
        assertBalances(paluwagan to 1_000_00, SystemAccounts.OPENING_BALANCE to -1_000_00)

        record(PaluwaganPayout(bank, paluwagan, 5_000_00))
        assertBalances(bank to 5_000_00, paluwagan to -4_000_00, SystemAccounts.OPENING_BALANCE to -1_000_00)
        assertEquals(0L, spent())
        assertEquals(0L, income())
        assertEquals(5_000_00L, ledger.owned())
        assertEquals(4_000_00L, ledger.owed())
        assertEquals(1_000_00L, ledger.netWorth())
    }

    @Test
    fun correctionForMissingMoneyIsDatedUntrackedSpending() {
        record(OpeningBalance(cash, 1_000_00))

        val correction = record(ledger.correction(cash, 850_00, today)!!)

        assertEquals(today, correction.date)
        assertBalances(
            cash to 850_00,
            SystemAccounts.UNTRACKED_SPENDING to 150_00,
            SystemAccounts.OPENING_BALANCE to -1_000_00,
        )
        assertEquals(150_00L, spent())
        assertEquals(850_00L, ledger.netWorth())
        assertNull(ledger.correction(cash, 850_00, today))
    }

    @Test
    fun correctionForExtraMoneyIsNotIncome() {
        record(OpeningBalance(cash, 1_000_00))
        record(ledger.correction(cash, 1_200_00, today)!!)

        assertBalances(
            cash to 1_200_00,
            SystemAccounts.CORRECTION to -200_00,
            SystemAccounts.OPENING_BALANCE to -1_000_00,
        )
        assertEquals(0L, income())
        assertEquals(0L, spent())
        assertEquals(1_200_00L, ledger.netWorth())
    }

    @Test
    fun correctionOnACardThatOwesMoreIsUntrackedSpending() {
        record(OpeningBalance(card, 500_00))
        record(ledger.correction(card, 650_00, today)!!)

        assertEquals(-650_00L, ledger.balance(card))
        assertEquals(150_00L, spent(SystemAccounts.UNTRACKED_SPENDING))
        assertEquals(-650_00L, ledger.netWorth())
    }

    @Test
    fun correctionComparesWithTheBalanceOnItsDate() {
        record(OpeningBalance(cash, 1_000_00))
        record(Expense(cash, food, 100_00), today.plusDays(1))

        assertEquals(BalanceCorrection(cash, -150_00), ledger.correction(cash, 850_00, today))
    }

    @Test
    fun openingBalancesAreNeitherIncomeNorSpending() {
        record(OpeningBalance(cash, 1_000_00))
        record(OpeningBalance(card, 300_00))
        record(OpeningBalance(ben, 200_00))
        record(OpeningBalance(ana, 100_00))
        record(OpeningBalance(paluwagan, -50_00))

        assertBalances(
            cash to 1_000_00,
            card to -300_00,
            ben to -200_00,
            ana to 100_00,
            paluwagan to -50_00,
            SystemAccounts.OPENING_BALANCE to -550_00,
        )
        assertEquals(0L, income())
        assertEquals(0L, spent())
        assertEquals(1_100_00L, ledger.owned())
        assertEquals(550_00L, ledger.owed())
        assertEquals(550_00L, ledger.netWorth())
    }

    @Test
    fun plannedItemHasNoPostingsUntilConfirmed() {
        record(OpeningBalance(bank, 1_000_00))
        val rent = PlannedItem(today.plusDays(10), Expense(bank, food, 500_00))

        assertEquals(1, ledger.transactions.size)
        assertEquals(1_000_00L, ledger.netWorth())

        val paid = confirm(rent, today.plusDays(12))

        assertEquals(today.plusDays(12), paid.date)
        assertBalances(bank to 500_00, food to 500_00, SystemAccounts.OPENING_BALANCE to -1_000_00)
    }

    // Income has no row in the table, but the invariant needs it.
    @Test
    fun incomeRaisesTheAccount() {
        record(Income(bank, salary, 20_000_00))

        assertBalances(bank to 20_000_00, salary to -20_000_00)
        assertEquals(20_000_00L, income())
        assertEquals(0L, spent())
        assertEquals(20_000_00L, ledger.netWorth())
    }

    // Editing, deleting and refusing.

    @Test
    fun editReplacesAllPostingsAndKeepsTheId() {
        val original = record(Transfer(bank, gcash, 1_000_00, fee = 15_00))

        val edited = change(original.id, Expense(cash, food, 50_00))

        assertEquals(original.id, edited.id)
        assertEquals(listOf(edited), ledger.transactions)
        assertBalances(cash to -50_00, food to 50_00)
    }

    @Test
    fun deleteRemovesAllPostings() {
        val first = record(Transfer(bank, gcash, 1_000_00, fee = 15_00))
        val second = record(Expense(cash, food, 50_00))

        remove(first.id)

        assertEquals(listOf(second), ledger.transactions)
        assertBalances(cash to -50_00, food to 50_00)
        assertRefused { ledger.delete(first.id) }
        assertRefused { ledger.edit(first.id, today, Expense(cash, food, 1)) }
    }

    @Test
    fun aRefusedEditKeepsTheOldVersion() {
        record(Lend(cash, ana, 500_00))
        val collect = record(Collect(cash, ana, 200_00))

        assertRefused { ledger.edit(collect.id, today, Collect(cash, ana, 600_00)) }
        assertBalances(cash to -300_00, ana to 300_00)

        // The old 200 is not counted against the new amount.
        change(collect.id, Collect(cash, ana, 500_00))
        assertBalances()
    }

    @Test
    fun aLoanCannotGoPastZero() {
        assertRefused { ledger.add(today, Collect(cash, ana, 1)) }
        record(Lend(cash, ana, 500_00))
        record(Borrow(cash, ben, 500_00))

        assertRefused { ledger.add(today, Collect(cash, ana, 500_01)) }
        assertRefused { ledger.add(today, GiveUpLoan(ana, food, 500_01)) }
        assertRefused { ledger.add(today, Repay(cash, ben, principal = 500_01)) }
        assertRefused { ledger.add(today.minusDays(1), Collect(cash, ana, 1)) }
        assertEquals(2, ledger.transactions.size)
    }

    @Test
    fun repaymentNeedsSomethingOwed() {
        assertRefused { ledger.repayment(cash, ben, 100_00, today) }
    }

    @Test
    fun resavingARepaymentDoesNotPayALaterLoan() {
        record(Borrow(cash, ben, 1_000_00))
        val repayment = record(ledger.repayment(cash, ben, 1_100_00, today))
        record(Borrow(cash, ben, 500_00), today.plusMonths(1))

        assertEquals(repayment.event, ledger.repayment(cash, ben, 1_100_00, today, editing = repayment.id))
    }

    @Test
    fun aBackdatedRepaymentDoesNotPayTheSameDebtTwice() {
        record(Borrow(cash, ben, 1_000_00))
        record(ledger.repayment(cash, ben, 500_00, today.plusDays(10)), today.plusDays(10))

        val backdated = ledger.repayment(cash, ben, 600_00, today.plusDays(5))

        assertEquals(Repay(cash, ben, principal = 500_00, interest = 100_00), backdated)
    }

    @Test
    fun aBackdatedCollectionCannotTakeALoanPastZeroInBetween() {
        record(Lend(cash, ana, 500_00))
        record(Collect(cash, ana, 500_00), today.plusDays(10))
        record(Lend(cash, ana, 500_00), today.plusDays(20))

        assertRefused { ledger.add(today.plusDays(5), Collect(cash, ana, 300_00)) }
    }

    @Test
    fun eventsRefuseWrongAccountsAndAmounts() {
        assertRefused { Expense(card, food, 1) }
        assertRefused { Expense(cash, salary, 1) }
        assertRefused { Expense(cash, food, 0) }
        assertRefused { Expense(cash, food, -1) }
        assertRefused { Transfer(cash, cash, 1) }
        assertRefused { Transfer(cash, bank, 1, fee = -1) }
        assertRefused { InstallmentPurchase(card, food, 100, months = 0) }
        assertRefused { Repay(cash, ben, principal = 0) }
        assertRefused { BalanceCorrection(cash, 0) }
        assertRefused { OpeningBalance(food, 1) }
    }

    @Test
    fun invariantHoldsWhileEveryKindOfEventIsAddedEditedAndDeleted() {
        val events = listOf(
            OpeningBalance(cash, 50_000_00),
            OpeningBalance(card, 1_000_00),
            Income(bank, salary, 30_000_00),
            Expense(cash, food, 100_00),
            Transfer(bank, gcash, 2_000_00, fee = 15_00),
            CardPurchase(card, food, 900_00),
            CardPayment(bank, card, 1_000_00),
            CardCharge(card, SystemAccounts.INTEREST, 35_00),
            InstallmentPurchase(card, gadgets, 10_000_00, months = 3),
            Refund(card, food, 100_00),
            Borrow(cash, ben, 1_000_00),
            Repay(cash, ben, principal = 500_00, interest = 50_00),
            Lend(cash, ana, 2_000_00),
            Collect(cash, ana, 500_00),
            GiveUpLoan(ana, gadgets, 100_00),
            CardPurchaseForSomeone(card, ana, 300_00),
            PaluwaganContribution(cash, paluwagan, 1_000_00),
            PaluwaganPayout(bank, paluwagan, 5_000_00),
            BalanceCorrection(cash, -20_00),
            BalanceCorrection(cash, 40_00),
        )

        val ids = events.map { record(it).id }
        val before = balances()

        // Saving each one again a day later leaves every balance the same.
        ids.zip(events).forEach { (id, event) -> change(id, event, today.plusDays(1)) }
        assertEquals(before, balances())

        ids.forEach { remove(it) }
        assertBalances()
        assertEquals(0L, ledger.netWorth())
    }
}
