package com.supertaku.gamachan.data

import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.SystemAccounts
import com.supertaku.gamachan.engine.Transaction
import java.time.LocalDate
import java.time.YearMonth

// The type names are stored in the database. Do not rename one without a migration.

private val systemAccounts = listOf(
    SystemAccounts.OPENING_BALANCE,
    SystemAccounts.CORRECTION,
    SystemAccounts.UNTRACKED_SPENDING,
    SystemAccounts.FEES,
    SystemAccounts.INTEREST,
).associateBy { it.id }

internal fun Transaction.toRow(note: String? = null): TransactionRow {
    fun row(
        type: String,
        account: Account,
        other: Account?,
        amount: Long,
    ) = TransactionRow(id, date.toEpochDay(), type, account.id, other?.id, amount, note = note)

    return when (val event = event) {
        is Event.Income -> row("income", event.to, event.category, event.amount)
        is Event.Expense -> row("expense", event.from, event.category, event.amount)
        is Event.Transfer -> row("transfer", event.from, event.to, event.amount)
            .copy(extra = event.fee, extraCategoryId = event.feeCategory.id)
        is Event.CardPurchase -> row("card_purchase", event.card, event.category, event.amount)
        is Event.CardPayment -> row("card_payment", event.from, event.card, event.amount)
        is Event.CardCharge -> row("card_charge", event.card, event.category, event.amount)
        is Event.InstallmentPurchase -> row("installment", event.card, event.category, event.total).copy(
            months = event.months,
            firstMonth = event.firstMonth?.toString(),
            endedOn = event.endedOn?.toEpochDay(),
        )
        is Event.RunningInstallment ->
            row("running_installment", event.card, event.category, event.amountLeft).copy(
                months = event.monthsLeft,
                firstMonth = event.firstMonth.toString(),
                endedOn = event.endedOn?.toEpochDay(),
            )
        is Event.Refund -> row("refund", event.to, event.category, event.amount)
        is Event.Borrow -> row("borrow", event.to, event.lender, event.amount)
        is Event.Repay -> row("repay", event.from, event.lender, event.principal)
            .copy(extra = event.interest, extraCategoryId = event.interestCategory.id)
        is Event.Lend -> row("lend", event.from, event.borrower, event.amount)
        is Event.Collect -> row("collect", event.to, event.borrower, event.amount)
        is Event.GiveUpLoan -> row("give_up_loan", event.borrower, event.category, event.amount)
        is Event.CardPurchaseForSomeone ->
            row("card_purchase_for_someone", event.card, event.borrower, event.amount)
        is Event.PaluwaganContribution ->
            row("paluwagan_contribution", event.from, event.paluwagan, event.amount)
        is Event.PaluwaganPayout -> row("paluwagan_payout", event.to, event.paluwagan, event.amount)
        is Event.BalanceCorrection -> row("balance_correction", event.account, null, event.change)
        is Event.OpeningBalance -> row("opening_balance", event.account, null, event.amount)
    }
}

/** [accounts] are the saved ones by id. The app's own accounts need no rows. */
internal fun TransactionRow.toTransaction(accounts: Map<Long, Account>): Transaction {
    fun find(id: Long?): Account = requireNotNull(systemAccounts[id] ?: accounts[id]) { "No account $id" }
    val account = find(accountId)
    fun other() = find(otherId)
    fun end() = endedOn?.let(LocalDate::ofEpochDay)

    val event = when (type) {
        "income" -> Event.Income(account, other(), amount)
        "expense" -> Event.Expense(account, other(), amount)
        "transfer" -> Event.Transfer(account, other(), amount, extra!!, find(extraCategoryId))
        "card_purchase" -> Event.CardPurchase(account, other(), amount)
        "card_payment" -> Event.CardPayment(account, other(), amount)
        "card_charge" -> Event.CardCharge(account, other(), amount)
        "installment" ->
            Event.InstallmentPurchase(account, other(), amount, months!!, firstMonth?.let(YearMonth::parse), end())
        "running_installment" ->
            Event.RunningInstallment(account, other(), amount, months!!, YearMonth.parse(firstMonth!!), end())
        "refund" -> Event.Refund(account, other(), amount)
        "borrow" -> Event.Borrow(account, other(), amount)
        "repay" -> Event.Repay(account, other(), amount, extra!!, find(extraCategoryId))
        "lend" -> Event.Lend(account, other(), amount)
        "collect" -> Event.Collect(account, other(), amount)
        "give_up_loan" -> Event.GiveUpLoan(account, other(), amount)
        "card_purchase_for_someone" -> Event.CardPurchaseForSomeone(account, other(), amount)
        "paluwagan_contribution" -> Event.PaluwaganContribution(account, other(), amount)
        "paluwagan_payout" -> Event.PaluwaganPayout(account, other(), amount)
        "balance_correction" -> Event.BalanceCorrection(account, amount)
        "opening_balance" -> Event.OpeningBalance(account, amount)
        else -> error("Unknown transaction type $type")
    }
    return Transaction(id, LocalDate.ofEpochDay(date), event)
}
