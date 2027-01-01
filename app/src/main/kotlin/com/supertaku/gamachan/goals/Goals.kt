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
import com.supertaku.gamachan.data.transferFromGoal
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.GoalPlan
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.Payday
import com.supertaku.gamachan.engine.Paydays
import com.supertaku.gamachan.engine.SetAside
import com.supertaku.gamachan.plan.FAR_DAYS
import com.supertaku.gamachan.plan.MOVED_DAYS
import com.supertaku.gamachan.plan.isReceived
import com.supertaku.gamachan.plan.payAccount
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
    val planned: Boolean get() = goal.planned
    val wantedBy: LocalDate? get() = goal.wantedBy?.let(LocalDate::ofEpochDay)
}

/** Whether something is set aside for it on paydays. */
val GoalRow.planned: Boolean get() = perPayday != null || wantedBy != null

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

/** What the savings every new owner starts with are called. */
const val SAVINGS = "Savings"

/** Where unused money goes: the open goal without an end, and of several the one called [SAVINGS] or else the oldest. */
fun Book.savingsGoal(): GoalState? = goals().filter { it.open && it.goal.target == 0L }
    .let { all -> all.find { it.goal.name.equals(SAVINGS, ignoreCase = true) } ?: all.firstOrNull() }

/** The open goals that money coming in can be added to, each with the account it is kept in. */
fun Book.goalsToAdd(): List<GoalRow> = plans.goals.filter { it.finishedOn == null }.map { goal ->
    goal.copy(accountId = accounts.find { it.id == goal.accountId && it.kind.isMoney && !it.hidden }?.id ?: payAccount())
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

/** The paydays a goal is paid from, each with those it stands for. The first may be more than one, missed or come. */
private class Turns(val come: List<Payday>, ahead: List<Payday>) {
    val all: List<List<Payday>> = listOf(come).filter { it.isNotEmpty() } + ahead.map { listOf(it) }
}

// Every payday from the start of the goal up to [last] that is not dealt with yet.
private fun Book.turns(goal: GoalRow, paydays: Paydays, today: LocalDate, last: LocalDate): Turns {
    val settled = plans.goalPaydays.filter { it.goalId == goal.id }.map { it.scheduled }.toSet()
    val since = LocalDate.ofEpochDay(goal.since)
    // Looked for from earlier on, as a payday may have been moved.
    val waiting = paydays.between(since.minusDays(MOVED_DAYS), last)
        .filter { it.scheduled >= since && it.scheduled.toEpochDay() !in settled }
    val (come, ahead) = waiting.partition { it.date <= today || isReceived(paydays, it.scheduled, today) }
    return Turns(come, ahead)
}

private fun Book.shares(goal: GoalState, paydays: Paydays, today: LocalDate, last: LocalDate): List<GoalDue> {
    val wanted = goal.wantedBy
    val turns = turns(goal.goal, paydays, today, maxOf(last, wanted ?: last))
    var left = goal.toGo ?: Long.MAX_VALUE
    val share = goal.goal.perPayday ?: checkNotNull(wanted).let { by ->
        shareOf(left, turns.all.count { it.last().date <= by }, today, by)
    }
    return turns.all.map { turn ->
        val amount = minOf(share, left)
        left -= amount
        val ready = turn === turns.come && turn.any { isReceived(paydays, it.scheduled, today) }
        GoalDue(goal, turn.last().date, amount, turn.map { it.scheduled }, ready)
    }.filter { it.amount > 0 && it.date <= last }
}

// [left] over the paydays known until it is [wanted], in whole pesos. Irregular pay is known only as far as the
// owner typed its dates, so then a month counts for one at least.
private fun Book.shareOf(left: Long, known: Int, today: LocalDate, wanted: LocalDate): Long {
    val count = paydaysUntil(known, today, wanted)
    return (left + count * PESO - 1) / (count * PESO) * PESO
}

private fun Book.paydaysUntil(known: Int, today: LocalDate, wanted: LocalDate): Long {
    val months = if (settings.paySchedule is PaySchedule.Irregular) ChronoUnit.MONTHS.between(today, wanted) else 0L
    return maxOf(known.toLong(), months, 1L)
}

private const val PESO = 100L

/** How a goal gets to what it needs: [each] on [paydays] paydays, the last on [reachedOn] when that can be said. */
data class Outlook(val each: Long, val paydays: Long, val reachedOn: LocalDate?)

/**
 * How [goal] goes on from here, for one that is saved as well as for one being typed. Null when it is there already,
 * has no plan, or would take longer than makes sense to say.
 */
fun Book.outlook(goal: GoalRow, today: LocalDate): Outlook? {
    val left = GoalState(goal, held(goal.id)).toGo?.takeIf { it > 0 } ?: return null
    val paydays = paydays()
    val wanted = goal.wantedBy?.let(LocalDate::ofEpochDay)
    if (wanted != null) {
        val known = turns(goal, paydays, today, wanted).all.count { it.last().date <= wanted }
        val each = shareOf(left, known, today, wanted)
        return Outlook(each, minOf(paydaysUntil(known, today, wanted), timesFor(left, each)), wanted)
    }
    val each = goal.perPayday?.takeIf { it > 0 } ?: return null
    val times = timesFor(left, each)
    if (times > MOST_PAYDAYS) return null
    val months = settings.paySchedule.monthsFor(times) ?: return Outlook(each, times, null)
    val start = maxOf(today, LocalDate.ofEpochDay(goal.since))
    val on = turns(goal, paydays, today, start.plusMonths(months)).all.getOrNull(times.toInt() - 1)?.last()?.date
    return Outlook(each, times, on)
}

/** The paydays that gave to a goal, of all it takes. */
data class GoalSteps(val done: Int, val all: Int)

/**
 * How many paydays have given to [goal], with those [outlook] says are left. A payday that was passed over is not one,
 * so what is left grows by it. Null without an amount needed or a plan.
 */
fun Book.stepsOf(goal: GoalState, outlook: Outlook?): GoalSteps? {
    if (outlook == null) return null
    val shares = plans.goalPaydays.filter { it.goalId == goal.goal.id }.mapNotNull { it.moveId }.toSet()
    val done = plans.goalMoves
        .filter { it.goalId == goal.goal.id && it.toId != null && it.fromId == null }
        .filter { it.transactionId != null || it.id in shares }
        .distinctBy { it.transactionId ?: -it.id }
        .size
    return GoalSteps(done, done + outlook.paydays.toInt())
}

private fun timesFor(left: Long, each: Long): Long = (left + each - 1) / each

// Enough months to have that many paydays in them, or null when pay comes on no fixed days.
private fun PaySchedule.monthsFor(times: Long): Long? = when (this) {
    is PaySchedule.Monthly -> times / days.size + 2
    is PaySchedule.Weekly -> times / 4 + 2
    is PaySchedule.Irregular -> null
}

/** The paydays a plan can start on, a year ahead: those whose pay is not in yet. None when no payday is known. */
fun Book.startChoices(today: LocalDate): List<Payday> {
    val from = LocalDate.ofEpochDay(planStart(today))
    return paydays().between(from.minusDays(MOVED_DAYS), from.plusYears(1)).filter { it.scheduled >= from }
}

/**
 * The first day a new plan counts from, as days since 1970-01-01: not a payday whose pay was confirmed before it, or was
 * in the balances the owner started with.
 */
fun Book.planStart(today: LocalDate): Long {
    val paid = plans.paydays.filter { it.transactionId != null }.maxOfOrNull { it.scheduled }
    val started = settings.paydaysSince?.toEpochDay()
    return maxOf(today.toEpochDay(), (paid ?: 0L) + 1, (started ?: 0L) + 1)
}

private fun Book.held(goalId: Long): Map<Long, Long> =
    balances(plans.goalMoves.filter { it.goalId == goalId }).filterValues { it > 0 }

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
    /** The day it starts, as days since 1970-01-01, or null for the next payday. */
    val starts: Long? = null,
    /** Where its money is kept. */
    val accountId: Long? = null,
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
        since = starts ?: 0,
        accountId = demandNotNull(accountId, Spot.ACCOUNT) { "Choose the account it is kept in." },
    )
}

