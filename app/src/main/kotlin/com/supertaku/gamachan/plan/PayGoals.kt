package com.supertaku.gamachan.plan

import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.data.GoalMoveRow
import com.supertaku.gamachan.data.GoalPaydayRow
import com.supertaku.gamachan.data.PaydayRow
import com.supertaku.gamachan.data.Plans
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Ledger
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.Transaction
import com.supertaku.gamachan.engine.safeToSpend
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.goals.GoalState
import com.supertaku.gamachan.goals.eachPayday
import com.supertaku.gamachan.goals.goalDues
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.plainAmount
import java.time.LocalDate

// Plain rules for pay and goals on one sheet. Nothing here saves anything.

/** A goal offered with pay, and what was planned for it. Zero when nothing was. */
data class GoalShare(val goal: GoalState, val amount: Long)

/** Every open goal that still needs money, with the share of the closest payday. */
fun Book.goalShares(today: LocalDate): List<GoalShare> {
    val dues = goalDues(today, today.plusDays(FAR_DAYS)).groupBy { it.goal.goal.id }
    return goals().filter { it.open && it.toGo != 0L }.map { goal ->
        // With irregular pay and no date ahead, the plan is still what the owner meant to set aside.
        val planned = dues[goal.goal.id]?.first()?.amount
            ?: goal.goal.perPayday
            ?: goal.wantedBy?.let { by -> goal.toGo?.let { eachPayday(it, by, today) } }
            ?: 0L
        GoalShare(goal, minOf(planned, goal.toGo ?: planned))
    }
}

/** The shares as they are filled in, by goal id. */
fun List<GoalShare>.typed(): Map<Long, String> =
    associate { it.goal.goal.id to if (it.amount > 0) plainAmount(it.amount) else "" }

/** What was typed for each goal. Throws [IllegalArgumentException] with a message to show. */
fun Map<Long, String>.centavos(): Map<Long, Long> =
    mapValues { requireNotNull(parseCentavos(it.value)) { "Type the amount for each goal like 1,250.50." } }

/**
 * Whether goals are offered with this entry: with a payday it confirms, and with irregular pay with every salary,
 * as there may be no payday to confirm.
 */
fun Book.takesGoals(draft: EntryDraft, confirms: Confirms?): Boolean {
    if (confirms is Confirms.Pay) return true
    if (settings.paySchedule !is PaySchedule.Irregular || draft.type != EntryType.INCOME) return false
    return accounts.any { it.id == draft.categoryId && it.kind == AccountKind.INCOME && it.isStarter("Salary") }
}

/**
 * Safe to spend as it would be with this pay recorded and [goals] set aside from it, or null while something is
 * missing.
 */
fun Book.safeAfterPay(draft: EntryDraft, scheduled: LocalDate?, goals: Map<Long, Long>, today: LocalDate): SafeToSpend? {
    val event = try {
        draft.toEvent(accounts) as? Event.Income
    } catch (_: IllegalArgumentException) {
        null
    } ?: return null
    val id = (ledger.transactions.maxOfOrNull { it.id } ?: 0L) + 1
    val pay = Transaction(id, LocalDate.ofEpochDay(draft.date), event)
    val rows = if (scheduled == null) {
        plans.paydays
    } else {
        val key = scheduled.toEpochDay()
        val old = plans.paydays.find { it.scheduled == key } ?: PaydayRow(key)
        plans.paydays.filter { it.scheduled != key } + old.copy(transactionId = id)
    }

    fun with(plans: Plans) =
        Book(accounts, entries + Entry(pay), Ledger.load(ledger.transactions + pay, id), settings, plans)

    val paid = with(plans.copy(paydays = rows))
    val dealt = paid.goalDues(today, today.plusDays(FAR_DAYS))
        .filter { it.goal.goal.id in goals && (it.ready || it.date <= today) }
        .flatMap { due -> due.covers.map { GoalPaydayRow(due.goal.goal.id, it.toEpochDay(), transactionId = id) } }
    val moves = goals.filterValues { it > 0 }.map { (goalId, amount) ->
        GoalMoveRow(goalId = goalId, date = draft.date, amount = amount, toId = event.to.id, transactionId = id)
    }
    val after = with(
        plans.copy(paydays = rows, goalMoves = plans.goalMoves + moves, goalPaydays = plans.goalPaydays + dealt),
    )
    return after.ledger.safeToSpend(after.budget(today), today)
}
