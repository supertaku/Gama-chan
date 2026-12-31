package com.supertaku.gamachan.goals

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.GoalMoveRow
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.Undoable
import com.supertaku.gamachan.data.demandNotNull
import com.supertaku.gamachan.data.setAside
import com.supertaku.gamachan.data.takeFromGoal
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.GoalPlan
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.Paydays
import com.supertaku.gamachan.engine.SetAside
import com.supertaku.gamachan.plan.FAR_DAYS
import com.supertaku.gamachan.plan.MOVED_DAYS
import com.supertaku.gamachan.plan.isReceived
import com.supertaku.gamachan.plan.paydays
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.plainAmount
import java.io.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// Plain rules for goals: nothing here saves anything, and nothing here knows about screens.

/** A goal and what the moves of its money come to. */
data class GoalState(
    val goal: GoalRow,
    /** What is set aside for it, by the id of the account it is in. Only amounts above zero. */
    val held: Map<Long, Long>,
) {
    val open: Boolean get() = goal.finishedOn == null
    val saved: Long get() = held.values.sum()

    /** What is still needed, or null for savings without an end. */
    val toGo: Long? get() = if (goal.target == 0L) null else maxOf(0L, goal.target - saved)

    /** How much of it is there, from 0 to 1. Null for savings without an end. */
    val reached: Float?
        get() = if (goal.target == 0L) null else (saved.toDouble() / goal.target).coerceIn(0.0, 1.0).toFloat()
    val planned: Boolean get() = goal.perPayday != null || goal.wantedBy != null
    val wantedBy: LocalDate? get() = goal.wantedBy?.let(LocalDate::ofEpochDay)
}

/** The share of a goal on one payday, not yet set aside or passed over. */
data class GoalDue(
    val goal: GoalState,
    val date: LocalDate,
    val amount: Long,
    /** The paydays it stands for, by the schedule's own dates: more than one when some were missed. */
    val covers: List<LocalDate>,
    /** The pay is in, so the money can be set aside. */
    val ready: Boolean,
)

/** Every goal, the oldest first. */
fun Book.goals(): List<GoalState> {
    val moves = plans.goalMoves.groupBy { it.goalId }
    return plans.goals.map { goal -> GoalState(goal, balances(moves[goal.id].orEmpty()).filterValues { it > 0 }) }
}

/**
 * The share of every open goal on each payday up to [last], earliest first. Paydays that have come and were
 * not dealt with are one share together, so that a missed one never piles up: with a date the rest is spread
 * over the paydays to come, and with an amount the goal is reached later.
 */
fun Book.goalDues(today: LocalDate, last: LocalDate): List<GoalDue> {
    val paydays = paydays()
    return goals()
        .filter { it.open && it.planned && it.toGo != 0L }
        .flatMap { shares(it, paydays, today, last) }
        .sortedBy { it.date.toEpochDay() }
}

private fun Book.shares(goal: GoalState, paydays: Paydays, today: LocalDate, last: LocalDate): List<GoalDue> {
    val since = LocalDate.ofEpochDay(goal.goal.since)
    val settled = plans.goalPaydays.filter { it.goalId == goal.goal.id }.map { it.scheduled }.toSet()
    val wanted = goal.wantedBy
    // Looked for from earlier on, as a payday may have been moved.
    val waiting = paydays.between(since.minusDays(MOVED_DAYS), maxOf(last, wanted ?: last))
        .filter { it.scheduled >= since && it.scheduled.toEpochDay() !in settled }
    val (come, ahead) = waiting.partition { it.date <= today || isReceived(paydays, it.scheduled, today) }
    val turns = listOf(come).filter { it.isNotEmpty() } + ahead.map { listOf(it) }

    var left = goal.toGo ?: Long.MAX_VALUE
    val share = goal.goal.perPayday ?: checkNotNull(wanted).let { by ->
        shareOf(left, turns.count { it.last().date <= by }, today, by)
    }
    return turns.map { turn ->
        val amount = minOf(share, left)
        left -= amount
        val ready = turn === come && turn.any { isReceived(paydays, it.scheduled, today) }
        GoalDue(goal, turn.last().date, amount, turn.map { it.scheduled }, ready)
    }.filter { it.amount > 0 && it.date <= last }
}

// [left] over the paydays known until it is [wanted], in whole pesos. Irregular pay is known only as far as the
// owner typed its dates, so then a month counts for one at least.
private fun Book.shareOf(left: Long, known: Int, today: LocalDate, wanted: LocalDate): Long {
    val months = if (settings.paySchedule is PaySchedule.Irregular) ChronoUnit.MONTHS.between(today, wanted) else 0L
    val count = maxOf(known.toLong(), months, 1L)
    return (left + count * PESO - 1) / (count * PESO) * PESO
}

private const val PESO = 100L

/** What to set aside each payday to have [needed] by [wanted]. */
fun Book.eachPayday(needed: Long, wanted: LocalDate, today: LocalDate): Long =
    shareOf(needed, paydays().between(today.plusDays(1), wanted).size, today, wanted)