/** How the goal being typed would go on, before it is saved. */
fun Book.outlook(draft: GoalDraft, today: LocalDate): Outlook? = outlook(
    GoalRow(
        id = draft.id,
        name = draft.name,
        target = parseCentavos(draft.target) ?: 0L,
        perPayday = parseCentavos(draft.perPayday)?.takeIf { draft.wantedBy == null },
        wantedBy = draft.wantedBy,
        since = draft.starts ?: planStart(today),
    ),
    today,
)

/** The form for a new goal, kept where money was last set aside for one, or in the only account there is. */
fun Book.newGoal(): GoalDraft = GoalDraft(accountId = keptChoices().let { choices ->
    val last = plans.goals.lastOrNull { goal -> choices.any { it.id == goal.accountId } }?.accountId
    last ?: choices.singleOrNull()?.id
})

/** The accounts a goal can be kept in. */
fun Book.keptChoices(): List<AccountRow> = accounts.filter { it.kind.isMoney && !it.hidden }.sortedBy { it.kind }

fun GoalRow.toDraft() = GoalDraft(
    id = id,
    name = name,
    target = if (target == 0L) "" else plainAmount(target),
    perPayday = perPayday?.let(::plainAmount).orEmpty(),
    wantedBy = wantedBy,
    starts = since.takeIf { planned },
    accountId = accountId,
)

