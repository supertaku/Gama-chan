package com.supertaku.gamachan.engine

import java.time.LocalDate
import java.time.YearMonth

/** A recorded event. Its postings come from the event, so they are always replaced or removed together. */
data class Transaction(val id: Long, val date: LocalDate, val event: Event) {
    val postings: List<Posting> = event.postings()

    init {
        require(postings.size >= 2 && postings.sumOfAmounts() == 0L) {
            "Postings must be two or more and add up to zero"
        }
    }
}

/** Something expected later. It has no postings until it is confirmed with [Ledger.confirm]. */
data class PlannedItem(val date: LocalDate, val event: Event)

/** The two ways to count spending. Anything shown from them must say which one it is. */
enum class SpendingView {
    /** An installment counts in full when bought, as it does in net worth. */
    FULL_COST,

    /** An installment counts month by month. Budgets and Statistics use this. */
    MONTHLY_SHARE,
}

/** All recorded transactions, and the figures worked out from them. Nothing but the transactions is stored. */
class Ledger {
    private val byId = LinkedHashMap<Long, Transaction>()
    private var lastId = 0L

    val transactions: List<Transaction> get() = byId.values.toList()

    fun add(date: LocalDate, event: Event): Transaction {
        requireWithinLoan(date, event, editing = null)
        val transaction = Transaction(lastId + 1, date, event)
        byId[transaction.id] = transaction
        lastId = transaction.id
        return transaction
    }

    fun confirm(item: PlannedItem, on: LocalDate = item.date): Transaction = add(on, item.event)

    /** Swaps in the new version whole. If it is not valid, the old one stays. */
    fun edit(id: Long, date: LocalDate, event: Event): Transaction {
        require(id in byId) { "No transaction $id" }
        requireWithinLoan(date, event, editing = id)
        val transaction = Transaction(id, date, event)
        byId[id] = transaction
        return transaction
    }

    fun delete(id: Long) {
        requireNotNull(byId.remove(id)) { "No transaction $id" }
    }

    /** Plus is owned (or spent, for a category). Minus is owed (or received). */
    fun balance(account: Account): Long = balanceIn(transactions, account)

    /** Everything owned. A balance counts here by being above zero, whatever its kind. */
    fun owned(): Long = netWorthBalances().filter { it > 0 }.sum()

    /** Everything owed, as a positive figure. */
    fun owed(): Long = -netWorthBalances().filter { it < 0 }.sum()

    fun netWorth(): Long = owned() - owed()

    /** Spending in [month], for one [category] or all of them. Refunds in that month lower it. */
    fun spending(month: YearMonth, view: SpendingView, category: Account? = null): Long =
        byId.values.sumOf { transaction ->
            val event = transaction.event
            if (view == SpendingView.MONTHLY_SHARE && event is Event.InstallmentPurchase) {
                if (category == null || category == event.category) event.shareIn(month, transaction.date) else 0L
            } else if (YearMonth.from(transaction.date) == month) {
                transaction.postings
                    .filter { it.account.kind == AccountKind.EXPENSE && (category == null || it.account == category) }
                    .sumOfAmounts()
            } else {
                0L
            }
        }

    /**
     * Splits [paid] into what pays the loan and what is extra, which is interest.
     * Pass the id of the repayment being changed as [editing], so it is not counted twice.
     */
    fun repayment(
        from: Account,
        lender: Account,
        paid: Long,
        date: LocalDate,
        interestCategory: Account = SystemAccounts.INTEREST,
        editing: Long? = null,
    ): Event.Repay {
        val left = leftOnLoan(lender, date, editing)
        require(left > 0) { "Nothing is left to pay this person on that date. Check the loan and its repayments" }
        val principal = minOf(paid, left)
        return Event.Repay(from, lender, principal, paid - principal, interestCategory)
    }

    /**
     * The correction that makes [account] match reality on [date], or null if it already does.
     * [real] is what is in the account, or what is owed on a card or to a person.
     */
    fun correction(account: Account, real: Long, date: LocalDate, editing: Long? = null): Event.BalanceCorrection? {
        val target = if (account.kind.isDebt) Math.negateExact(real) else real
        val recorded = balanceIn(transactions.filter { it.id != editing && it.date <= date }, account)
        val change = Math.subtractExact(target, recorded)
        return if (change == 0L) null else Event.BalanceCorrection(account, change)
    }

    private fun netWorthBalances(): Collection<Long> =
        byId.values.flatMap { it.postings }
            .filter { it.account.kind.countsInNetWorth }
            .groupBy { it.account }
            .values.map { it.sumOfAmounts() }

    private fun balanceIn(transactions: List<Transaction>, account: Account): Long =
        transactions.flatMap { it.postings }.filter { it.account == account }.sumOfAmounts()

    // A loan cannot be paid back, collected or given up past zero.
    private fun requireWithinLoan(date: LocalDate, event: Event, editing: Long?) {
        val (loan, amount) = when (event) {
            is Event.Repay -> event.lender to event.principal
            is Event.Collect -> event.borrower to event.amount
            is Event.GiveUpLoan -> event.borrower to event.amount
            else -> return
        }
        require(amount <= leftOnLoan(loan, date, editing)) { "That is more than is left on this loan" }
    }

    // The lowest amount left on any day from [date] onward, so a later loan is not paid early
    // and a later repayment is not paid twice.
    private fun leftOnLoan(loan: Account, date: LocalDate, editing: Long?): Long {
        val others = transactions.filter { it.id != editing }
        val sign = if (loan.kind.isDebt) -1 else 1
        val days = others.map { it.date }.filter { it > date } + date
        return days.minOf { day -> balanceIn(others.filter { it.date <= day }, loan) * sign }.coerceAtLeast(0)
    }
}

private fun List<Posting>.sumOfAmounts(): Long = fold(0L) { sum, posting -> Math.addExact(sum, posting.amount) }