/** The payday [needed] is reached on with [each] set aside every time, or null when that cannot be said. */
fun Book.reachedOn(needed: Long, each: Long, today: LocalDate): LocalDate? {
    if (each <= 0 || needed <= 0 || settings.paySchedule is PaySchedule.Irregular) return null
    val times = (needed + each - 1) / each
    if (times > MOST_PAYDAYS) return null
    // No two paydays are further apart than two months.
    return paydays().between(today.plusDays(1), today.plusMonths(2 * times)).getOrNull(times.toInt() - 1)?.date
}

/** Beyond this many paydays a date says nothing. */
private const val MOST_PAYDAYS = 600L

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

/**
 * The shares still to be set aside up to [last], each on its payday. One of a payday whose money is not in yet,
 * though it should be, is left out: there is nothing to set aside from.
 */
internal fun Book.goalPlans(today: LocalDate, last: LocalDate): List<GoalPlan> =
    goalDues(today, last).filter { it.ready || it.date > today }.map { GoalPlan(it.date, it.amount) }

/** The open goals with money in this account. */
fun Book.goalsIn(accountId: Long?): List<GoalState> =
    if (accountId == null) emptyList() else goals().filter { it.open && accountId in it.held }

/** A goal as typed. */
data class GoalDraft(
    /** 0 for a new one. */
    val id: Long = 0,
    val name: String = "",
    /** How much is needed. Empty for savings without an end. */
    val target: String = "",
    /** What to set aside each payday, unless it is worked out from [wantedBy]. */
    val perPayday: String = "",
    /** When it is wanted, as days since 1970-01-01. Picking a date drops the amount, and the other way round. */
    val wantedBy: Long? = null,
) : Serializable {

    /** What to save. Throws [IllegalArgumentException] with a message to show. */
    fun toRow() = GoalRow(
        id = id,
        name = name,
        target = demandNotNull(parseCentavos(target), Spot.TARGET) { "Type the amount like 1,250.50." },
        perPayday = if (wantedBy == null) {
            demandNotNull(parseCentavos(perPayday), Spot.EACH_PAYDAY) { "Type the amount for each payday like 1,250.50." }
                .takeIf { it > 0 }
        } else {
            null
        },
        wantedBy = wantedBy,
    )
}

fun GoalRow.toDraft() = GoalDraft(
    id = id,
    name = name,
    target = if (target == 0L) "" else plainAmount(target),
    perPayday = perPayday?.let(::plainAmount).orEmpty(),
    wantedBy = wantedBy,
)

/** What is being done with the money of a goal. */
enum class GoalWay { SET_ASIDE, TAKE_BACK }

/** Money being set aside for a goal or taken back, as typed. */
data class GoalMoneyDraft(
    val goalId: Long,
    val way: GoalWay,
    val amount: String = "",
    /** Where it is set aside or taken back from. */
    val accountId: Long? = null,
) : Serializable {

    /** The accounts to choose from: those with money of the goal in them, or any for new money. */
    fun accountChoices(book: Book): List<AccountRow> {
        val held = book.goals().find { it.goal.id == goalId }?.held.orEmpty()
        return book.accounts.filter { it.kind.isMoney && (way == GoalWay.SET_ASIDE && !it.hidden || it.id in held) }
    }

    /** Throws [IllegalArgumentException] with a message to show, having saved nothing. */
    fun save(store: Store, today: LocalDate = LocalDate.now()): Undoable {
        val cents = demandNotNull(parseCentavos(amount), Spot.AMOUNT) { "Type the amount like 1,250.50." }
        val account = demandNotNull(accountId, Spot.ACCOUNT) { "Choose an account." }
        return when (way) {
            GoalWay.SET_ASIDE -> store.setAside(goalId, account, cents, today)
            GoalWay.TAKE_BACK -> store.takeFromGoal(goalId, account, cents, today)
        }
    }
}

/**
 * The form to start from. The share of the closest payday, or all there is to take, is filled in, and the
 * account: the only one that fits, or the one its money was last set aside in.
 */
fun Book.goalMoneyDraft(goal: GoalState, way: GoalWay, today: LocalDate): GoalMoneyDraft {
    val draft = GoalMoneyDraft(goal.goal.id, way)
    val choices = draft.accountChoices(this)
    val used = plans.goalMoves.lastOrNull { it.goalId == goal.goal.id && it.toId != null }?.toId
    val account = (choices.singleOrNull() ?: choices.find { it.id == used })?.id
    val amount = if (way == GoalWay.SET_ASIDE) {
        goalDues(today, today.plusDays(FAR_DAYS)).find { it.goal.goal.id == goal.goal.id }?.amount ?: 0L
    } else {
        goal.held[account] ?: 0L
    }
    return draft.copy(accountId = account, amount = if (amount > 0) plainAmount(amount) else "")
}
