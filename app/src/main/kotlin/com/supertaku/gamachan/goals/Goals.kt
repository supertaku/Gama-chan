package com.supertaku.gamachan.goals

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.GoalMoveRow
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.Undoable
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.GoalPlan
import com.supertaku.gamachan.engine.SetAside
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.plainAmount
import java.io.Serializable
import java.time.LocalDate

// Plain rules for goals: nothing here saves anything, and nothing here knows about screens.

/** A goal and what the moves of its money come to. */
data class GoalState(
    val goal: GoalRow,
    /** What is set aside for it, by the id of the account it is in. Only amounts above zero. */
    val held: Map<Long, Long>,
    /** What is still to be set aside of the amount planned. Zero when nothing is planned or it is done. */
    val stillPlanned: Long,
) {
    val open: Boolean get() = goal.finishedOn == null
    val saved: Long get() = held.values.sum()
    val toGo: Long get() = maxOf(0L, goal.target - saved)

    /** How much of it is there, from 0 to 1. */
    val reached: Float get() = (saved.toDouble() / goal.target).coerceIn(0.0, 1.0).toFloat()
    val plannedDate: LocalDate? get() = goal.plannedDate?.let(LocalDate::ofEpochDay)
}

/** Every goal, the oldest first. */
fun Book.goals(): List<GoalState> {
    val moves = plans.goalMoves.groupBy { it.goalId }
    return plans.goals.map { state(it, moves[it.id].orEmpty()) }
}

private fun state(goal: GoalRow, moves: List<GoalMoveRow>): GoalState {
    val planned = goal.plannedAmount ?: 0L
    // Set aside less taken back, since the plan was made. Money that only changed accounts counts as neither.
    val since = moves.filter { it.id > goal.plannedAfter }.sumOf {
        when {
            it.fromId == null -> it.amount
            it.toId == null -> -it.amount
            else -> 0L
        }
    }
    return GoalState(goal, balances(moves).filterValues { it > 0 }, (planned - since).coerceIn(0L, planned))
}

private fun balances(moves: List<GoalMoveRow>): Map<Long, Long> {
    val sums = LinkedHashMap<Long, Long>()
    moves.forEach { move ->
        move.toId?.let { sums[it] = (sums[it] ?: 0L) + move.amount }
        move.fromId?.let { sums[it] = (sums[it] ?: 0L) - move.amount }
    }
    return sums
}

/** The least any goal has in any account, or zero. Below zero, more was taken than was ever there. */
internal fun lowestHeld(moves: List<GoalMoveRow>): Long =
    moves.groupBy { it.goalId }.values.flatMap { balances(it).values }.minOrNull() ?: 0L

/** What goals keep out of safe to spend now. A finished one keeps nothing. */
internal fun Book.goalMoneySetAside(): List<SetAside> {
    val kinds = accounts.associate { it.id to it.kind }
    return goals().filter { it.open }.flatMap { goal ->
        goal.held.mapNotNull { (id, amount) -> kinds[id]?.let { SetAside(Account(id, it), amount) } }
    }
}

/** The amounts still to be set aside, each on its date. */
internal fun Book.goalPlans(): List<GoalPlan> = goals().filter { it.open && it.stillPlanned > 0 }
    .mapNotNull { goal -> goal.plannedDate?.let { GoalPlan(it, goal.stillPlanned) } }

/** The open goals with money in this account. */
fun Book.goalsIn(accountId: Long?): List<GoalState> =
    if (accountId == null) emptyList() else goals().filter { it.open && accountId in it.held }

/** A goal as typed. */
data class GoalDraft(
    /** 0 for a new one. */
    val id: Long = 0,
    val name: String = "",
    val target: String = "",
    /** Whether an amount is planned for it. */
    val planned: Boolean = false,
    val plannedAmount: String = "",
    /** Days since 1970-01-01. */
    val plannedDate: Long,
) : Serializable {

    /** What to save. Throws [IllegalArgumentException] with a message to show. */
    fun toRow() = GoalRow(
        id = id,
        name = name,
        target = requireNotNull(parseCentavos(target)) { "Type the amount like 1,250.50." },
        plannedAmount = if (planned) {
            requireNotNull(parseCentavos(plannedAmount)) { "Type the planned amount like 1,250.50." }
        } else {
            null
        },
        plannedDate = plannedDate.takeIf { planned },
    )
}

fun GoalRow.toDraft(today: LocalDate) = GoalDraft(
    id = id,
    name = name,
    target = plainAmount(target),
    planned = plannedAmount != null,
    plannedAmount = plannedAmount?.let(::plainAmount).orEmpty(),
    plannedDate = plannedDate ?: today.toEpochDay(),
)

/** What is being done with the money of a goal. */
enum class GoalWay { SET_ASIDE, TAKE_BACK, MOVE }

/** Money being set aside for a goal, taken back or moved, as typed. */
data class GoalMoneyDraft(
    val goalId: Long,
    val way: GoalWay,
    val amount: String = "",
    /** Where it is set aside, taken back from, or moved from. */
    val accountId: Long? = null,
    /** Where it is moved to. */
    val toId: Long? = null,
    /** When moving: also record the transfer. Off when the owner already did. */
    val record: Boolean = true,
) : Serializable {

    /** The accounts to choose from: those with money of the goal in them, or any for new money. */
    fun accountChoices(book: Book): List<AccountRow> {
        val held = book.goals().find { it.goal.id == goalId }?.held.orEmpty()
        return book.accounts.filter { it.kind.isMoney && (way == GoalWay.SET_ASIDE || it.id in held) }
    }

    fun toChoices(book: Book): List<AccountRow> = book.accounts.filter { it.kind.isMoney && it.id != accountId }

    /** Throws [IllegalArgumentException] with a message to show, having saved nothing. */
    fun save(store: Store, today: LocalDate = LocalDate.now()): Undoable {
        val cents = requireNotNull(parseCentavos(amount)) { "Type the amount like 1,250.50." }
        val account = requireNotNull(accountId) { "Choose an account." }
        return when (way) {
            GoalWay.SET_ASIDE -> store.setAside(goalId, account, cents, today)
            GoalWay.TAKE_BACK -> store.takeFromGoal(goalId, account, cents, today)
            GoalWay.MOVE -> {
                val to = requireNotNull(toId) { "Choose where it goes." }
                store.moveGoalMoney(goalId, account, to, cents, record, today)
            }
        }
    }
}

/** The form to start from. What is planned, or all there is to take, is filled in, and an account if only one fits. */
fun Book.goalMoneyDraft(goal: GoalState, way: GoalWay): GoalMoneyDraft {
    val draft = GoalMoneyDraft(goal.goal.id, way)
    val account = draft.accountChoices(this).singleOrNull()?.id
    val amount = if (way == GoalWay.SET_ASIDE) goal.stillPlanned else goal.held[account] ?: 0L
    return draft.copy(accountId = account, amount = if (amount > 0) plainAmount(amount) else "")
}
