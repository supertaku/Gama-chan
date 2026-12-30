package com.supertaku.gamachan.engine

import com.supertaku.gamachan.engine.Event.Borrow
import com.supertaku.gamachan.engine.Event.CardCharge
import com.supertaku.gamachan.engine.Event.CardPayment
import com.supertaku.gamachan.engine.Event.CardPurchase
import com.supertaku.gamachan.engine.Event.CardPurchaseForSomeone
import com.supertaku.gamachan.engine.Event.Collect
import com.supertaku.gamachan.engine.Event.Expense
import com.supertaku.gamachan.engine.Event.Income
import com.supertaku.gamachan.engine.Event.InstallmentPurchase
import com.supertaku.gamachan.engine.Event.Lend
import com.supertaku.gamachan.engine.Event.OpeningBalance
import com.supertaku.gamachan.engine.Event.Refund
import com.supertaku.gamachan.engine.Event.Repay
import com.supertaku.gamachan.engine.Event.RunningInstallment
import com.supertaku.gamachan.engine.Event.Transfer
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Amounts are in centavos, so 500_00 is 500 pesos. */
class SafeToSpendTest {

    private val cash = Account(1, AccountKind.CASH)
    private val bank = Account(2, AccountKind.BANK)
    private val savings = Account(3, AccountKind.BANK) // not marked for spending
    private val card = Account(4, AccountKind.CREDIT_CARD)
    private val otherCard = Account(5, AccountKind.CREDIT_CARD)
    private val ana = Account(6, AccountKind.OWES_ME)
    private val ben = Account(7, AccountKind.I_OWE)
    private val salary = Account(9, AccountKind.INCOME)
    private val bills = Account(10, AccountKind.EXPENSE)
    private val family = Account(11, AccountKind.EXPENSE)
    private val gadgets = Account(12, AccountKind.EXPENSE)

    private val ledger = Ledger()

    // Eight days before the payday on Friday 15 January.
    private val today = date(1, 7)
    private val payday = date(1, 15)
    private var budget = Budget(spendingAccounts = setOf(cash, bank))

    private fun date(month: Int, day: Int, year: Int = 2027) = LocalDate.of(year, month, day)

    private fun record(event: Event, on: LocalDate = today) = ledger.add(on, event).id

    private fun open(amount: Long, account: Account = bank) =
        record(OpeningBalance(account, amount), date(1, 1))

    private fun planned(event: Event, due: LocalDate = date(1, 12)) = Commitment(PlannedItem(due, event))

    private fun bill(amount: Long, due: LocalDate = date(1, 12)) = planned(Expense(bank, bills, amount), due)

    private fun commit(vararg commitments: Commitment) {
        budget = budget.copy(commitments = commitments.toList())
    }

    private fun result(on: LocalDate = today) = ledger.safeToSpend(budget, on)

    private fun assertSafe(amount: Long, on: LocalDate = today) =
        assertEquals(amount, (result(on) as SafeToSpend.Enough).amount)

    @Test
    fun theWorkedExample() {
        open(14_000_00)
        record(CardPurchase(card, gadgets, 1_500_00))
        commit(bill(5_000_00), planned(Expense(bank, family, 2_000_00)))
        budget = budget.copy(setAside = listOf(SetAside(bank, 1_000_00)))

        assertEquals(SafeToSpend.Enough(amount = 4_000_00, perDay = 500_00, days = 8, payday = payday), result())
    }

    @Test
    fun onlyAccountsForSpendingAreCounted() {
        open(1_000_00)
        open(5_000_00, savings)
        record(Expense(cash, bills, 100_00)) // cash is now 100 below zero

        assertSafe(400_00)
    }

    @Test
    fun moneyOwedToMeAndIncomeNotYetReceivedAreNotCounted() {
        open(1_000_00)
        record(Lend(bank, ana, 300_00))
        record(Income(bank, salary, 20_000_00), date(1, 8))
        commit(planned(Income(bank, salary, 20_000_00)), planned(Collect(bank, ana, 300_00)))

        assertSafe(200_00)
    }

