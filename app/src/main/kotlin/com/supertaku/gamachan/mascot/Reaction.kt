package com.supertaku.gamachan.mascot

import com.supertaku.gamachan.budgets.budgets
import com.supertaku.gamachan.budgets.of
import com.supertaku.gamachan.budgets.someDays
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.GoalChange
import com.supertaku.gamachan.data.GoalMoved
import com.supertaku.gamachan.data.Marked
import com.supertaku.gamachan.data.Undoable
import com.supertaku.gamachan.data.isRandom
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.Transaction
import com.supertaku.gamachan.engine.safeToSpend
import com.supertaku.gamachan.engine.usualDailySpending
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.home.learning
import com.supertaku.gamachan.plan.budget
import com.supertaku.gamachan.ui.capitalized
import java.time.LocalDate
import java.time.YearMonth

// Plain rules for what he answers to something just saved, SPEC.md section 4. The words are in Lines.kt.

sealed interface Reaction {
    val clip: Clip

    /** False where he never jokes: family, health and debt. */
    val mayJoke: Boolean get() = true

    /** One Food, Shopping or Fun entry of at least three usual days. The only time he says "Aray ko poo!" */
    data class BigPurchase(
        val amount: Long,
        val category: String,
        val perDay: Long,
        val payday: LocalDate,
    ) : Reaction {
        override val clip: Clip get() = Clip.BIG_PURCHASE
    }

    /** A refund, or money lent that was paid back. */
    data class MoneyBack(val amount: Long, override val mayJoke: Boolean) : Reaction {
        override val clip: Clip get() = Clip.MONEY_BACK
    }

    /** With this, a goal has all it needs. */
    data class GoalReached(val name: String, val saved: Long) : Reaction {
        override val clip: Clip get() = Clip.GOAL_REACHED
    }

    /** An entry was saved. The amount and category are there for one everyday expense. */
    data class Logged(
        val count: Int,
        val amount: Long? = null,
        val category: String? = null,
        /** What is left of the category's budget this month, below zero when over. Null without a budget. */
        val left: Long? = null,
        /** The entry left that budget with hardly anything. */
        val low: Boolean = false,
    ) : Reaction {
        override val clip: Clip get() = if (low) Clip.BUDGET_LOW else Clip.ENTRY_LOGGED
    }

    /** Something planned was paid. */
    data class BillPaid(val name: String, override val mayJoke: Boolean) : Reaction {
        override val clip: Clip get() = Clip.BILL_PAID
    }

    /** With this, nothing is owed to [person] any more. */
    data class LoanDone(val person: String) : Reaction {
        override val mayJoke: Boolean get() = false
        override val clip: Clip get() = Clip.LOAN_DONE
    }

    /** The money of a payday was confirmed. */
    data object PayArrived : Reaction {
        override val clip: Clip get() = Clip.PAYDAY
    }

    /** The owner is back after days without an entry. */
    data object BackAfterGap : Reaction {
        override val clip: Clip get() = Clip.WELCOME_BACK
    }

    /** The weekly coin count is done. */
    data object CoinsCounted : Reaction {
        override val clip: Clip get() = Clip.COIN_COUNT
    }
}

/** A purchase this many times the usual daily spending is a big one. */
private const val BIG = 3

/** A budget with less than one part in this many left is nearly used up. */
private const val LOW = 6

/**
 * What he answers to [changes], which this book already holds. Null when there is nothing to say: an old
 * entry was changed, or no entry was made and no goal was reached.
 */
fun Book.reaction(changes: List<Undoable>, today: LocalDate): Reaction? {
    // The corrections of a count are no entries of their own, and typing balances again is answered already.
    changes.filterIsInstance<Marked>().firstOrNull()?.let { return if (it.coins) Reaction.CoinsCounted else null }
    goalReached(changes)?.let { return it }
    val added = changes.filterIsInstance<Change>().filter { it.before == null }.map { it.id }.toSet()
    val entries = entries.map { it.transaction }.filter { it.id in added }
    if (entries.isEmpty()) return null
    if (plans.paydays.any { it.transactionId in added }) return Reaction.PayArrived
    return entries.firstNotNullOfOrNull { bigPurchase(it, today) }
        ?: entries.firstNotNullOfOrNull { moneyBack(it.event) }
        ?: entries.firstNotNullOfOrNull { loanDone(it.event) }
        ?: entries.singleOrNull()?.let { billPaid(it) }
        ?: logged(entries, today)
}

