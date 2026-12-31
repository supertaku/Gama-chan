package com.supertaku.gamachan.plan

import com.supertaku.gamachan.data.BillDue
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.ui.formatPesos

// What goals and payments keep in each account. Money kept for one of them is not free for another.

/** Money kept in an account for [name], which is the payment [bill] or the goal [goalId]. */
data class Held(val accountId: Long, val name: String, val amount: Long, val bill: BillDue? = null, val goalId: Long? = null)

/** All that is kept: for payments that are ready, wholly or in part, and for goals that are open. */
internal fun Book.held(): List<Held> {
    val payments = billMoney().flatMap { (bill, rows) ->
        val name = plans.planned.find { it.id == bill.plannedId }?.name.orEmpty()
        rows.map { Held(it.accountId, name, it.amount, bill = bill) }
    }
    return payments + goals().filter { it.open }.flatMap { goal ->
        goal.held.map { (account, amount) -> Held(account, goal.goal.name, amount, goalId = goal.goal.id) }
    }
}

/** What is kept in each account, by its id. */
internal fun Book.heldIn(): Map<Long, Long> = held().groupBy { it.accountId }.mapValues { (_, all) -> all.sumOf { it.amount } }

/** What an account has that is not kept for anything. Below zero once money that was kept there is spent. */
internal fun Book.freeIn(accountId: Long): Long {
    val account = accounts.find { it.id == accountId } ?: return 0L
    return balance(account) - (heldIn()[accountId] ?: 0L)
}

/** Whether an account has less than what is kept there. */
internal fun Book.lacksKept(accountId: Long): Boolean = freeIn(accountId) < 0

/**
 * Why [amount] cannot be kept in this account, or null when it can: "₱1,500 in GCash is kept for Internet, so ₱500 is
 * free. ₱500 more is needed."
 */
internal fun Book.notFree(accountId: Long, amount: Long): String? {
    val account = accounts.find { it.id == accountId } ?: return null
    val free = freeIn(accountId)
    if (amount <= free) return null
    val needed = formatPesos(amount - free)
    val kept = held().filter { it.accountId == accountId }
    if (kept.isEmpty()) return "${account.name} has ${formatPesos(balance(account))}. $needed more is needed."
    return "${formatPesos(kept.sumOf { it.amount })} in ${account.name} is kept for ${keptFor(kept)}, " +
        "so ${formatPesos(maxOf(0L, free))} is free. $needed more is needed."
}

/** "Internet and Laptop", or "other things" when there are too many to name. */
internal fun keptFor(kept: List<Held>): String {
    val names = kept.map { it.name }.distinct()
    return if (names.size <= MOST_NAMES) listed(names) else "other things"
}

private const val MOST_NAMES = 3