/** What is being done with the money of a goal. */
enum class GoalWay { SET_ASIDE, TRANSFER }

/** Money being set aside for a goal, or transferred from it, as typed. */
data class GoalMoneyDraft(
    val goalId: Long,
    val way: GoalWay,
    val amount: String = "",
    /** Where it is set aside, or is now. */
    val accountId: Long? = null,
    /** The account it is transferred to. The one it is in already means it is only no longer set aside. */
    val toId: Long? = null,
    /** The goal it is transferred to instead. */
    val toGoalId: Long? = null,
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
            GoalWay.TRANSFER -> {
                val book = store.snapshot()
                val to = demandNotNull(goesTo(book), Spot.TO) { "Choose where it goes." }
                store.transferFromGoal(goalId, account, cents, to, toGoalId, today)
            }
        }
    }

    /** The account the money ends up in: for a goal, the one it is kept in. Null until it is said. */
    fun goesTo(book: Book): Long? =
        if (toGoalId == null) toId else book.goalsToAdd().find { it.id == toGoalId }?.let { it.accountId ?: accountId }
}

/**
 * The form to start from. The share of the closest payday is filled in, but not how much to transfer, and the
 * account: the only one that fits, the one it is kept in, or the one its money was last set aside in.
 */
fun Book.goalMoneyDraft(goal: GoalState, way: GoalWay, today: LocalDate): GoalMoneyDraft {
    val draft = GoalMoneyDraft(goal.goal.id, way)
    val choices = draft.accountChoices(this)
    val used = plans.goalMoves.lastOrNull { it.goalId == goal.goal.id && it.toId != null }?.toId
    val account = (choices.singleOrNull() ?: choices.find { it.id == goal.goal.accountId } ?: choices.find { it.id == used })?.id
    val amount = if (way == GoalWay.SET_ASIDE) {
        goalDues(today, today.plusDays(FAR_DAYS)).find { it.goal.goal.id == goal.goal.id }?.amount ?: 0L
    } else {
        0L
    }
    return draft.copy(accountId = account, amount = if (amount > 0) plainAmount(amount) else "")
}