    @Test
    fun billsFamilySupportAndDebtRepaymentsAreTakenOff() {
        open(20_000_00)
        record(OpeningBalance(ben, 300_00))
        commit(
            bill(1_000_00),
            planned(Expense(bank, family, 2_000_00)),
            planned(Repay(bank, ben, principal = 300_00, interest = 50_00)),
            planned(CardCharge(card, bills, 250_00)),
        )

        assertSafe(20_000_00 - 3_600_00 - 500_00)
    }

    @Test
    fun overdueAndDueBeforePaydayCountButDueOnPaydayDoesNot() {
        open(10_000_00)
        commit(
            bill(100_00, due = date(12, 1, year = 2026)),
            bill(200_00, due = date(1, 14)),
            bill(400_00, due = payday),
        )

        assertSafe(9_200_00)
    }

    @Test
    fun plannedThingsThatAreNotCommitmentsChangeNothing() {
        open(10_000_00)
        record(CardPurchase(card, gadgets, 1_000_00))
        commit(
            // The debt it would pay is already taken off.
            planned(CardPayment(bank, card, 1_000_00)),
            planned(Transfer(bank, savings, 500_00)),
            planned(Lend(bank, ana, 500_00)),
            planned(Borrow(bank, ben, 500_00)),
        )

        assertSafe(8_500_00)
    }

    @Test
    fun aPaidBillIsCountedOnce() {
        open(10_000_00)
        val rent = bill(5_000_00)
        commit(rent)
        assertSafe(4_500_00)

        val paid = ledger.confirm(rent.item, today).id
        commit(rent.copy(confirmedAs = paid))
        assertSafe(4_500_00)

        // Deleting the payment brings the bill back.
        ledger.delete(paid)
        assertSafe(4_500_00)
    }

    @Test
    fun aBillChargedToACardIsOnlyCardDebt() {
        open(10_000_00)
        val phone = planned(CardPurchase(card, bills, 5_000_00))
        commit(phone)
        assertSafe(4_500_00)

        commit(phone.copy(confirmedAs = ledger.confirm(phone.item, today).id))
        assertSafe(4_500_00)

        record(CardPayment(bank, card, 5_000_00))
        assertSafe(4_500_00)
    }

    @Test
    fun aBillPlannedFromTheBankButChargedToACardIsStillCountedOnce() {
        open(10_000_00)
        val charged = record(CardPurchase(card, bills, 5_000_00))
        commit(bill(5_000_00).copy(confirmedAs = charged))

        assertSafe(4_500_00)
    }

    @Test
    fun aPaymentDatedAfterTodayDoesNotSettleTheBillYet() {
        open(10_000_00)
        val later = record(Expense(bank, bills, 5_000_00), date(1, 9))
        commit(bill(5_000_00).copy(confirmedAs = later))

        assertSafe(4_500_00)
    }

    @Test
    fun normalCardDebtIsTakenOffInFullRightAway() {
        open(10_000_00)
        record(CardPurchase(card, gadgets, 1_500_00))
        record(CardPurchaseForSomeone(card, ana, 700_00))
        record(CardCharge(card, SystemAccounts.INTEREST, 100_00))

        assertSafe(10_000_00 - 2_300_00 - 500_00)

        record(Refund(card, gadgets, 400_00))
        assertSafe(10_000_00 - 1_900_00 - 500_00)
    }

    // 12,000 over 12 months, bought on 5 January.
    private fun buyOnInstallment(dueDay: Int?) {
        record(InstallmentPurchase(card, gadgets, 12_000_00, months = 12), date(1, 5))
        if (dueDay != null) budget = budget.copy(cardDueDays = mapOf(card to dueDay))
    }

