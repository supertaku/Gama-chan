package com.supertaku.gamachan.plan

import com.supertaku.gamachan.data.BillDue
import com.supertaku.gamachan.data.BillMoneyRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.GoalMoveRow
import com.supertaku.gamachan.goals.GoalState
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.goals.savingsGoal
import com.supertaku.gamachan.ui.formatPesos
import java.io.Serializable

// Pay split over the accounts: what each payment and goal needs goes to the account it is paid from or kept in.
// Plain rules. Nothing here saves anything.

/** From one account to another. */
data class Route(val fromId: Long, val toId: Long) : Serializable

/** What of the pay ends up in one account, and what it is for there. */
data class PayPart(
    val route: Route,
    val bills: Map<BillDue, Long> = emptyMap(),
    /** By goal id. Zero for a goal that is passed over this one time. */
    val goals: Map<Long, Long> = emptyMap(),
    /** What was left of the last pay, for the goal [savingsId]. */
    val unused: Long = 0,
    val savingsId: Long? = null,
) {
    /** Whether it has to be transferred. The rest stays where it is. */
    val moves: Boolean get() = route.fromId != route.toId
    val amount: Long get() = bills.values.sum() + goals.values.sum() + unused

    /** The money it sets aside, as it is saved with the entry [entryId]. */
    fun goalMoves(date: Long, entryId: Long): List<GoalMoveRow> {
        val shares = goals.filterValues { it > 0 }.toList() + listOfNotNull(savingsId?.takeIf { unused > 0 }?.to(unused))
        return shares.map { (goal, amount) ->
            GoalMoveRow(goalId = goal, date = date, amount = amount, toId = route.toId, transactionId = entryId)
        }
    }

    fun billMoney(date: Long, entryId: Long): List<BillMoneyRow> = bills.map { (bill, amount) ->
        BillMoneyRow(
            plannedId = bill.plannedId,
            due = bill.due,
            accountId = route.toId,
            amount = amount,
            date = date,
            transactionId = entryId,
        )
    }
}

/** The account a payment is paid from, or [payInto] when that one holds no money or is closed. */
internal fun Book.placeOf(bill: BillDue, payInto: Long): Long =
    usable(plans.planned.find { it.id == bill.plannedId }?.accountId) ?: payInto

/** The account a goal is kept in, or null when none was picked or it is closed. */
internal fun Book.placeOf(goal: GoalState): Long? = usable(goal.goal.accountId)

/** The account a goal is kept in, or [payInto] when none was chosen. */
internal fun Book.placeOf(goal: GoalState, payInto: Long): Long = usable(goal.goal.accountId) ?: payInto

/** The account pay goes into: the one the owner said, or the only one there is. */
fun Book.payAccount(): Long? =
    usable(settings.payAccountId) ?: accounts.singleOrNull { it.kind.isMoney && !it.hidden }?.id

private fun Book.usable(id: Long?): Long? = accounts.find { it.id == id && it.kind.isMoney && !it.hidden }?.id

/**
 * Splits [pay] into [payInto] over the accounts. What stays there comes first, with every goal that is passed over.
 * Throws [IllegalArgumentException] with a message to show when there is not so much unused.
 */
fun Book.payParts(payInto: Long, pay: Long, goals: Map<Long, Long>, bills: Map<BillDue, Long>, unused: Long): List<PayPart> {
    val states = goalsById()
    val billsAt = bills.filterValues { it > 0 }.entries.groupBy { placeOf(it.key, payInto) }
    val goalsAt = goals.entries.groupBy { (id, amount) ->
        states[id]?.takeIf { amount > 0 }?.let { placeOf(it, payInto) } ?: payInto
    }
    val parts = LinkedHashMap<Route, PayPart>()
    (listOf(payInto) + billsAt.keys + goalsAt.keys).distinct().forEach { place ->
        val route = Route(payInto, place)
        parts[route] = PayPart(
            route,
            billsAt[place].orEmpty().associate { it.key to it.value },
            goalsAt[place].orEmpty().associate { it.key to it.value },
        )
    }
    if (unused > 0) {
        val savings = requireNotNull(savingsGoal()) { "Add a goal for savings first." }
        val left = pay - goals.values.sum() - bills.values.sum()
        unusedPlaces(savings, payInto, left, unused).forEach { (route, amount) ->
            parts[route] = (parts[route] ?: PayPart(route)).copy(unused = amount, savingsId = savings.goal.id)
        }
    }
    return parts.values.filter { it.amount > 0 || it.goals.isNotEmpty() }
}

/**
 * What is saved of the split: a transfer in [notYet] is left out, and what it is for goes on waiting. Only what was unused
 * is set aside for Savings where it is, as nothing would ask for it again.
 */
internal fun List<PayPart>.made(notYet: Set<Route>): List<PayPart> = mapNotNull { part ->
    when {
        !part.moves || part.route !in notYet -> part
        part.unused > 0 -> PayPart(Route(part.route.fromId, part.route.fromId), unused = part.unused, savingsId = part.savingsId)
        else -> null
    }
}

private fun Book.goalsById(): Map<Long, GoalState> = goals().associateBy { it.goal.id }

/**
 * Where [unused] money is taken from for [savings], and where it goes. Without an account of its own it stays where
 * it is. With one, what is there already comes first, then the account with the pay, where [left] of it is not needed.
 */
private fun Book.unusedPlaces(savings: GoalState, payInto: Long, left: Long, unused: Long): List<Pair<Route, Long>> {
    val held = heldIn()
    val free = accounts.filter { it.kind.isMoney && it.forSpending }
        .associate { it.id to balance(it) - (held[it.id] ?: 0L) }
        .filterValues { it > 0 }
    require(unused <= free.values.sum()) { "Only ${formatPesos(free.values.sum())} is unused in your accounts." }
    val home = usable(savings.goal.accountId)
    val most = free.entries.sortedByDescending { it.value }.map { it.key to it.value }
    val places = if (home == null) {
        most
    } else {
        // Money is money: what is unused in Cash can stay there when the same comes from the pay.
        val pay = if (accounts.any { it.id == payInto && it.forSpending }) maxOf(0L, (free[payInto] ?: 0L) + left) else 0L
        val there = if (home == payInto) pay else free[home] ?: 0L
        listOf(home to there, payInto to pay) + most
    }
    var rest = unused
    return places.distinctBy { it.first }.mapNotNull { (from, has) ->
        val part = minOf(rest, has)
        rest -= part
        if (part > 0) Route(from, home ?: from) to part else null
    }
}

/** What a transfer of the pay is for, as its note says it: "For Internet and Laptop". */
internal fun Book.noteOf(part: PayPart): String = "For " + listed(namesOf(part))

/** The names of all that [part] is for. */
internal fun Book.namesOf(part: PayPart): List<String> {
    val payments = part.bills.keys.map { bill -> plans.planned.find { it.id == bill.plannedId }?.name.orEmpty() }
    val goals = part.goals.filterValues { it > 0 }.keys + listOfNotNull(part.savingsId.takeIf { part.unused > 0 })
    return (payments + goals.mapNotNull { id -> plans.goals.find { it.id == id }?.name }).distinct()
}
