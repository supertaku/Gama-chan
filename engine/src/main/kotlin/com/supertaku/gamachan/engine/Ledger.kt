package com.supertaku.gamachan.engine

import java.time.LocalDate
import java.time.YearMonth
import java.util.TreeMap

/** A recorded event. Its postings come from the event, so they are always replaced or removed together. */
data class Transaction(val id: Long, val date: LocalDate, val event: Event) {
    val postings: List<Posting> = event.postings()

    init {
        require(postings.size >= 2 && postings.sumOfAmounts() == 0L) {
            "Postings must be two or more and add up to zero"
        }
        val endedOn = (event as? Event.Installment)?.endedOn
        require(endedOn == null || endedOn >= date) { "An installment cannot end before its date" }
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

    companion object {
        /**
         * Rebuilds a ledger from saved transactions, keeping their ids. [lastId] is the highest id ever
         * given out, so the id of a deleted transaction is not used again. Loans are not checked here: a
         * saved history is valid as a whole, but an edited one can fail partway when added one at a time.
         * Every change made afterwards is checked as usual.
         */
        fun load(saved: List<Transaction>, lastId: Long): Ledger {
            val ledger = Ledger()
            for (transaction in saved.sortedBy { it.id }) {
                require(transaction.id in 1..lastId) { "Transaction id ${transaction.id} is not from 1 to $lastId" }
                require(ledger.byId.put(transaction.id, transaction) == null) {
                    "Transaction id ${transaction.id} is there twice"
                }
            }
            ledger.lastId = lastId
            return ledger
        }
    }

    fun add(date: LocalDate, event: Event): Transaction {
        val transaction = Transaction(lastId + 1, date, event)
        requireLoansHold(old = null, new = transaction)
        byId[transaction.id] = transaction
        lastId = transaction.id
        return transaction
    }

    /**
     * Throws [IllegalArgumentException] if a loan is below zero at the end of any day. [load] does not look,
     * so this is for a history that comes from outside the app, such as a backup file.
     */
    fun requireAllLoansHold() {
        val loans = byId.values.flatMap { it.postings }.map { it.account }.filter { it.kind.isLoan }.toSet()
        require(loans.all { loan -> leftByDay(loan, byId.values).values.none { it < 0 } }) {
            "A loan goes below zero"
        }
    }

    fun confirm(item: PlannedItem, on: LocalDate = item.date): Transaction = add(on, item.event)

    /** Swaps in the new version whole. If it is not valid, the old one stays. */
    fun edit(id: Long, date: LocalDate, event: Event): Transaction {
        val old = requireNotNull(byId[id]) { "No transaction $id" }
        val transaction = Transaction(id, date, event)
        requireLoansHold(old, transaction)
        byId[id] = transaction
        return transaction
    }

    /** Refused, like an edit, if it would take a loan below zero. */
    fun delete(id: Long) {
        val old = requireNotNull(byId[id]) { "No transaction $id" }
        requireLoansHold(old, new = null)
        byId.remove(id)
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
            if (view == SpendingView.MONTHLY_SHARE && event is Event.Installment) {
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

    // No loan may be below zero at the end of any day, whatever kind of entry moves it.
    // [old] is the version being removed and [new] the one being saved.
    private fun requireLoansHold(old: Transaction?, new: Transaction?) {
        val loans = (old?.postings.orEmpty() + new?.postings.orEmpty())
            .map { it.account }
            .filter { it.kind.isLoan }
            .toSet()
        if (loans.isEmpty()) return
        val after = byId.values.filter { it.id != old?.id } + listOfNotNull(new)
        for (loan in loans) {
            val below = leftByDay(loan, after).entries.firstOrNull { it.value < 0 } ?: continue
            // The entry being saved pays more than is left on its own day. Otherwise a later day breaks.
            val tooMuch = new != null && new.date == below.key &&
                (leftByDay(loan, listOf(new))[new.date] ?: 0L) < 0
            throw IllegalArgumentException(
                if (tooMuch) {
                    "That is more than is left on this loan"
                } else {
                    "That would take a loan below zero. Fix the later payment first."
                },
            )
        }
    }

    // The lowest amount left on any day from [date] onward, so a later loan is not paid early
    // and a later repayment is not paid twice.
    private fun leftOnLoan(loan: Account, date: LocalDate, editing: Long?): Long {
        val days = leftByDay(loan, byId.values.filter { it.id != editing })
        val onDate = days.floorEntry(date)?.value ?: 0L
        return days.tailMap(date, false).values.fold(onDate, ::minOf).coerceAtLeast(0)
    }

    // What is left on a loan at the end of each day that has an entry for it. Below zero is paid past zero.
    private fun leftByDay(loan: Account, entries: Collection<Transaction>): TreeMap<LocalDate, Long> {
        val sign = if (loan.kind.isDebt) -1 else 1
        val days = TreeMap<LocalDate, Long>()
        for (transaction in entries) {
            for (posting in transaction.postings) {
                if (posting.account == loan) days.merge(transaction.date, posting.amount * sign, Math::addExact)
            }
        }
        var left = 0L
        for (day in days.entries) {
            left = Math.addExact(left, day.value)
            day.setValue(left)
        }
        return days
    }
}

private fun List<Posting>.sumOfAmounts(): Long = fold(0L) { sum, posting -> Math.addExact(sum, posting.amount) }