    @Test
    fun onlyTheInstallmentShareDueBeforePaydayIsTakenOff() {
        open(10_000_00)
        buyOnInstallment(dueDay = 10)

        assertSafe(10_000_00 - 1_000_00 - 500_00)
    }

    @Test
    fun aShareDueOnOrAfterPaydayIsNotTakenOffYet() {
        open(10_000_00)
        buyOnInstallment(dueDay = 15)
        assertSafe(9_500_00)

        budget = budget.copy(cardDueDays = mapOf(card to 20))
        assertSafe(9_500_00)
    }

    @Test
    fun unpaidSharesStayCountedUntilPaid() {
        open(10_000_00)
        buyOnInstallment(dueDay = 10)
        val march = date(3, 10) // payday is 15 March, so three shares are due

        assertSafe(10_000_00 - 3_000_00 - 500_00, on = march)

        record(CardPayment(bank, card, 2_000_00), date(2, 9))
        assertSafe(8_000_00 - 1_000_00 - 500_00, on = march)
    }

    @Test
    fun aDueDayBeforeThePurchaseStartsTheNextMonth() {
        open(10_000_00)
        buyOnInstallment(dueDay = 3)

        assertSafe(9_500_00)
        // Next payday is 15 February, so the share due 3 February counts.
        assertSafe(8_500_00, on = date(1, 30))
    }

    @Test
    fun aCardWithNoDueDayIsDueOnThe1st() {
        open(10_000_00)
        buyOnInstallment(dueDay = null)

        assertSafe(9_500_00)
        assertSafe(8_500_00, on = date(1, 30))
    }

    @Test
    fun aDueDayPastTheEndOfTheMonthUsesItsLastDay() {
        open(10_000_00)
        record(InstallmentPurchase(card, gadgets, 300_00, months = 3), date(1, 5))
        budget = budget.copy(cardDueDays = mapOf(card to 31))

        // 31 January and 28 February are due before the 15 March payday.
        assertSafe(10_000_00 - 200_00 - 500_00, on = date(3, 1))
    }

    @Test
    fun anInstallmentThatStartsLaterIsNotTakenOffEarly() {
        open(10_000_00)
        record(InstallmentPurchase(card, gadgets, 300_00, months = 3, firstMonth = YearMonth.of(2027, 3)))

        assertSafe(9_500_00)
    }

    @Test
    fun normalPurchasesSharesAndPaymentsOnOneCardAreCountedOnce() {
        open(10_000_00)
        buyOnInstallment(dueDay = 10)
        record(CardPurchase(card, bills, 1_500_00))
        record(CardPayment(bank, card, 2_000_00))

        // 2,500 was due (1,000 share and 1,500 purchase), and 2,000 of it is paid.
        assertSafe(8_000_00 - 500_00 - 500_00)
    }

    @Test
    fun aCardPaidAheadDoesNotPayForAnotherCard() {
        open(10_000_00)
        record(CardPurchase(card, bills, 100_00))
        record(CardPayment(bank, card, 300_00))
        record(CardPurchase(otherCard, bills, 500_00))

        assertSafe(9_700_00 - 500_00 - 500_00)
    }

    // Installments already running at setup.

    private fun running(amount: Long, months: Int, on: LocalDate = today, endedOn: LocalDate? = null) =
        record(RunningInstallment(card, gadgets, amount, months, YearMonth.of(2027, 1), endedOn), on)

    private fun dueOn(day: Int) {
        budget = budget.copy(cardDueDays = mapOf(card to day))
    }

    @Test
    fun onlyTheRunningShareDueBeforePaydayIsTakenOff() {
        open(20_000_00)
        budget = budget.copy(cushion = 0)
        dueOn(10)
        running(8_000_00, months = 8)

        assertSafe(19_000_00)
        // Payday is 15 February, so the February share counts too.
        assertSafe(18_000_00, on = date(1, 30))
    }