// Money set aside just now, by itself or out of pay, that took a goal to its target.
private fun Book.goalReached(changes: List<Undoable>): Reaction? {
    val moves = plans.goalMoves.filter { move ->
        // Money that only changed accounts adds nothing.
        move.fromId == null && changes.any {
            it is GoalChange && it.moveId == move.id || it is GoalMoved && it.intoId == move.id ||
                 it is Change && it.before == null && it.id == move.transactionId
        }
    }
    return moves.groupBy { it.goalId }.firstNotNullOfOrNull { (id, new) ->
        val goal = goals().find { it.goal.id == id && it.open } ?: return@firstNotNullOfOrNull null
        val before = goal.saved - new.sumOf { it.amount }
        val reached = goal.saved >= goal.goal.target && before < goal.goal.target
        if (reached) Reaction.GoalReached(goal.goal.name, goal.saved) else null
    }
}

// "The usual" is the usual daily spending of section 2, so it needs the same 14 days of records.
private fun Book.bigPurchase(transaction: Transaction, today: LocalDate): Reaction? {
    val event = transaction.event
    // An installment is a debt, paid by the month.
    val (category, amount) = when (event) {
        is Event.Expense -> event.category to event.amount
        is Event.CardPurchase -> event.category to event.amount
        else -> return null
    }
    val row = accounts.find { it.id == category.id } ?: return null
    if (WANTS.none { row.isStarter(it) }) return null
    // Something planned is a bill, whatever its category.
    if (plans.settled.any { it.transactionId == transaction.id }) return null
    if (settings.recordsSince == null || learning(settings.recordsSince, today) != null) return null

    val budget = budget(today)
    val usual = ledger.usualDailySpending(budget, today) ?: return null
    if (usual <= 0 || amount < usual * BIG) return null
    // He always says what is left per day, so there has to be something left.
    val safe = ledger.safeToSpend(budget, today) as? SafeToSpend.Enough ?: return null
    if (safe.perDay <= 0) return null
    return Reaction.BigPurchase(amount, row.name, safe.perDay, safe.payday)
}

private val WANTS = listOf("Food", "Shopping", "Fun")

private fun Book.moneyBack(event: Event): Reaction? = when (event) {
    is Event.Refund -> Reaction.MoneyBack(event.amount, mayJoke = !isSerious(event))
    is Event.Collect -> Reaction.MoneyBack(event.amount, mayJoke = true)
    else -> null
}

private fun Book.loanDone(event: Event): Reaction? {
    val lender = (event as? Event.Repay)?.lender ?: return null
    if (ledger.balance(lender) != 0L) return null
    return accounts.find { it.id == lender.id }?.let { Reaction.LoanDone(it.name) }
}

private fun Book.billPaid(transaction: Transaction): Reaction? {
    val planned = plans.settled.find { it.transactionId == transaction.id }?.plannedId ?: return null
    val name = plans.planned.find { it.id == planned }?.name ?: return null
    return Reaction.BillPaid(name, mayJoke = !isSerious(transaction.event))
}

private fun Book.logged(entries: List<Transaction>, today: LocalDate): Reaction.Logged {
    val only = entries.singleOrNull() ?: return Reaction.Logged(entries.size)
    val (category, amount) = when (val event = only.event) {
        is Event.Expense -> event.category to event.amount
        is Event.CardPurchase -> event.category to event.amount
        // Where the money went, not a loan, a transfer or pay.
        else -> return Reaction.Logged(1)
    }
    val budgets = budgets(today)
    // Only when the budget of now is the one it counts in.
    val budget = plans.budgets.of(category.id, this.entries.find { it.transaction.id == only.id }?.budgetId, only.date)
    val state = budgets.rows.find { it.budget == budget }?.takeIf {
        val from = budgets.period?.from
        if (it.budget.someDays) true else if (it.eachPayday && from != null) only.date >= from else YearMonth.from(only.date) == budgets.month
    }
    val left = state?.left
    val row = accounts.find { it.id == category.id }
    // Family and health cost what they cost.
    val low = state != null && row?.isSerious() != true && state.left * LOW < state.amount
    // In no category, it is said by what it was.
    val item = only.id.takeIf { row?.isRandom == true }?.let { id -> this.entries.find { it.transaction.id == id } }?.note
        ?.capitalized()?.ifBlank { null }
    return Reaction.Logged(1, amount, budget?.takeIf { left != null }?.name?.ifEmpty { null } ?: item ?: row?.name, left, low)
}
