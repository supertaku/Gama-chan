package com.supertaku.gamachan.entry

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.data.Refused
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Shares
import com.supertaku.gamachan.engine.SystemAccounts
import com.supertaku.gamachan.engine.Transaction
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class EntryDraftTest {

    private val accounts = listOf(
        AccountRow(1, AccountKind.EXPENSE, "Food"),
        AccountRow(2, AccountKind.INCOME, "Salary"),
        AccountRow(3, AccountKind.CREDIT_CARD, "Card"),
        AccountRow(4, AccountKind.BANK, "Bank"),
        AccountRow(5, AccountKind.CASH, "Cash"),
        AccountRow(6, AccountKind.EWALLET, "Wallet"),
        AccountRow(7, AccountKind.I_OWE, "Ben"),
        AccountRow(8, AccountKind.OWES_ME, "Ana"),
    )
    private val food = Account(1, AccountKind.EXPENSE)
    private val salary = Account(2, AccountKind.INCOME)
    private val card = Account(3, AccountKind.CREDIT_CARD)
    private val bank = Account(4, AccountKind.BANK)
    private val cash = Account(5, AccountKind.CASH)

    private val day = LocalDate.of(2026, 12, 30)
    private val draft = EntryDraft(date = day.toEpochDay(), amount = "1,250.50")

    private fun event(draft: EntryDraft) = draft.toEvent(accounts)

    private fun refusal(draft: EntryDraft) =
        assertThrows(IllegalArgumentException::class.java) { event(draft) }.message

    @Test
    fun aRefusalSaysWhichFieldItIsAbout() {
        fun spot(draft: EntryDraft) = assertThrows(Refused::class.java) { event(draft) }.spot
        val draft = EntryDraft(date = 0, amount = "80")
        assertEquals(Spot.AMOUNT, spot(draft.copy(amount = "8o")))
        assertEquals(Spot.ACCOUNT, spot(draft))
        assertEquals(Spot.CATEGORY, spot(draft.copy(accountId = 3)))
        assertEquals(Spot.LOAN, spot(draft.copy(type = EntryType.LOAN)))
    }

    @Test
    fun aNewEntryHasNothingPicked() {
        assertNull(draft.accountId)
        assertNull(draft.toId)
        assertNull(draft.categoryId)
        assertEquals("Choose an account.", refusal(draft))
        assertEquals("Choose a category.", refusal(draft.copy(accountId = 5)))
        assertEquals("Choose where it goes.", refusal(draft.copy(type = EntryType.TRANSFER, accountId = 5)))
    }

    @Test
    fun anExpenseFromACardIsACardPurchase() {
        val expense = draft.copy(categoryId = 1)

        assertEquals(Event.Expense(cash, food, 1_250_50), event(expense.copy(accountId = 5)))
        assertEquals(Event.CardPurchase(card, food, 1_250_50), event(expense.copy(accountId = 3)))
    }

    @Test
    fun aTransferToACardIsACardPaymentWithoutAFee() {
        val transfer = draft.copy(type = EntryType.TRANSFER, accountId = 4, fee = "15")

        assertEquals(Event.Transfer(bank, cash, 1_250_50, fee = 15_00), event(transfer.copy(toId = 5)))
        assertEquals(Event.CardPayment(bank, card, 1_250_50), event(transfer.copy(toId = 3)))
        assertEquals(true, transfer.copy(toId = 5).takesFee(accounts))
        assertEquals(false, transfer.copy(toId = 3).takesFee(accounts))
        // What was typed as a fee is not looked at when paying a card.
        assertEquals(Event.CardPayment(bank, card, 1_250_50), event(transfer.copy(toId = 3, fee = "x")))
    }

    @Test
    fun incomeAndRefundsGoWhereTheySay() {
        assertEquals(
            Event.Income(bank, salary, 1_250_50),
            event(draft.copy(type = EntryType.INCOME, accountId = 4, categoryId = 2)),
        )
        val refund = draft.copy(type = EntryType.REFUND, categoryId = 1)
        assertEquals(Event.Refund(cash, food, 1_250_50), event(refund.copy(accountId = 5)))
        assertEquals(Event.Refund(card, food, 1_250_50), event(refund.copy(accountId = 3)))
    }

    @Test
    fun onlyAccountsThatFitAreOffered() {
        fun names(type: EntryType) = draft.copy(type = type).accountChoices(accounts).map { it.name }

        assertEquals(listOf("Cash", "Bank", "Wallet", "Card"), names(EntryType.EXPENSE))
        assertEquals(listOf("Cash", "Bank", "Wallet", "Card"), names(EntryType.REFUND))
        assertEquals(listOf("Cash", "Bank", "Wallet"), names(EntryType.INCOME))
        assertEquals(listOf("Cash", "Bank", "Wallet"), names(EntryType.TRANSFER))
        assertEquals(
            listOf("Bank", "Wallet", "Card"),
            draft.copy(type = EntryType.TRANSFER, accountId = 5).toChoices(accounts).map { it.name },
        )
    }

    @Test
    fun anotherTypeDropsTheChoicesThatNoLongerFit() {
        val expense = draft.copy(accountId = 3, categoryId = 1)

        assertEquals(expense.copy(type = EntryType.REFUND), expense.withType(EntryType.REFUND, accounts))
        assertEquals(
            draft.copy(type = EntryType.INCOME),
            expense.withType(EntryType.INCOME, accounts),
        )
    }

    @Test
    fun badAmountsAreRefused() {
        val expense = draft.copy(accountId = 5, categoryId = 1)

        assertEquals("Type the amount like 1,250.50.", refusal(expense.copy(amount = "12,50")))
        assertEquals("The amount must be more than zero", refusal(expense.copy(amount = "")))
        assertEquals("The amount must be more than zero", refusal(expense.copy(amount = "0")))
        assertEquals(
            "Type the fee like 15.00.",
            refusal(draft.copy(type = EntryType.TRANSFER, accountId = 4, toId = 5, fee = "1.234")),
        )
        assertEquals(
            "A transfer needs two different accounts",
            refusal(draft.copy(type = EntryType.TRANSFER, accountId = 4, toId = 4)),
        )
    }

    @Test
    fun aCardExpenseCanBePaidInInstallments() {
        val typed = draft.copy(
            amount = "100",
            accountId = 3,
            categoryId = 1,
            installment = true,
            months = "3",
            firstMonth = "2027-01",
        )

        assertEquals(Shares(33_33, 33_34), typed.shares())
        assertEquals(Event.InstallmentPurchase(card, food, 100_00, 3, YearMonth.of(2027, 1)), event(typed))
        // Only a card takes installments.
        assertEquals(Event.Expense(cash, food, 100_00), event(typed.copy(accountId = 5)))

        assertNull(typed.copy(months = "0").shares())
        assertEquals("Type how many payments, from 1 to 120.", refusal(typed.copy(months = "")))
        assertEquals("Type how many payments, from 1 to 120.", refusal(typed.copy(months = "121")))
        // The month after the purchase, until another is picked.
        assertEquals(event(typed), event(typed.copy(firstMonth = null)))
        assertEquals(
            "The first payment cannot be before the month of the purchase.",
            refusal(typed.copy(firstMonth = "2026-11")),
        )
        assertEquals("It cannot end before its date.", refusal(typed.copy(endedOn = day.toEpochDay() - 1)))
    }

    @Test
    fun aRunningInstallmentAndACardFeeBelongToACard() {
        val running = draft.copy(
            type = EntryType.RUNNING,
            amount = "900",
            accountId = 3,
            categoryId = 1,
            months = "3",
            // Behind, which a running one may be.
            firstMonth = "2026-11",
        )
        val charge = draft.copy(type = EntryType.CHARGE, accountId = 3)

        assertEquals(listOf(3L), running.accountChoices(accounts).map { it.id })
        assertEquals(Event.RunningInstallment(card, food, 900_00, 3, YearMonth.of(2026, 11)), event(running))
        assertEquals("Choose the month of the next payment.", refusal(running.copy(firstMonth = null)))
        assertEquals("Choose fee or interest.", refusal(charge))
        assertEquals(
            Event.CardCharge(card, SystemAccounts.INTEREST, 1_250_50),
            event(charge.copy(categoryId = SystemAccounts.INTEREST.id)),
        )
    }

    @Test
    fun whatIsPaidEachMonthSaysWhatTheFeesAre() {
        val typed = draft.copy(
            amount = "12000", accountId = 3, categoryId = 1, installment = true, months = "3", monthly = "4,200",
        )

        assertEquals(12_600_00L, typed.total())
        assertEquals(12_600_00L, (event(typed) as Event.InstallmentPurchase).total)
        // An even part of the price is the price, odd centavos included.
        assertEquals(100_00L, typed.copy(amount = "100", monthly = "33.33").total())
        // The price is needed only when the monthly amount is not typed.
        assertEquals(12_600_00L, typed.copy(amount = "").total())
        assertEquals("Type what is paid each month.", refusal(typed.copy(amount = "", monthly = "")))
        assertEquals("Type what is paid each month like 1,250.50.", refusal(typed.copy(monthly = "4.200,0")))
        assertEquals("What is paid each month must be more than zero.", refusal(typed.copy(monthly = "0")))
    }

    @Test
    fun payLaterAsksHowManyPayments() {
        val later = Account(9, AccountKind.PAY_LATER)
        val with = accounts + AccountRow(9, AccountKind.PAY_LATER, "SPayLater")
        val typed = draft.copy(accountId = 9, categoryId = 1)

        assertEquals(true, typed.paymentsMissing(with))
        assertEquals(
            "Choose how many payments.",
            assertThrows(IllegalArgumentException::class.java) { typed.toEvent(with) }.message,
        )
        assertEquals(Event.CardPurchase(later, food, 1_250_50), typed.copy(months = "1").toEvent(with))
        assertEquals(true, typed.copy(installment = true).paymentsMissing(with))
        assertEquals(false, typed.copy(installment = true, months = "3").paymentsMissing(with))
        // A credit card is paid at once until said otherwise.
        assertEquals(false, typed.copy(accountId = 3).paymentsMissing(with))
    }

    @Test
    fun aRunningInstallmentCountsOnlyWhatIsLeft() {
        val running = draft.copy(
            type = EntryType.RUNNING, amount = "", accountId = 3, categoryId = 1, months = "12", monthly = "1000",
            paid = "4", firstMonth = "2027-01",
        )

        assertEquals(
            Event.RunningInstallment(card, food, 8_000_00, 8, YearMonth.of(2027, 1), monthsPaid = 4),
            event(running),
        )
        assertEquals("The payments already made must be fewer than all of them.", refusal(running.copy(paid = "12")))
    }

    @Test
    fun lendingFromACardIsPayingForSomeone() {
        val lent = draft.copy(type = EntryType.LEND, personId = 8)

        assertEquals(listOf("Cash", "Bank", "Wallet", "Card"), lent.accountOptions(accounts).map { it.name })
        assertEquals(EntryType.CARD_FOR, lent.withAccount(3, accounts).type)
        assertEquals(EntryType.LEND, lent.withAccount(3, accounts).withAccount(5, accounts).type)
    }

    private fun entry(event: Event, note: String = "n") = Entry(Transaction(7, day, event), note)

    @Test
    fun anEntryFillsTheFormAndSavesBackTheSame() {
        val events = listOf(
            Event.Expense(cash, food, 1_250_50),
            Event.CardPurchase(card, food, 5),
            Event.Income(bank, salary, 1_000_000_00),
            Event.Refund(card, food, 10_00),
            Event.Transfer(bank, cash, 100_00),
            Event.Transfer(bank, cash, 100_00, fee = 15_00),
            // Its own fee category is not lost.
            Event.Transfer(bank, cash, 100_00, fee = 15_00, feeCategory = food),
            Event.CardPayment(bank, card, 100_00),
            Event.OpeningBalance(card, 100_00),
            Event.CardCharge(card, SystemAccounts.FEES, 1_00),
            Event.CardCharge(card, SystemAccounts.INTEREST, 1_00),
            Event.InstallmentPurchase(card, food, 1_000_00, 3, YearMonth.of(2027, 1)),
            Event.InstallmentPurchase(card, food, 1_000_00, 3, YearMonth.of(2027, 1), endedOn = day),
            Event.RunningInstallment(card, food, 500_00, 2, YearMonth.of(2026, 11), endedOn = day),
            Event.RunningInstallment(card, food, 100_00, 3, YearMonth.of(2027, 1), monthsPaid = 9),
        )

        for (event in events) {
            val filled = entry(event).toDraft()!!
            assertEquals(event, filled.toEvent(accounts))
            assertEquals(7L, filled.id)
            assertEquals(day.toEpochDay(), filled.date)
            assertEquals("n", filled.note)
        }
    }

    @Test
    fun aSavedLoanEntryFillsTheFormAgain() {
        val ben = Account(7, AccountKind.I_OWE)
        val ana = Account(8, AccountKind.OWES_ME)
        val events = listOf(
            Event.Borrow(cash, ben, 500_00),
            Event.Lend(cash, ana, 300_00),
            Event.Collect(bank, ana, 100_00),
            Event.GiveUpLoan(ana, food, 50_00),
            Event.CardPurchaseForSomeone(card, ana, 40_00),
            Event.OpeningBalance(ben, 100_00),
            Event.OpeningBalance(ana, 100_00),
        )

        for (saved in events) assertEquals(saved, event(entry(saved).toDraft()!!))
    }

    @Test
    fun aLoanSaysWhatIsStillMissing() {
        assertEquals("Choose what happened with this loan.", refusal(draft.copy(type = EntryType.LOAN)))
        assertEquals("Choose who, or type a name.", refusal(draft.copy(type = EntryType.LEND, accountId = 5)))
        assertEquals(
            "Choose who owes you. If they are not listed, record the loan first.",
            refusal(draft.copy(type = EntryType.COLLECT, accountId = 5, newName = "Carlo")),
        )
        // The name finds the person on the side the entry needs.
        assertEquals(
            Event.Lend(cash, Account(8, AccountKind.OWES_ME), 1_250_50),
            event(draft.copy(type = EntryType.LEND, accountId = 5, newName = " ana ")),
        )
    }

    @Test
    fun whatTheFormCannotChangeIsOnlyForLookingAt() {
        val ana = Account(8, AccountKind.OWES_ME)

        assertNull(entry(Event.GiveUpLoan(ana, SystemAccounts.FEES, 1_00)).toDraft())
        assertNull(entry(Event.BalanceCorrection(cash, -1_00)).toDraft())
        assertNull(entry(Event.OpeningBalance(Account(7, AccountKind.I_OWE), -1_00)).toDraft())
        // The app's own categories cannot be picked in the form.
        assertNull(entry(Event.Expense(cash, SystemAccounts.INTEREST, 1_00)).toDraft())
    }
}