    @Test
    fun aRunningShareWhoseDueDayPassedBeforeSetUpIsOverdue() {
        open(20_000_00)
        dueOn(10)
        running(8_000_00, months = 8, on = date(1, 12))

        assertSafe(20_000_00 - 1_000_00 - 500_00, on = date(1, 12))
    }

    @Test
    fun runningOddCentavosAreInTheLastShare() {
        open(10_000_00)
        dueOn(10)
        running(100_00, months = 3)

        // Two shares are due by the February payday, and all three by the March one.
        assertSafe(9_500_00 - 66_66, on = date(2, 1))
        assertSafe(9_500_00 - 100_00, on = date(3, 1))
    }

    @Test
    fun aRunningInstallmentAddsUpWithPurchasesAndPayments() {
        open(20_000_00)
        dueOn(10)
        running(8_000_00, months = 8)
        record(CardPurchase(card, bills, 1_500_00))
        record(CardPayment(bank, card, 2_000_00))

        // 2,500 was due and 2,000 of it is paid.
        assertSafe(18_000_00 - 500_00 - 500_00)
    }

    // Installments that end early.

    // 12,000 over 12 months from 5 January, then [settledBy], then a 1,500 purchase.
    private fun endedThenBought(settledBy: Event, endedOn: LocalDate?) {
        open(20_000_00)
        dueOn(10)
        record(InstallmentPurchase(card, gadgets, 12_000_00, months = 12, endedOn = endedOn), date(1, 5))
        record(settledBy, date(1, 6))
        record(CardPurchase(card, gadgets, 1_500_00))
    }

    @Test
    fun afterARefundAndAnEndDateANewPurchaseIsTakenOffInFull() {
        endedThenBought(Refund(card, gadgets, 12_000_00), endedOn = date(1, 6))

        assertSafe(20_000_00 - 1_500_00 - 500_00)
    }

    @Test
    fun afterAPayOffAndAnEndDateANewPurchaseIsTakenOffInFull() {
        endedThenBought(CardPayment(bank, card, 12_000_00), endedOn = date(1, 6))

        assertSafe(8_000_00 - 1_500_00 - 500_00)
    }

    @Test
    fun withNoEndDateARefundStillLeavesTheLaterSharesExpected() {
        endedThenBought(Refund(card, gadgets, 12_000_00), endedOn = null)

        assertSafe(20_000_00 - 500_00)
    }

    @Test
    fun nothingChangesBeforeTheEndDateAndThenAllThatIsOwedIsDue() {
        open(20_000_00)
        dueOn(10)
        record(InstallmentPurchase(card, gadgets, 12_000_00, months = 12, endedOn = date(1, 12)), date(1, 5))

        assertSafe(20_000_00 - 1_000_00 - 500_00, on = date(1, 11))
        assertSafe(20_000_00 - 12_000_00 - 500_00, on = date(1, 12))
    }

    @Test
    fun aRunningInstallmentCanEndEarlyToo() {
        open(20_000_00)
        dueOn(10)
        running(8_000_00, months = 8, endedOn = today)

        assertSafe(20_000_00 - 8_000_00 - 500_00)
    }

    @Test
    fun endingOneInstallmentLeavesTheOthersAsTheyWere() {
        open(20_000_00)
        dueOn(10)
        running(8_000_00, months = 8, endedOn = today)
        record(InstallmentPurchase(card, gadgets, 3_000_00, months = 3))

        assertSafe(20_000_00 - 8_000_00 - 1_000_00 - 500_00)
    }

    // Planned repayments.

    private fun repayPlan(amount: Long, lender: Account = ben, interest: Long = 0, due: LocalDate = date(1, 12)) =
        planned(Repay(bank, lender, principal = amount, interest = interest), due)

    @Test
    fun aPartPaymentMadeEarlyIsNotTakenOffAgain() {
        open(10_000_00)
        record(OpeningBalance(ben, 1_000_00))
        commit(repayPlan(1_000_00))
        assertSafe(10_000_00 - 1_000_00 - 500_00)

        record(Repay(bank, ben, principal = 400_00))
        assertSafe(9_600_00 - 600_00 - 500_00)

        record(Repay(bank, ben, principal = 600_00))
        assertSafe(9_000_00 - 500_00)
    }

    @Test
    fun allPlansForOneLenderTogetherStopAtWhatIsOwed() {
        val carl = Account(13, AccountKind.I_OWE)
        open(10_000_00)
        record(OpeningBalance(ben, 1_000_00))
        record(OpeningBalance(carl, 300_00))
        commit(
            repayPlan(700_00),
            repayPlan(700_00),
            repayPlan(500_00, lender = carl),
            // Due on payday, so it is neither counted nor uses up what is owed.
            repayPlan(900_00, due = payday),
        )

        assertSafe(10_000_00 - 1_000_00 - 300_00 - 500_00)
    }

    @Test
    fun plannedInterestIsTakenOffEvenWhenLessPrincipalIsOwed() {
        open(10_000_00)
        record(OpeningBalance(ben, 100_00))
        commit(repayPlan(1_000_00, interest = 50_00), repayPlan(0, interest = 20_00))

        assertSafe(10_000_00 - 100_00 - 70_00 - 500_00)
    }

    @Test
    fun goalMoneyAndGoalPlansBeforePaydayAreBothTakenOff() {
        open(10_000_00)
        budget = budget.copy(
            setAside = listOf(SetAside(bank, 1_000_00)),
            goalPlans = listOf(
                GoalPlan(date(1, 2), 200_00),
                GoalPlan(date(1, 10), 300_00),
                GoalPlan(payday, 700_00),
            ),
        )

        assertSafe(10_000_00 - 1_000_00 - 500_00 - 500_00)
    }

    @Test
    fun goalMoneyKeptOutsideTheSpendingAccountsIsNotTakenOffTwice() {
        open(10_000_00)
        record(Transfer(bank, savings, 3_000_00))
        budget = budget.copy(setAside = listOf(SetAside(savings, 3_000_00)))

        assertSafe(6_500_00)
    }

    @Test
    fun theCushionIs500UnlessChanged() {
        open(1_000_00)
        assertSafe(500_00)

        budget = budget.copy(cushion = 0)
        assertSafe(1_000_00)

        budget = budget.copy(cushion = 800_00)
        assertSafe(200_00)
    }

    @Test
    fun exactlyZeroIsNotShort() {
        open(500_00)

        assertEquals(SafeToSpend.Enough(amount = 0, perDay = 0, days = 8, payday = payday), result())
    }

    @Test
    fun belowZeroSaysHowMuchIsShortInsteadOfADailyAmount() {
        open(1_000_00)
        commit(bill(3_000_00))

        assertEquals(SafeToSpend.Short(amount = 2_500_00, payday = payday), result())
    }

    @Test
    fun perDayRoundsDown() {
        open(600_01)

        assertEquals(SafeToSpend.Enough(amount = 100_01, perDay = 12_50, days = 8, payday = payday), result())
    }

    @Test
    fun theDayBeforePaydayIsOneDay() {
        open(1_000_00)

        assertEquals(
            SafeToSpend.Enough(amount = 500_00, perDay = 500_00, days = 1, payday = payday),
            result(date(1, 14)),
        )
    }

    @Test
    fun aLatePaydayMeansTheMoneyMustLastUntilTheOneAfter() {
        open(1_000_00)
        commit(bill(800_00, due = date(1, 20)))

        assertSafe(500_00, on = date(1, 14))
        assertEquals(SafeToSpend.Short(amount = 300_00, payday = date(1, 29)), result(payday))

        val paid = record(Income(bank, salary, 20_000_00), payday)
        budget = budget.copy(paydays = Paydays(received = mapOf(payday to paid)))

        assertEquals(
            SafeToSpend.Enough(amount = 19_700_00, perDay = 1_407_14, days = 14, payday = date(1, 29)),
            result(payday),
        )
    }

    @Test
    fun irregularPayWithNoDateAheadGivesNoNumber() {
        open(1_000_00)
        budget = budget.copy(paydays = Paydays(PaySchedule.Irregular(emptySet())))

        assertEquals(SafeToSpend.NoPayday, result())
    }

    // The parts, after checking that they add up to the number shown.
    private fun parts(on: LocalDate = today): SafeToSpendParts {
        val parts = checkNotNull(ledger.safeToSpendParts(budget, on))
        val sum = with(parts) { money - bills - family - loans - cardDebt - installments - goals - cushion }
        val shown = when (val result = result(on)) {
            is SafeToSpend.Enough -> result.amount
            is SafeToSpend.Short -> -result.amount
            SafeToSpend.NoPayday -> error("There is a payday")
        }
        assertEquals(shown, sum)
        return parts
    }

    private fun oneOfEach(money: Long) {
        open(money)
        record(OpeningBalance(ben, 300_00))
        record(InstallmentPurchase(card, gadgets, 12_000_00, months = 12), date(1, 5))
        record(CardPurchase(card, gadgets, 1_500_00))
        commit(
            bill(1_000_00),
            planned(Expense(bank, family, 2_000_00)),
            planned(Repay(bank, ben, principal = 300_00, interest = 50_00)),
        )
        budget = budget.copy(
            setAside = listOf(SetAside(bank, 400_00), SetAside(savings, 900_00)),
            goalPlans = listOf(GoalPlan(date(1, 12), 100_00), GoalPlan(payday, 700_00)),
            cardDueDays = mapOf(card to 10),
            familyCategories = setOf(family),
        )
    }

    @Test
    fun everyPartIsShownApartAndTheyAddUp() {
        oneOfEach(money = 20_000_00)

        assertEquals(
            SafeToSpendParts(
                payday = payday,
                money = 20_000_00,
                bills = 1_000_00,
                family = 2_000_00,
                loans = 350_00,
                cardDebt = 1_500_00,
                installments = 1_000_00,
                goals = 500_00,
                cushion = 500_00,
            ),
            parts(),
        )
        assertSafe(13_150_00)
    }

    @Test
    fun thePartsAddUpWhenShort() {
        oneOfEach(money = 1_000_00)

        assertEquals(-5_850_00L, parts().left)
        assertEquals(SafeToSpend.Short(amount = 5_850_00, payday = payday), result())
    }

    @Test
    fun aCardPaymentCountsForTheOldestDebtFirst() {
        open(20_000_00)
        budget = budget.copy(cardDueDays = mapOf(card to 10))
        record(CardPurchase(card, gadgets, 1_500_00), date(1, 2))
        record(InstallmentPurchase(card, gadgets, 12_000_00, months = 12), date(1, 5))

        record(CardPayment(bank, card, 500_00))
        assertEquals(1_000_00L to 1_000_00L, parts().let { it.cardDebt to it.installments })

        record(CardPayment(bank, card, 1_200_00))
        assertEquals(0L to 800_00L, parts().let { it.cardDebt to it.installments })
    }

    @Test
    fun withoutAPaydayThereAreNoParts() {
        budget = budget.copy(paydays = Paydays(PaySchedule.Irregular(emptySet())))

        assertEquals(null, ledger.safeToSpendParts(budget, today))
    }

    @Test
    fun aBudgetRefusesWrongSetUp() {
        assertThrows(IllegalArgumentException::class.java) { Budget(spendingAccounts = setOf(card)) }
        assertThrows(IllegalArgumentException::class.java) { budget.copy(cushion = -1) }
        assertThrows(IllegalArgumentException::class.java) { budget.copy(cardDueDays = mapOf(card to 0)) }
        assertThrows(IllegalArgumentException::class.java) { SetAside(bank, -1) }
        assertThrows(IllegalArgumentException::class.java) { GoalPlan(today, -1) }
    }
}
